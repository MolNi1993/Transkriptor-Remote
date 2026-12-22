package app.transkriptorremote.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Transkriptliste und Texte auf dem Handy: Einmal geladene Texte bleiben auch ohne Verbindung zum PC lesbar. */
class Transcripts(context: Context) {
    private val dir = File(context.filesDir, "transcripts").apply { mkdirs() }
    private val index = File(dir, "index.json")
    private val _list = MutableStateFlow(runCatching { json.decodeFromString<List<Transcript>>(index.readText()) }.getOrNull())
    val list: StateFlow<List<Transcript>?> = _list
    private val _stored = MutableStateFlow(dir.list().orEmpty().filter { it.endsWith(".txt") }.map { it.removeSuffix(".txt") }.toSet())

    /** Schlüssel der Textdateien, die schon auf dem Handy liegen. */
    val stored: StateFlow<Set<String>> = _stored

    private fun file(key: String) = File(dir, "${key.filter { it.isLetterOrDigit() }}.txt")

    /** Neue Liste vom PC. Texte, die es dort nicht mehr gibt, bleiben erhalten, solange sie gelesen werden können. */
    suspend fun update(fromPc: List<Transcript>) = withContext(Dispatchers.IO) {
        val known = fromPc.map { it.key }.toSet()
        val kept = _list.value.orEmpty().filter { it.key !in known && it.text?.key in _stored.value }
        val all = (fromPc + kept).sortedByDescending { it.created }.take(MAX)
        val wanted = all.mapNotNull { it.text?.key }.toSet()
        _stored.value.filter { it !in wanted }.forEach { file(it).delete() }
        _stored.value = _stored.value.intersect(wanted)
        index.writeText(json.encodeToString(all))
        _list.value = all
    }

    suspend fun store(key: String, text: String) = withContext(Dispatchers.IO) {
        val tmp = File(dir, "tmp")
        tmp.writeText(text)
        if (tmp.renameTo(file(key))) _stored.value += key
    }

    suspend fun read(key: String): String? = withContext(Dispatchers.IO) { file(key).takeIf { it.exists() }?.readText() }

    /** Schlüssel aller Transkripte, deren Name oder Text [query] enthält. */
    suspend fun search(query: String): Set<String> = withContext(Dispatchers.IO) {
        _list.value.orEmpty().filter { t ->
            t.name.contains(query, ignoreCase = true) || t.text?.key?.takeIf { it in _stored.value }?.let { read(it)?.contains(query, ignoreCase = true) } == true
        }.map { it.key }.toSet()
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        _list.value = null
        _stored.value = emptySet()
    }

    private companion object { const val MAX = 300 }
}

/** Eine Zeile des Transkripts, zerlegt in Zeit, Sprecher und Text. */
data class Line(val time: String, val speaker: String, val text: String)

/** Zerlegt eine Textdatei des PCs: Kopfzeilen bis zur ersten Leerzeile, danach der Inhalt. */
fun parseTranscript(raw: String, withSpeakers: Boolean): List<Line> {
    val lines = raw.removePrefix("\uFEFF").lines()
    val body = lines.drop(lines.indexOfFirst { it.isBlank() } + 1)
    val time = Regex("""^\[(\d+:\d\d:\d\d)] (.*)$""")
    val speaker = Regex("""^([^:：\[\]]{1,24}?\d{1,2})\s?[:：]\s?(.*)$""")
    return body.filter { it.isNotBlank() }.map { l ->
        val m = time.find(l)
        val rest = m?.groupValues?.get(2) ?: l
        val s = if (withSpeakers) speaker.find(rest) else null
        Line(m?.groupValues?.get(1).orEmpty(), s?.groupValues?.get(1).orEmpty(), s?.groupValues?.get(2) ?: rest)
    }
}
