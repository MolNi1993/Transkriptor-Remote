package app.transkriptorremote.net

import android.annotation.SuppressLint
import app.transkriptorremote.data.Added
import app.transkriptorremote.data.Library
import app.transkriptorremote.data.Pc
import app.transkriptorremote.data.SendOptions
import app.transkriptorremote.data.Snapshot
import app.transkriptorremote.data.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.Proxy
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Der PC hat geantwortet, den Auftrag aber abgelehnt. [code] siehe docs/FERNZUGRIFF.md. */
class ApiException(val code: String, val status: Int) : Exception(code)

/** Der Rechner unter dieser Adresse ist nicht der gekoppelte PC. */
class WrongCertificateException : CertificateException("Fingerabdruck stimmt nicht")

/**
 * Vertraut genau einem Zertifikat: dem, dessen Fingerabdruck im QR-Code stand. Der Rechnername wird nicht geprüft,
 * weil der PC über wechselnde IP-Adressen erreicht wird; die Echtheit sichert allein der Fingerabdruck.
 */
@SuppressLint("CustomX509TrustManager")
private class PinnedTrust(private val fingerprint: String) : X509TrustManager {
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val cert = chain?.firstOrNull() ?: throw WrongCertificateException()
        val hash = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        if (!MessageDigest.isEqual(hash, Base64.getUrlDecoder().decode(fingerprint))) throw WrongCertificateException()
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = throw CertificateException()
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

fun pinnedClient(fingerprint: String): OkHttpClient {
    val trust = PinnedTrust(fingerprint)
    val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
    return OkHttpClient.Builder()
        .sslSocketFactory(ssl.socketFactory, trust)
        .hostnameVerifier { _, _ -> true }
        .protocols(listOf(Protocol.HTTP_1_1))
        .proxy(Proxy.NO_PROXY)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
}

data class Endpoint(val host: String, val port: Int) {
    fun url(): HttpUrl.Builder = HttpUrl.Builder().scheme("https").host(host).port(port).addPathSegments("api/v1")
}

private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
private val BINARY = "application/octet-stream".toMediaType()

suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
        override fun onResponse(call: Call, response: Response) { if (cont.isActive) cont.resume(response) else response.close() }
    })
}

/** Ein Aufruf je Funktion; wirft [ApiException] (PC lehnt ab) oder [IOException] (keine Verbindung). */
class Api(val pc: Pc, val client: OkHttpClient) {
    @Serializable private data class Hello(val app: String = "", val api: Int = 0, val server_id: String = "")
    @Serializable private data class Paired(val token: String)
    @Serializable private data class Failure(val error: String = "")

    private val probeClient = client.newBuilder().callTimeout(5, TimeUnit.SECONDS).connectTimeout(3, TimeUnit.SECONDS).build()

    private fun request(url: HttpUrl) = Request.Builder().url(url).apply { if (pc.token.isNotEmpty()) header("Authorization", "Bearer ${pc.token}") }

    private suspend fun send(req: Request, c: OkHttpClient = client): String = withContext(Dispatchers.IO) {
        c.newCall(req).await().use { r ->
            val body = r.body.string()
            if (!r.isSuccessful) {
                throw ApiException(runCatching { json.decodeFromString<Failure>(body).error }.getOrNull().orEmpty().ifEmpty { "http_${r.code}" }, r.code)
            }
            body
        }
    }

    private suspend fun post(ep: Endpoint, path: String, data: JsonObject = JsonObject(emptyMap())): String =
        send(request(ep.url().addPathSegments(path).build()).post(data.toString().toRequestBody(JSON_TYPE)).build())

    /** Ist unter dieser Adresse der gekoppelte PC erreichbar? */
    suspend fun probe(ep: Endpoint) {
        val h = json.decodeFromString<Hello>(send(Request.Builder().url(ep.url().addPathSegment("hello").build()).build(), probeClient))
        if (h.server_id != pc.serverId) throw IOException("anderer Rechner")
    }

