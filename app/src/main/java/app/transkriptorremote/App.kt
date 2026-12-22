package app.transkriptorremote

import android.app.Application
import android.content.Context
import android.content.res.Resources
import app.transkriptorremote.data.Prefs
import app.transkriptorremote.data.Transcripts
import app.transkriptorremote.net.Link
import app.transkriptorremote.net.Transfers
import app.transkriptorremote.service.LinkService
import app.transkriptorremote.service.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs by lazy { Prefs(this) }
    val link by lazy { Link(this, prefs, scope) }
    val transfers by lazy { Transfers(this, link, scope) }
    val transcripts by lazy { Transcripts(this) }

    /** Anzahl sichtbarer Fenster der App; nur dann darf Android den Dienst starten. */
    var visible = 0
        private set

    override fun onCreate() {
        super.onCreate()
        applyLanguage()
    }

    private var localized: Context? = null

    /** Meldungen und Benachrichtigungen holen ihre Texte über die Anwendung, sie folgen damit der gewählten Sprache. */
    override fun getResources(): Resources = localized?.resources ?: super.getResources()

    fun applyLanguage() {
        localized = Language.wrap(baseContext)
        Notifications.createChannels(this)
    }

    fun onVisible() {
        if (visible++ == 0) link.acquire()
        // Solange etwas übertragen oder transkribiert wird, hält ein Dienst die Verbindung auch im Hintergrund
        if (watcher == null) watcher = scope.launch {
            combine(transfers.list, link.snapshot) { l, s -> l.any { it.error.isEmpty() } || s?.running == true }.distinctUntilChanged().collect {
                if (it && visible > 0) LinkService.start(this@App)
            }
        } else if (transfers.pending || link.snapshot.value?.running == true) LinkService.start(this)
    }

    fun onHidden() {
        visible = (visible - 1).coerceAtLeast(0)
        if (visible == 0) link.release()
    }

    private var watcher: kotlinx.coroutines.Job? = null
}

val Context.app: App get() = applicationContext as App
