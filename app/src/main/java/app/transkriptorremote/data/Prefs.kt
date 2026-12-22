package app.transkriptorremote.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Dauerhafte Angaben: gekoppelter PC und zuletzt benutzte Sendeoptionen. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("remote", Context.MODE_PRIVATE)
    private val _pc = MutableStateFlow(sp.getString("pc", null)?.let { runCatching { json.decodeFromString<Pc>(it) }.getOrNull() })
    val pc: StateFlow<Pc?> = _pc

    var startImmediately: Boolean
        get() = sp.getBoolean("start", true)
        set(v) = sp.edit { putBoolean("start", v) }

    /** Von Videos nur die Tonspur senden. */
    var audioOnly: Boolean
        get() = sp.getBoolean("audio_only", true)
        set(v) = sp.edit { putBoolean("audio_only", v) }

    @Synchronized
    fun setPc(pc: Pc?) {
        sp.edit { if (pc == null) remove("pc") else putString("pc", json.encodeToString(Pc.serializer(), pc)) }
        _pc.value = pc
    }

    @Synchronized
    fun updatePc(change: (Pc) -> Pc) {
        val old = _pc.value ?: return
        val new = change(old)
        if (new != old) setPc(new)
    }
}
