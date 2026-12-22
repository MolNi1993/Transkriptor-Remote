package app.transkriptorremote.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import app.transkriptorremote.App
import app.transkriptorremote.R
import app.transkriptorremote.data.DEFAULT_FORMATS
import app.transkriptorremote.data.Mode
import app.transkriptorremote.data.PairLink
import app.transkriptorremote.data.PcFile
import app.transkriptorremote.data.SendOptions
import app.transkriptorremote.data.Snapshot
import app.transkriptorremote.data.Transcript
import app.transkriptorremote.net.Api
import app.transkriptorremote.net.Endpoint
import app.transkriptorremote.net.Event
import app.transkriptorremote.net.Transfers
import app.transkriptorremote.service.LinkService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import java.io.File

/** Verbindet Oberfläche und App-Logik; lebt so lange wie das Fenster. */
class Controller(private val app: App) {
    val pc = app.prefs.pc
    val link = app.link.state
    val snapshot = app.link.snapshot
    val transfers = app.transfers.list
    val transcripts = app.transcripts.list
    val stored = app.transcripts.stored

    private val _loading = MutableStateFlow(false)
    val loadingLibrary: StateFlow<Boolean> = _loading
    private val _pairing = MutableStateFlow(false)
    val pairing: StateFlow<Boolean> = _pairing

