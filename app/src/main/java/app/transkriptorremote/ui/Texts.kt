package app.transkriptorremote.ui

import android.content.Context
import android.text.format.DateUtils
import app.transkriptorremote.R
import app.transkriptorremote.data.Item
import app.transkriptorremote.net.ApiException
import java.util.Locale

fun duration(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, s / 60 % 60, s % 60) else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

fun size(c: Context, bytes: Long): String = android.text.format.Formatter.formatShortFileSize(c, bytes)

fun date(c: Context, seconds: Long): String = DateUtils.formatDateTime(c, seconds * 1000,
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)

private val ERRORS = mapOf(
    "empty" to R.string.e_empty, "all_done" to R.string.e_all_done, "busy" to R.string.e_busy, "output_dir" to R.string.e_output_dir,
    "not_running" to R.string.e_not_running, "item_missing" to R.string.e_item_missing, "item_active" to R.string.e_item_active,
    "app_busy" to R.string.e_app_busy, "empty_file" to R.string.e_empty_file, "unsupported_type" to R.string.e_unsupported_type, "too_large" to R.string.e_too_large,
    "disk_full" to R.string.e_disk_full, "file_missing" to R.string.e_file_missing, "pairing_failed" to R.string.e_pairing_failed,
    "too_many_attempts" to R.string.e_too_many_attempts, "not_paired" to R.string.e_not_paired, "route_disabled" to R.string.e_route_disabled,
    "storage" to R.string.e_storage, "unreachable" to R.string.e_unreachable,
)

fun errorText(c: Context, code: String): String = ERRORS[code]?.let(c::getString) ?: c.getString(R.string.e_other, code)

fun errorText(c: Context, e: Throwable): String = errorText(c, if (e is ApiException) e.code else "unreachable")

/** Zustand eines Eintrags: laufend der Abschnitt der Verarbeitung, sonst der Status. */
fun statusText(it: Item, stage: String): Int = if (it.active) stageText(stage) else when (it.status) {
    "done" -> R.string.st_done
    "error" -> R.string.st_error
    "cancelled" -> R.string.st_cancelled
    else -> if (it.queued) R.string.queued else R.string.st_waiting
}

fun stageText(stage: String): Int = when (stage) {
    "downloading" -> R.string.st_downloading
    "loading" -> R.string.st_loading
    "reading" -> R.string.st_reading
    "transcribing" -> R.string.st_transcribing
    "speakers" -> R.string.st_speakers
    "writing" -> R.string.st_writing
    else -> R.string.st_preparing
}

fun itemError(c: Context, it: Item): String = when (it.error) {
    "" -> ""
    "no_audio" -> c.getString(R.string.err_no_audio)
    "crash" -> c.getString(R.string.err_crash)
    else -> it.errorText.ifEmpty { c.getString(R.string.err_failed) }
}

val LANGUAGES = listOf("auto" to R.string.lang_auto, "de" to R.string.lang_de, "fr" to R.string.lang_fr, "en" to R.string.lang_en, "lb" to R.string.lang_lb)

/** Name einer Aufnahmesprache; Whisper erkennt auch andere als die fünf wählbaren. */
fun languageName(c: Context, code: String): String = LANGUAGES.firstOrNull { it.first == code }?.let { c.getString(it.second) }
    ?: Locale.forLanguageTag(code).getDisplayLanguage(c.resources.configuration.locales[0]).ifEmpty { code }