    suspend fun pair(ep: Endpoint, code: String, device: String): String =
        json.decodeFromString<Paired>(post(ep, "pair", JsonObject(mapOf("code" to JsonPrimitive(code), "device" to JsonPrimitive(device))))).token

    suspend fun unpair(ep: Endpoint) { post(ep, "unpair") }

    suspend fun state(ep: Endpoint, since: Long, waitSeconds: Int): Snapshot {
        val url = ep.url().addPathSegment("state").addQueryParameter("since", since.coerceAtLeast(0).toString())
            .addQueryParameter("wait", waitSeconds.toString()).build()
        return json.decodeFromString(send(request(url).build()))
    }

    suspend fun library(ep: Endpoint): Library = json.decodeFromString(send(request(ep.url().addPathSegment("library").build()).build()))

    suspend fun action(ep: Endpoint, name: String) { post(ep, "action/$name") }

    suspend fun item(ep: Endpoint, id: Int, action: String) { post(ep, "items/$id/$action") }

    suspend fun settings(ep: Endpoint, values: Map<String, JsonElement>) { post(ep, "settings", JsonObject(values)) }

    /** Prüft vor dem Senden, ob der PC die Aufnahme annimmt, und fragt nach dem Stand einer abgebrochenen Übertragung. */
    private suspend fun uploadState(ep: Endpoint, name: String, size: Long, uploadId: String): UploadState = json.decodeFromString(
        send(request(ep.url().addPathSegment("upload").addQueryParameter("id", uploadId).addQueryParameter("name", name)
            .addQueryParameter("size", "$size").build()).build())
    )

    @Serializable private data class UploadState(val done: Boolean = false, val received: Long = 0, val id: Int = 0, val start_error: String = "")

    /** Sendet die Aufnahme; nach einem Abbruch nur den fehlenden Rest. */
    suspend fun upload(ep: Endpoint, file: File, name: String, options: SendOptions, uploadId: String, progress: (Float) -> Unit): Added {
        val total = file.length()
        val state = uploadState(ep, name, total, uploadId)
        if (state.done) return Added(state.id, state.start_error)
        val offset = state.received.takeIf { it <= total } ?: 0
        val url = ep.url().addPathSegment("upload").addQueryParameter("name", name).addQueryParameter("id", uploadId)
            .addQueryParameter("start", if (options.start) "1" else "0").addQueryParameter("language", options.language)
            .addQueryParameter("diarize", if (options.diarize) "1" else "0")
            .addQueryParameter("offset", "$offset").addQueryParameter("size", "$total").build()
        val body = object : RequestBody() {
            override fun contentType() = BINARY
            override fun contentLength() = total - offset
            override fun isOneShot() = true // Wiederholungen beginnen mit einer neuen Abfrage des Stands
            override fun writeTo(sink: BufferedSink) {
                RandomAccessFile(file, "r").use { input ->
                    input.seek(offset)
                    val buf = ByteArray(128 * 1024)
                    var sent = offset
                    while (sent < total) {
                        val n = input.read(buf, 0, minOf(buf.size.toLong(), total - sent).toInt())
                        if (n < 0) throw IOException("Datei verändert")
                        sink.write(buf, 0, n)
                        sink.flush()
                        sent += n
                        progress(sent.toFloat() / total)
                    }
                }
            }
        }
        return json.decodeFromString(send(request(url).post(body).build()))
    }

    fun fileUrl(ep: Endpoint, key: String): HttpUrl = ep.url().addPathSegments("files/$key").build()

    suspend fun textFile(ep: Endpoint, key: String): String = send(request(fileUrl(ep, key)).build())

    /** Offene Antwort mit der Datei; der Aufrufer schließt sie. */
    suspend fun openFile(ep: Endpoint, key: String): Response {
        val r = client.newCall(request(fileUrl(ep, key)).build()).await()
        if (!r.isSuccessful) {
            val code = r.use { runCatching { json.decodeFromString<Failure>(it.body.string()).error }.getOrNull().orEmpty() }
            throw ApiException(code.ifEmpty { "http_${r.code}" }, r.code)
        }
        return r
    }
}
