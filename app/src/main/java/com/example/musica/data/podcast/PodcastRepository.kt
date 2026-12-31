package com.example.musica.data.podcast

import com.example.musica.data.extractor.Song
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class Podcast(
    val id: String,
    val title: String,
    val detail: String,
    val thumbnailUrl: String?
)

/**
 * Podcasts de YouTube Music, sin iniciar sesión.
 * Las consultas siguen las de ytmusicapi (https://github.com/sigma67/ytmusicapi, licencia MIT).
 * Cada episodio es un [Song], así funciona con la cola, favoritos, playlists y descargas.
 */
class PodcastRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun search(query: String): List<Podcast> = withContext(Dispatchers.IO) {
        val response = post("search", JSONObject().put("query", query).put("params", PODCAST_FILTER))
        response.findAll("musicResponsiveListItemRenderer").mapNotNull(::podcast).distinctBy { it.id }
    }

    /** Los episodios más nuevos, de a páginas de unos 100. */
    suspend fun episodes(podcast: Podcast): List<Song> = withContext(Dispatchers.IO) {
        val body = JSONObject().put("browseId", podcast.id)
        var response = post("browse", body)
        val episodes = mutableListOf<Song>()
        var pages = 1
        while (true) {
            episodes += response.findAll("musicMultiRowListItemRenderer").mapNotNull { episode(it, podcast) }
            val token = response.findAll("nextContinuationData").firstOrNull()?.optString("continuation")
            if (token.isNullOrEmpty() || pages++ >= MAX_PAGES) break
            response = post("browse", body, "&ctoken=$token&continuation=$token")
        }
        episodes.distinctBy { it.url }
    }

    private fun post(endpoint: String, body: JSONObject, extra: String = ""): JSONObject {
        val today = SimpleDateFormat("yyyyMMdd", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
        // En inglés para poder leer las duraciones ("1 hr 5 min")
        val context = JSONObject().put(
            "client",
            JSONObject().put("clientName", "WEB_REMIX").put("clientVersion", "1.$today.01.00")
                .put("hl", "en").put("gl", Locale.getDefault().country.ifEmpty { "US" })
        )
        val payload = JSONObject(body.toString()).put("context", context)
        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?alt=json$extra")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0")
            .header("Origin", "https://music.youtube.com")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return client.newCall(request).execute().use {
            if (!it.isSuccessful) throw IOException("YouTube Music respondió ${it.code}")
            JSONObject(it.body?.string().orEmpty())
        }
    }

    private fun podcast(item: JSONObject): Podcast? {
        val id = item.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            ?.optString("browseId").orEmpty()
        if (!id.startsWith("MPSP")) return null
        val columns = item.findAll("musicResponsiveListItemFlexColumnRenderer")
        val title = columns.getOrNull(0)?.optJSONObject("text").text()
        if (title.isEmpty()) return null
        return Podcast(id, title, columns.getOrNull(1)?.optJSONObject("text").text(), thumbnail(item))
    }

    private fun episode(item: JSONObject, podcast: Podcast): Song? {
        val video = item.optJSONObject("onTap")?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
        val title = item.optJSONObject("title").text()
        if (video.isEmpty() || title.isEmpty()) return null
        val duration = item.findAll("musicPlaybackProgressRenderer").firstOrNull()
            ?.optJSONObject("durationText").text()
        return Song(
            url = "https://music.youtube.com/watch?v=$video",
            title = title,
            artist = podcast.title,
            durationSeconds = seconds(duration),
            thumbnailUrl = thumbnail(item) ?: podcast.thumbnailUrl
        )
    }

    private fun thumbnail(item: JSONObject): String? {
        val list = item.optJSONObject("thumbnail")?.findAll("musicThumbnailRenderer")?.firstOrNull()
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails") ?: return null
        return list.optJSONObject(list.length() - 1)?.optString("url")?.ifEmpty { null }
    }

    private fun seconds(text: String): Long =
        Regex("""(\d+)\s*(hr|min|sec)""").findAll(text).sumOf {
            val value = it.groupValues[1].toLong()
            when (it.groupValues[2]) {
                "hr" -> value * 3600
                "min" -> value * 60
                else -> value
            }
        }

    private fun JSONObject?.text(): String {
        val runs = this?.optJSONArray("runs") ?: return ""
        return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }
    }

    /** Busca los objetos con esa clave en cualquier nivel, en el orden en que aparecen las listas. */
    private fun JSONObject.findAll(name: String): List<JSONObject> {
        val found = mutableListOf<JSONObject>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> node.keys().forEach { key ->
                    val child = node.opt(key)
                    if (key == name && child is JSONObject) found += child else walk(child)
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
            }
        }
        walk(this)
        return found
    }

    private companion object {
        const val PODCAST_FILTER = "EgWKAQJQAWoMEA4QChADEAQQCRAF"
        const val MAX_PAGES = 3
    }
}
