package app.transkriptorremote

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.IntentCompat
import app.transkriptorremote.net.Transfers
import app.transkriptorremote.ui.Controller
import app.transkriptorremote.ui.RemoteTheme
import app.transkriptorremote.ui.SendSheet
import kotlinx.coroutines.launch

/** Kleines Fenster beim Teilen aus einer anderen App: Aufnahmen an den PC senden. */
class ShareActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(Language.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val controller = Controller(app)
        if (app.prefs.pc.value == null) {
            Toast.makeText(this, R.string.not_paired_share, Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        val uris = uris(intent)
        if (uris.isEmpty()) { finish(); return }
        val names = uris.map { Transfers.nameOf(this, it) }
        val busy = mutableStateOf(false)
        // Meldungen (nicht unterstützt, nicht lesbar) hier als Toast, das Fenster schließt sich gleich
        job = app.scope.launch { controller.messages.collect { Toast.makeText(app, it, Toast.LENGTH_LONG).show() } }
        setContent {
            val link by app.link.state.collectAsState()
            val snap by app.link.snapshot.collectAsState()
            val transfers by app.transfers.list.collectAsState()
            RemoteTheme {
                SendSheet(names, controller.sendDefaults(snap), link, if (busy.value) transfers.firstOrNull { it.preparing }?.progress ?: 0f else null, onClose = ::finish) { options ->
                    busy.value = true
                    // das Fenster bleibt offen, bis alles übernommen ist: So lange darf die App die Dateien lesen
                    controller.addFiles(uris, options) { ok -> if (ok) sent() else finish() }
                }
            }
        }
    }

    private var job: kotlinx.coroutines.Job? = null

    private fun sent() {
        Toast.makeText(this, R.string.on_its_way, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun uris(i: Intent): List<Uri> = when (i.action) {
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
    }.filter { it.scheme == "content" && it.authority != "$packageName.files" } // keine Dateien dieser App selbst

    override fun onStart() { super.onStart(); app.onVisible() }
    override fun onStop() { app.onHidden(); super.onStop() }
    override fun onDestroy() {
        val j = job
        app.scope.launch { kotlinx.coroutines.delay(500); j?.cancel() }
        super.onDestroy()
    }
}
