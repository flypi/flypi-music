package com.example.musica.data.lyrics

import android.content.Context
import android.net.Uri
import com.example.musica.data.extractor.Song
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface Lyrics {
    /** [lines] viene vacío si la letra no está sincronizada. */
    data class Text(val plain: String, val lines: List<LyricLine>) : Lyrics
    data object Instrumental : Lyrics
    data object NotFound : Lyrics
}

/**
 * Letras desde LRCLIB, con caché en memoria y en `cacheDir/lyrics`.
 * Los errores de red no se guardan; "sin letra" se vuelve a consultar a los 7 días.
 */
class LyricsRepository(context: Context) {

    private val dir = File(context.cacheDir, "lyrics")
    private val memory = ConcurrentHashMap<String, Lyrics>()

    /** Lanza [IOException] u otra excepción si no se pudo consultar. */
    suspend fun get(song: Song): Lyrics = withContext(Dispatchers.IO) {
        memory[song.url]?.let { return@withContext it }
        val file = File(dir, hash(song.url))
        val result = read(file) ?: fetch(song).also { write(file, it) }
        memory[song.url] = toLyrics(result)
        memory.getValue(song.url)
    }

    private fun fetch(song: Song): JSONObject {
        val title = cleanTitle(song.title)
        val artist = primaryArtist(song.artist)
        fun best(params: Map<String, String>) =
            pickBest(search(params), song.title, song.artist, song.durationSeconds)

        // Primero por campos; si no hay coincidencia, búsqueda libre
        val found = best(mapOf("track_name" to title, "artist_name" to artist))
            ?: best(mapOf("q" to "$title $artist".trim()))
        return JSONObject()
            .put("found", found != null)
            .put("instrumental", found?.instrumental == true)
            .put("plain", found?.plain.orEmpty())
            .put("synced", found?.synced.orEmpty())
    }

    private fun search(params: Map<String, String>): List<Candidate> {
        val url = Uri.parse("https://lrclib.net/api/search").buildUpon()
            .apply { params.forEach { (key, value) -> appendQueryParameter(key, value) } }
            .build()
            .toString()
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return emptyList()
            if (code != HttpURLConnection.HTTP_OK) throw IOException("LRCLIB respondió $code")
            val array = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            return List(array.length()) {
                val json = array.getJSONObject(it)
                Candidate(
                    title = json.text("trackName").orEmpty(),
                    artist = json.text("artistName").orEmpty(),
                    duration = json.optDouble("duration", 0.0),
                    instrumental = json.optBoolean("instrumental"),
                    plain = json.text("plainLyrics"),
                    synced = json.text("syncedLyrics")
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    /** `optString` devuelve "null" para un null de JSON. */
    private fun JSONObject.text(name: String): String? =
        if (isNull(name)) null else optString(name).ifBlank { null }

    private fun toLyrics(json: JSONObject): Lyrics {
        if (!json.optBoolean("found")) return Lyrics.NotFound
        if (json.optBoolean("instrumental")) return Lyrics.Instrumental
        val lines = parseLrc(json.optString("synced"))
        val plain = json.optString("plain").ifBlank { lines.joinToString("\n") { it.text } }
        return if (plain.isBlank()) Lyrics.NotFound else Lyrics.Text(plain, lines)
    }

    private fun read(file: File): JSONObject? = runCatching {
        val json = JSONObject(file.readText())
        val expired = !json.optBoolean("found") &&
            System.currentTimeMillis() - file.lastModified() > NOT_FOUND_TTL
        json.takeUnless { expired }
    }.getOrNull()

    /** Si no se puede guardar, la letra se muestra igual. */
    private fun write(file: File, json: JSONObject) {
        runCatching {
            dir.mkdirs()
            file.writeText(json.toString())
        }
    }

    private fun hash(text: String) = MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }

    private companion object {
        const val USER_AGENT = "FlypiMusic/0.1 (Android)"
        const val NOT_FOUND_TTL = 7L * 24 * 60 * 60 * 1000
    }
}