    private val _messages = Channel<String>(8, kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun message(text: String) { _messages.trySend(text) }

    /** Sammelt Rückmeldungen, solange das Fenster lebt. */
    fun observe(): Job = app.scope.launch {
        launch { app.transfers.events.collect { message(describe(it)) } }
        // Transkripte nach dem Verbinden und nach jeder fertigen Aufnahme neu laden
        launch {
            var last: Any? = null
            app.link.snapshot.collect { s ->
                val key = s?.let { it.serverId to it.items.flatMap { i -> i.outputs }.map { o -> o.key }.toSet() }
                if (key != null && key != last) { last = key; loadLibrary() }
                if (s == null) last = null
            }
        }
    }

    private fun describe(e: Event): String = when (e) {
        is Event.Sent -> if (e.startError.isEmpty()) app.getString(R.string.sent, e.name) else app.getString(R.string.sent_not_started, e.name, errorText(app, e.startError))
        is Event.Downloaded -> app.getString(R.string.saved_to, e.name)
        is Event.Failed -> app.getString(R.string.failed_name, e.name, errorText(app, e.code))
    }

    private fun run(block: suspend (Api, Endpoint) -> Unit) = app.scope.launch {
        try {
            app.link.call(block)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message(errorText(app, e))
        }
    }

    fun action(name: String) { run { api, ep -> api.action(ep, name) } }
    fun item(id: Int, action: String) { run { api, ep -> api.item(ep, id, action) } }
    fun set(values: Map<String, JsonElement>) { run { api, ep -> api.settings(ep, values) } }
    fun retry() = app.link.retry()

    /** Liste holen und neue Texte gleich mit aufs Handy laden, damit sie auch ohne PC lesbar sind. */
    fun loadLibrary() {
        if (_loading.value) return
        _loading.value = true
        app.scope.launch {
            try {
                app.transcripts.update(app.link.call { api, ep -> api.library(ep) }.transcripts)
                _loading.value = false
                app.transcripts.list.value.orEmpty().mapNotNull { it.text }.filter { it.key !in stored.value && it.size < 2_000_000 }.take(50).forEach { fetch(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // die Anzeige „nicht erreichbar“ genügt
            } finally {
                _loading.value = false
            }
        }
    }

    private suspend fun fetch(f: PcFile): String {
        val text = app.link.call { api, ep -> api.textFile(ep, f.key) }
        app.transcripts.store(f.key, text)
        return text
    }

    /** Text eines Transkripts, vom Handy oder vom PC; null mit Meldung, wenn beides nicht geht. */
    suspend fun text(t: Transcript): String? {
        val f = t.text ?: return null
        app.transcripts.read(f.key)?.let { return it }
        return try { fetch(f) } catch (e: CancellationException) { throw e } catch (e: Exception) { message(errorText(app, e)); null }
    }

    suspend fun search(query: String): Set<String> = app.transcripts.search(query)

    fun pair(text: String?) {
        val link = PairLink.parse(text)
        if (link == null) { message(app.getString(R.string.pair_invalid)); return }
        if (_pairing.value) return
        _pairing.value = true
        app.scope.launch {
            try {
                app.link.pair(link, deviceName(app))
                message(app.getString(R.string.paired, link.pc.name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(errorText(app, e))
            } finally {
                _pairing.value = false
            }
        }
    }

    fun unpair() {
        app.scope.launch {
            app.transfers.clear()
            app.link.unpair()
            app.transcripts.clear()
        }
    }

    fun mode(m: Mode) = app.prefs.updatePc { it.copy(mode = m) }

    /** Vorbelegung des Sendefensters: Sprache und Sprechererkennung wie am PC eingestellt. */
    fun sendDefaults(s: Snapshot?): SendOptions =
        SendOptions(s?.settings?.language ?: "auto", s?.settings?.diarize ?: false, app.prefs.startImmediately, app.prefs.audioOnly)

    /** Ausgewählte Aufnahmen übernehmen; [onDone] meldet, ob mindestens eine angenommen wurde. */
    fun addFiles(uris: List<Uri>, options: SendOptions, onDone: (Boolean) -> Unit = {}) {
        app.prefs.startImmediately = options.start
        app.prefs.audioOnly = options.audioOnly
        val formats = snapshot.value?.formats ?: DEFAULT_FORMATS
        app.scope.launch {
            var ok = false
            for (uri in uris) {
                val name = Transfers.nameOf(app, uri)
                if (Transfers.extension(name) !in formats) { message(app.getString(R.string.unsupported, name)); continue }
                when (val code = app.transfers.addFile(uri, name, options)) {
                    "" -> ok = true
                    "unreadable" -> message(app.getString(R.string.unreadable, name))
                    else -> message(app.getString(R.string.failed_name, name, errorText(app, code)))
                }
            }
            if (ok) startService()
            onDone(ok)
        }
    }

    fun cancelTransfer(id: String) = app.transfers.cancel(id)
    fun retryTransfer(id: String) = app.transfers.retry(id)

    fun save(f: PcFile) {
        app.transfers.addDownload(f)
        startService()
    }

    private fun startService() { if (app.visible > 0) LinkService.start(app) }

    // ---------------------------------------------------------------- Weitergeben

    fun copy(text: String) {
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Transkript", text))
        if (Build.VERSION.SDK_INT < 33) message(app.getString(R.string.copied)) // neuere Versionen melden das selbst
    }

    /** Text an eine andere App geben, etwa zum Überarbeiten durch eine KI; sehr lange Texte gehen als Datei. */
    fun shareText(c: Context, t: Transcript, text: String) {
        if (text.length > MAX_EXTRA) return shareFile(c, t.text ?: return)
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, t.name).putExtra(Intent.EXTRA_TEXT, text), null))
    }

    fun shareFile(c: Context, f: PcFile) = withFile(f) { uri ->
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(Transfers.mime(f.name)).putExtra(Intent.EXTRA_STREAM, uri)
            .apply { clipData = ClipData.newRawUri(f.name, uri) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    fun openFile(c: Context, f: PcFile) = withFile(f) { uri ->
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, Transfers.mime(f.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (runCatching { c.startActivity(i) }.isFailure) message(app.getString(R.string.no_viewer))
    }

    /** Lädt die Datei in den Zwischenspeicher (nur die zuletzt benutzten bleiben) und übergibt sie. */
    private fun withFile(f: PcFile, use: (Uri) -> Unit) {
        app.scope.launch {
            try {
                val dir = File(app.cacheDir, "share").apply { mkdirs() }
                val file = File(dir, f.name.replace(Regex("""[/\\:]"""), "_"))
                withContext(Dispatchers.IO) {
                    dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(10)?.forEach { it.delete() }
                    val stored = if (f.isText) app.transcripts.read(f.key) else null
                    if (stored != null) file.writeText(stored)
                    else app.link.call { api, ep -> api.openFile(ep, f.key).use { r -> file.outputStream().use { r.body.byteStream().copyTo(it) } } }
                }
                use(FileProvider.getUriForFile(app, "${app.packageName}.files", file))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(errorText(app, e))
            }
        }
    }

    // ---------------------------------------------------------------- Tailscale

    val tailscaleInstalled: Boolean get() = app.packageManager.getLaunchIntentForPackage(TAILSCALE) != null

    fun openTailscale(c: Context) {
        val i = app.packageManager.getLaunchIntentForPackage(TAILSCALE) ?: Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$TAILSCALE".toUri())
        runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun openLink(c: Context, url: String) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

    companion object {
        private const val TAILSCALE = "com.tailscale.ipn"
        private const val MAX_EXTRA = 100_000 // Zeichen; größere Texte passen nicht in eine Übergabe zwischen Apps

        fun deviceName(c: Context): String =
            Settings.Global.getString(c.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: "${Build.MANUFACTURER} ${Build.MODEL}"
    }
}
