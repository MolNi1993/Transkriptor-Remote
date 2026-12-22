package app.transkriptorremote.net

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import app.transkriptorremote.BuildConfig
import app.transkriptorremote.data.PcFile
import app.transkriptorremote.data.SendOptions
import app.transkriptorremote.data.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.io.File
import java.io.IOException
import java.util.UUID

@Serializable
enum class Kind { UPLOAD, DOWNLOAD }

/** Ein Auftrag. Uploads überstehen einen Neustart der App (Kopie im Ordner „outbox“). */
@Serializable
data class Transfer(
    val id: String,
    val kind: Kind,
    val name: String,
    val size: Long = 0,
    val options: SendOptions = SendOptions(),
    /** Download: Schlüssel der Datei auf dem PC */
    val key: String = "",
    val error: String = "",
    /** Wird noch vom Handy gelesen (Kopie oder Tonspur), noch nicht sendebereit */
    @Transient val preparing: Boolean = false,
    @Transient val progress: Float = 0f,
    @Transient val running: Boolean = false,
) {
    val waiting: Boolean get() = error.isEmpty() && !preparing
}

sealed interface Event {
    data class Sent(val name: String, val startError: String) : Event
    data class Downloaded(val name: String, val uri: String) : Event
    data class Failed(val name: String, val code: String) : Event
}

/** Arbeitet Übertragungen nacheinander ab. Ohne Verbindung wartet sie, bis der PC wieder erreichbar ist. */
class Transfers(private val context: Context, private val link: Link, private val scope: CoroutineScope) {
    private val outbox = File(context.filesDir, "outbox").apply { mkdirs() }
    private val index = File(outbox, "index.json")
    private val _list = MutableStateFlow(load())
    val list: StateFlow<List<Transfer>> = _list
    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<Event> = _events
    @Volatile private var current: Pair<String, Job>? = null

    val pending: Boolean get() = _list.value.any { it.error.isEmpty() }

    init {
        scope.launch {
            while (isActive) {
                val next = _list.map { l -> l.firstOrNull { it.waiting } }.first { it != null }!!
                link.acquire()
                try {
                    val job = scope.launch { process(next) }
                    current = next.id to job
                    job.join()
                } finally {
                    current = null
                    link.release()
                }
            }
        }
    }

    // ---------------------------------------------------------------- Aufträge

