package app.transkriptorremote.net

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/**
 * Holt die Tonspur aus einem Video, ohne sie neu zu kodieren. Der PC braucht für die Transkription nur den Ton; aus
 * mehreren Gigabyte werden so wenige Megabyte.
 */
object AudioTrack {
    private const val MP3 = "audio/mpeg"
    private const val AC3 = "audio/ac3"
    private const val EAC3 = "audio/eac3"
    private val RAW = setOf(MP3, AC3, EAC3) // aneinandergereihte Pakete ergeben bereits eine gültige Datei

    /** Schreibt die erste Tonspur nach [target]. Falsch, wenn es keine gibt oder ihr Format sich so nicht übernehmen lässt. */
    fun extract(context: Context, uri: Uri, target: File, progress: (Float) -> Unit, cancelled: () -> Boolean): Boolean {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return false
            val format = ex.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            ex.selectTrack(track)
            val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            val size = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
            val buf = ByteBuffer.allocateDirect(size.coerceIn(64 * 1024, 4 * 1024 * 1024))
            val written = if (mime in RAW) raw(ex, buf, target, duration, progress, cancelled) else {
                val container = when (mime) {
                    MediaFormat.MIMETYPE_AUDIO_AAC, MediaFormat.MIMETYPE_AUDIO_AMR_NB, MediaFormat.MIMETYPE_AUDIO_AMR_WB -> MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                    MediaFormat.MIMETYPE_AUDIO_OPUS, MediaFormat.MIMETYPE_AUDIO_VORBIS -> MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
                    else -> return false
                }
                mux(ex, format, container, buf, target, duration, progress, cancelled)
            }
            return written > 0
        } catch (_: IOException) {
            return false
        } catch (_: IllegalArgumentException) {
            return false
        } catch (_: IllegalStateException) {
            return false
        } catch (_: MediaCodec.CodecException) {
            return false
        } finally {
            ex.release()
        }
    }

    private inline fun each(ex: MediaExtractor, buf: ByteBuffer, duration: Long, progress: (Float) -> Unit, cancelled: () -> Boolean, write: (Int) -> Unit): Long {
        var count = 0L
        while (true) {
            if (cancelled()) return 0
            val n = ex.readSampleData(buf, 0)
            if (n < 0) return count
            write(n)
            count++
            if (duration > 0 && count % 200 == 0L) progress((ex.sampleTime.toFloat() / duration).coerceIn(0f, 1f))
            if (!ex.advance()) return count
        }
    }

    private fun raw(ex: MediaExtractor, buf: ByteBuffer, target: File, duration: Long, progress: (Float) -> Unit, cancelled: () -> Boolean): Long =
        target.outputStream().use { out ->
            val channel = out.channel
            each(ex, buf, duration, progress, cancelled) { n -> buf.position(0).limit(n); while (buf.hasRemaining()) channel.write(buf); buf.clear() }
        }

    private fun mux(ex: MediaExtractor, format: MediaFormat, container: Int, buf: ByteBuffer, target: File, duration: Long, progress: (Float) -> Unit, cancelled: () -> Boolean): Long {
        val muxer = MediaMuxer(target.path, container)
        var started = false
        try {
            val out = muxer.addTrack(format)
            muxer.start()
            started = true
            val info = MediaCodec.BufferInfo()
            val count = each(ex, buf, duration, progress, cancelled) { n ->
                info.set(0, n, ex.sampleTime.coerceAtLeast(0), MediaCodec.BUFFER_FLAG_KEY_FRAME)
                muxer.writeSampleData(out, buf, info)
            }
            if (count > 0) { started = false; muxer.stop() } // stop schreibt das Verzeichnis und meldet Fehler
            return count
        } finally {
            if (started) runCatching { muxer.stop() }
            muxer.release()
        }
    }
}
