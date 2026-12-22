package app.transkriptorremote.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64

val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false; coerceInputValues = true }

/** Zustand des PCs, wie ihn GET /api/v1/state liefert (docs/FERNZUGRIFF.md im Projekt Transkriptor). */
@Serializable
data class Snapshot(
    val rev: Long = 0,
    val app: String = "",
    val version: String = "",
    val server: String = "",
    @SerialName("server_id") val serverId: String = "",
    val port: Int = 0,
    val lan: List<String> = emptyList(),
    val tailscale: List<String> = emptyList(),
    val route: String = "",
    val running: Boolean = false,
    val paused: Boolean = false,
    val current: Int? = null,
    val stage: String = "",
    @SerialName("stage_pct") val stagePct: Int? = null,
    val progress: Float = 0f,
    @SerialName("batch_done") val batchDone: Int = 0,
    @SerialName("batch_total") val batchTotal: Int = 0,
    val elapsed: Int = 0,
    val eta: Int? = null,
    /** Rechenwerk des laufenden Vorgangs: "cuda" oder "cpu" */
    val device: String = "",
    val gpu: String = "",
    @SerialName("gpu_ready") val gpuReady: Boolean = false,
    val items: List<Item> = emptyList(),
    val settings: PcSettings = PcSettings(),
    val models: List<Model> = emptyList(),
    val formats: List<String> = DEFAULT_FORMATS,
) {
    val currentItem: Item? get() = items.firstOrNull { it.id == current }
}

val DEFAULT_FORMATS = listOf("mp3", "aac", "m4a", "wav", "flac", "ogg", "oga", "opus", "wma", "amr", "mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "3gp")

/** Eine Aufnahme in der Liste des PCs. */
@Serializable
data class Item(
    val id: Int = 0,
    val name: String = "",
    val status: String = "waiting",
    val stage: String = "",
    val fraction: Float = 0f,
    val seconds: Int = 0,
    val language: String = "",
    val speakers: Int = 0,
    val error: String = "",
    @SerialName("error_text") val errorText: String = "",
    val outputs: List<PcFile> = emptyList(),
    val remote: Boolean = false,
    val queued: Boolean = false,
) {
    val finished: Boolean get() = status == "done" || status == "error" || status == "cancelled"
    val active: Boolean get() = status == "running"
}

@Serializable
data class PcFile(val key: String, val name: String, val size: Long = 0) {
    val isText: Boolean get() = name.endsWith(".txt", ignoreCase = true)
}

@Serializable
data class PcSettings(
    @SerialName("rec_language") val language: String = "auto",
    val model: String = "",
    val device: String = "auto",
    @SerialName("out_format") val format: String = "both",
    val timestamps: Boolean = true,
    val diarize: Boolean = false,
    @SerialName("num_speakers") val speakers: Int = 0,
)

@Serializable
data class Model(val id: String, val name: String, @SerialName("size_mb") val sizeMb: Int = 0, val installed: Boolean = false)

/** Ein fertiges Transkript auf dem PC mit seinen Dateien (TXT und/oder PDF). */
@Serializable
data class Transcript(
    val key: String,
    val name: String,
    val duration: Int = 0,
    val language: String = "",
    val speakers: Int = 0,
    val created: Long = 0,
    val files: List<PcFile> = emptyList(),
) {
    val text: PcFile? get() = files.firstOrNull { it.isText }
    val pdf: PcFile? get() = files.firstOrNull { !it.isText }
}

@Serializable
data class Library(val transcripts: List<Transcript> = emptyList())

@Serializable
data class Added(val id: Int = 0, @SerialName("start_error") val startError: String = "")

/** Vorgaben, die nur für die gerade gesendeten Aufnahmen gelten. */
@Serializable
data class SendOptions(val language: String = "auto", val diarize: Boolean = false, val start: Boolean = true, val audioOnly: Boolean = true)

/** Welche Wege die App zum PC nehmen darf. */
enum class Mode { AUTO, LAN, TAILSCALE }

/** Der gekoppelte PC. */
@Serializable
data class Pc(
    val serverId: String,
    val name: String,
    val port: Int,
    val lan: List<String>,
    val tailscale: List<String>,
    val fingerprint: String,
    val token: String = "",
    val mode: Mode = Mode.AUTO,
)

/** Inhalt des QR-Codes: transkriptor://pair?d=<base64url(JSON)> */
data class PairLink(val pc: Pc, val code: String) {
    @Serializable
    private data class Raw(
        val v: Int, val n: String = "PC", val i: String, val p: Int,
        val l: List<String> = emptyList(), val t: List<String> = emptyList(), val f: String, val c: String,
    )

    companion object {
        const val SCHEME = "transkriptor"
        private val PATTERN = Regex("""transkriptor://pair\?d=([A-Za-z0-9_-]+)""")

        fun parse(text: String?): PairLink? {
            val data = PATTERN.find(text ?: return null)?.groupValues?.get(1) ?: return null
            return runCatching {
                val r = json.decodeFromString<Raw>(String(Base64.getUrlDecoder().decode(data), Charsets.UTF_8))
                require(r.v == 1 && r.p in 1..65535 && Base64.getUrlDecoder().decode(r.f).size == 32)
                PairLink(Pc(r.i, r.n, r.p, r.l, r.t, r.f), r.c)
            }.getOrNull()
        }
    }
}