    /**
     * Übernimmt eine Aufnahme in die App: von Videos auf Wunsch nur die Tonspur, sonst eine Kopie. Der Zugriff auf
     * geteilte Inhalte endet mit dem Schließen des Teilen-Fensters. Gibt einen Fehlercode oder "" zurück.
     */
    suspend fun addFile(uri: Uri, name: String, options: SendOptions): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val file = File(outbox, id)
        _list.update { it + Transfer(id, Kind.UPLOAD, name, options = options, preparing = true) }
        fun gone() = _list.value.none { it.id == id }
        val code = try {
            val video = extension(name) in VIDEO
            if (!(video && options.audioOnly && AudioTrack.extract(context, uri, file, { p -> change(id) { it.copy(progress = p) } }, ::gone))) {
                if (!gone()) copy(uri, file, id, ::gone)
            }
            if (!gone() && file.length() == 0L) "unreadable" else ""
        } catch (e: CancellationException) {
            throw e
        } catch (e: StorageException) {
            "storage"
        } catch (e: Exception) {
            "unreadable"
        }
        if (gone() || code.isNotEmpty()) {
            _list.update { l -> l.filterNot { it.id == id } }
            file.delete()
        } else {
            change(id) { it.copy(preparing = false, progress = 0f, size = file.length()) }
            save()
        }
        code
    }

    private fun copy(uri: Uri, file: File, id: String, cancelled: () -> Boolean) {
        val size = runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: -1L
        if (size > 0 && outbox.usableSpace < size + 200L * 1024 * 1024) throw StorageException(null)
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException()
        input.use {
            file.outputStream().use { out ->
                val buf = ByteArray(256 * 1024)
                var got = 0L
                while (!cancelled()) {
                    val n = input.read(buf)
                    if (n < 0) break
                    try { out.write(buf, 0, n) } catch (e: IOException) { throw StorageException(e) }
                    got += n
                    if (size > 0) progress(id, got.toFloat() / size)
                }
            }
        }
    }

    fun addDownload(f: PcFile) {
        if (_list.value.none { it.key == f.key && it.error.isEmpty() }) {
            _list.update { l -> l.filterNot { it.key == f.key } + Transfer(UUID.randomUUID().toString(), Kind.DOWNLOAD, f.name, f.size, key = f.key) }
        }
    }

    fun cancel(id: String) {
        val running = current
        _list.update { l -> l.filterNot { it.id == id } }
        if (running?.first == id) running.second.cancel()
        File(outbox, id).delete()
        save()
    }

    fun retry(id: String) { change(id) { it.copy(error = "", progress = 0f) }; save() }

    fun clear() = _list.value.forEach { cancel(it.id) }

    private fun change(id: String, f: (Transfer) -> Transfer) = _list.update { l -> l.map { if (it.id == id) f(it) else it } }

    // ---------------------------------------------------------------- Ablauf

    private suspend fun process(t: Transfer) {
        try {
            // erst senden, wenn die Verbindung steht
            link.state.first { it is LinkState.Online }
            change(t.id) { it.copy(running = true, progress = 0f) }
            when (t.kind) {
                Kind.UPLOAD -> {
                    val file = File(outbox, t.id)
                    if (!file.exists()) throw ApiException("file_missing", 0)
                    val res = link.call { api, ep -> api.upload(ep, file, t.name, t.options, t.id) { p -> progress(t.id, p) } }
                    remove(t)
                    _events.emit(Event.Sent(t.name, res.startError))
                }
                Kind.DOWNLOAD -> {
                    val uri = download(t)
                    remove(t)
                    _events.emit(Event.Downloaded(t.name, uri.toString()))
                }
            }
        } catch (e: ApiException) {
            if (e.status == 503 || e.status == 401 || e.code == "bad_offset") waitForChange(t) else fail(t, e.code)
        } catch (e: StorageException) {
            fail(t, "storage")
        } catch (e: IOException) {
            waitForChange(t)
        } catch (e: IllegalArgumentException) {
            fail(t, "internal")
        }
    }

    private suspend fun fail(t: Transfer, code: String) {
        change(t.id) { it.copy(error = code, running = false) }
        save()
        _events.emit(Event.Failed(t.name, code))
    }

    /** Verbindung abgerissen: kurz warten, danach geht der Auftrag weiter (der PC kennt den Stand). */
    private suspend fun waitForChange(t: Transfer) {
        change(t.id) { it.copy(running = false) }
        withTimeoutOrNull(3000) { link.state.first { it !is LinkState.Online } }
    }

    private var lastProgress = 0L
    private fun progress(id: String, p: Float) {
        val now = System.nanoTime()
        if (p < 1f && now - lastProgress < 100_000_000) return
        lastProgress = now
        change(id) { it.copy(progress = p) }
    }

    private fun remove(t: Transfer) {
        _list.update { l -> l.filterNot { it.id == t.id } }
        File(outbox, t.id).delete()
        save()
    }

    private class StorageException(cause: Throwable?) : Exception(cause)

    /** Speichert nach Downloads/<Name des PC-Programms>. */
    private suspend fun download(t: Transfer): Uri = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        link.call { api, ep ->
            api.openFile(ep, t.key).use { r ->
                val total = r.body.contentLength().coerceAtLeast(1)
                val uri = try {
                    cr.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, t.name)
                        put(MediaStore.Downloads.MIME_TYPE, mime(t.name))
                        put(MediaStore.Downloads.RELATIVE_PATH, "Download/${BuildConfig.PC_APP}")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    })
                } catch (e: Exception) { throw StorageException(e) } ?: throw StorageException(null)
                var ok = false
                try {
                    (cr.openOutputStream(uri) ?: throw StorageException(null)).use { out ->
                        val input = r.body.byteStream()
                        val buf = ByteArray(128 * 1024)
                        var got = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (!isActive) throw CancellationException()
                            try { out.write(buf, 0, n) } catch (e: IOException) { throw StorageException(e) }
                            got += n
                            progress(t.id, got.toFloat() / total)
                        }
                    }
                    cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                    ok = true
                } finally {
                    if (!ok) runCatching { cr.delete(uri, null, null) }
                }
                uri
            }
        }
    }

    // ---------------------------------------------------------------- Merkliste

    private fun load(): List<Transfer> {
        val saved = runCatching { json.decodeFromString<List<Transfer>>(index.readText()) }.getOrDefault(emptyList())
            .filter { File(outbox, it.id).exists() }
        val known = saved.map { it.id }.toSet()
        outbox.listFiles()?.filter { it != index && it.name !in known }?.forEach { it.delete() }
        return saved
    }

    @Synchronized
    private fun save() {
        val keep = _list.value.filter { it.kind == Kind.UPLOAD && !it.preparing }
        runCatching { index.writeText(json.encodeToString(keep)) }
    }

    companion object {
        val VIDEO = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "3gp")
        private val FALLBACK = mapOf("audio/ogg" to "ogg", "application/ogg" to "ogg", "audio/opus" to "opus", "audio/mp4" to "m4a", "audio/x-m4a" to "m4a",
            "audio/aac" to "aac", "audio/mpeg" to "mp3", "audio/amr" to "amr", "audio/3gpp" to "3gp", "audio/wav" to "wav", "audio/x-wav" to "wav", "audio/flac" to "flac",
            "video/mp4" to "mp4", "video/quicktime" to "mov", "video/x-matroska" to "mkv", "video/webm" to "webm", "video/3gpp" to "3gp")

        /** Anzeigename einer geteilten oder ausgewählten Datei, mit Endung. */
        fun nameOf(context: Context, uri: Uri): String {
            val shown = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()
            val name = (shown ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Aufnahme").trim()
            if (extension(name).length in 2..5) return name
            val type = context.contentResolver.getType(uri)?.lowercase()?.substringBefore(';')
            val ext = FALLBACK[type] ?: type?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            return if (ext == null) name else "$name.$ext"
        }

        fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()

        fun mime(name: String): String = if (extension(name) == "pdf") "application/pdf" else "text/plain"
    }
}
