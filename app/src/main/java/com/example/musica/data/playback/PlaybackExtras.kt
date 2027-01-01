package com.example.musica.data.playback

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/** Reglas compartidas por Android y PC. */
object PlaybackRules {
    val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
    const val FADE_MS = 3_000L
    private const val LONG_AUDIO_MS = 15 * 60_000L
    private const val END_MARGIN_MS = 30_000L

    /** Solo los audios largos (podcasts, mezclas) se retoman donde quedaron. */
    fun isLong(durationMs: Long) = durationMs >= LONG_AUDIO_MS

    /** La posición a recordar, o null si conviene empezar de cero la próxima vez. */
    fun resumePoint(positionMs: Long, durationMs: Long): Long? =
        positionMs.takeIf { isLong(durationMs) && it > 10_000 && it < durationMs - END_MARGIN_MS }

    /** Volumen de 0 a 1: sube al empezar y baja al terminar. */
    fun fade(positionMs: Long, durationMs: Long): Float {
        if (durationMs < FADE_MS * 3) return 1f
        return (minOf(positionMs, durationMs - positionMs).toFloat() / FADE_MS).coerceIn(0.05f, 1f)
    }

    fun videoId(url: String): String? =
        Regex("""(?:[?&]v=|youtu\.be/)([\w-]{11})""").find(url)?.groupValues?.get(1)

    fun isLocal(url: String) = url.startsWith("content:") || url.startsWith("file:")
}

data class Segment(val startMs: Long, val endMs: Long)

/** Partes sin música según SponsorBlock (https://sponsor.ajay.app, datos CC BY-NC-SA 4.0). */
class SponsorBlock {
    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    /** Bloquea: llamar fuera del hilo de la interfaz. Ante cualquier error, no se salta nada. */
    fun nonMusic(songUrl: String): List<Segment> = runCatching {
        val id = PlaybackRules.videoId(songUrl) ?: return emptyList()
        val request = Request.Builder()
            .url("https://sponsor.ajay.app/api/skipSegments?videoID=$id&category=music_offtopic")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val array = JSONArray(response.body?.string().orEmpty())
            List(array.length()) {
                val pair = array.getJSONObject(it).getJSONArray("segment")
                Segment((pair.getDouble(0) * 1000).toLong(), (pair.getDouble(1) * 1000).toLong())
            }
        }
    }.getOrDefault(emptyList())
}
