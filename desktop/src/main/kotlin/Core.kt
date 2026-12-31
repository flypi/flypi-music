package flypi

import com.example.musica.data.extractor.Song
import com.example.musica.data.lyrics.Candidate
import com.example.musica.data.lyrics.LyricLine
import com.example.musica.data.lyrics.cleanTitle
import com.example.musica.data.lyrics.parseLrc
import com.example.musica.data.lyrics.pickBest
import com.example.musica.data.lyrics.primaryArtist
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class Playlist(val name: String, val songs: MutableList<Song> = mutableListOf())

/** Favoritos, historial y playlists en un JSON dentro de la carpeta del usuario. */
class Library(private val file: File) {
    val favorites = mutableListOf<Song>()
    val history = mutableListOf<Song>()
    val playlists = mutableListOf<Playlist>()
    var dark = true
    var volume = 80

    init {
        if (file.exists()) runCatching {
            val json = JSONObject(file.readText())
            favorites += songs(json.optJSONArray("favorites"))
            history += songs(json.optJSONArray("history"))
            val lists = json.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until lists.length()) {
                val item = lists.getJSONObject(i)
                playlists += Playlist(item.getString("name"), songs(item.optJSONArray("songs")))
            }
            dark = json.optBoolean("dark", true)
            volume = json.optInt("volume", 80)
        }.onFailure {
            // Un archivo dañado se aparta para no pisarlo al guardar
            file.copyTo(File(file.path + ".roto"), overwrite = true)
        }
    }

    fun isFavorite(song: Song) = favorites.any { it.url == song.url }

    fun toggleFavorite(song: Song) {
        if (!favorites.removeAll { it.url == song.url }) favorites.add(0, song)
        save()
    }

    fun addToHistory(song: Song) {
        history.removeAll { it.url == song.url }
        history.add(0, song)
        while (history.size > 50) history.removeAt(history.lastIndex)
        save()
    }

    fun save() {
        val json = JSONObject()
            .put("favorites", array(favorites))
            .put("history", array(history))
            .put("playlists", JSONArray(playlists.map { JSONObject().put("name", it.name).put("songs", array(it.songs)) }))
            .put("dark", dark)
            .put("volume", volume)
        file.parentFile.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.writeText(json.toString())
        temp.copyTo(file, overwrite = true)
        temp.delete()
    }

    private fun array(list: List<Song>) = JSONArray(list.map {
        JSONObject().put("url", it.url).put("title", it.title).put("artist", it.artist)
            .put("duration", it.durationSeconds).put("thumbnail", it.thumbnailUrl ?: "")
    })

    private fun songs(array: JSONArray?): MutableList<Song> = MutableList(array?.length() ?: 0) {
        val item = array!!.getJSONObject(it)
        Song(
            item.getString("url"), item.optString("title"), item.optString("artist"),
            item.optLong("duration"), item.optString("thumbnail").ifEmpty { null }
        )
    }
}

class SongLyrics(val plain: String, val lines: List<LyricLine>)

/** Letras desde LRCLIB. Devuelve null si no hay coincidencia segura. */
class LyricsClient(private val client: OkHttpClient = OkHttpClient()) {

    fun get(song: Song): SongLyrics? {
        val title = cleanTitle(song.title)
        val artist = primaryArtist(song.artist)
        fun best(query: String) = pickBest(search(query), song.title, song.artist, song.durationSeconds)
        val found = best("track_name=${encode(title)}&artist_name=${encode(artist)}")
            ?: best("q=${encode("$title $artist".trim())}")
            ?: return null
        if (found.instrumental) return SongLyrics("Tema instrumental", emptyList())
        val lines = found.synced?.let(::parseLrc).orEmpty()
        val plain = found.plain ?: lines.joinToString("\n") { it.text }
        return if (plain.isBlank()) null else SongLyrics(plain, lines)
    }

    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

    private fun search(query: String): List<Candidate> {
        val request = Request.Builder()
            .url("https://lrclib.net/api/search?$query")
            .header("User-Agent", "FlypiMusic/0.1 (PC)")
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 404) return emptyList()
            if (!response.isSuccessful) throw IOException("LRCLIB respondió ${response.code}")
            val array = JSONArray(response.body!!.string())
            return List(array.length()) {
                val json = array.getJSONObject(it)
                fun text(name: String) = if (json.isNull(name)) null else json.optString(name).ifBlank { null }
                Candidate(
                    text("trackName").orEmpty(), text("artistName").orEmpty(),
                    json.optDouble("duration", 0.0), json.optBoolean("instrumental"),
                    text("plainLyrics"), text("syncedLyrics")
                )
            }
        }
    }
}
