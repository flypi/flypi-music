package com.example.musica.data

import android.content.Context
import com.example.musica.data.extractor.Song
import java.util.Calendar
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Playlist(val id: String, val name: String, val songs: List<Song>)

/**
 * Favoritos, historial y playlists. Una sola instancia por proceso, compartida por el servicio
 * y la UI. Modificar solo desde el hilo principal.
 */
class LibraryStore private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(load(KEY_FAVORITES))
    val favorites: StateFlow<List<Song>> = _favorites.asStateFlow()

    private val _history = MutableStateFlow(load(KEY_HISTORY))
    val history: StateFlow<List<Song>> = _history.asStateFlow()

    private val _playlists = MutableStateFlow(loadPlaylists())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _listeningStats = MutableStateFlow(loadListeningStats())
    val listeningStats: StateFlow<List<ListeningStat>> = _listeningStats.asStateFlow()

    private val pendingListening = mutableMapOf<String, Pair<Song, Long>>()

    /** Devuelve el id creado, o null si el nombre está vacío. */
    fun createPlaylist(name: String): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val playlist = Playlist(UUID.randomUUID().toString(), clean, emptyList())
        savePlaylists(_playlists.value + playlist)
        return playlist.id
    }

    fun deletePlaylist(id: String) = savePlaylists(_playlists.value.filterNot { it.id == id })

    fun addToPlaylist(playlistId: String, song: Song) = updatePlaylist(playlistId) { songs ->
        if (songs.any { it.url == song.url }) songs else songs + song
    }

    /** Varias a la vez: guarda una sola vez. */
    fun addToPlaylist(playlistId: String, added: List<Song>) = updatePlaylist(playlistId) { songs ->
        (songs + added).distinctBy { it.url }
    }

    fun addFavorites(added: List<Song>) {
        _favorites.value = (_favorites.value + added).distinctBy { it.url }
        save(KEY_FAVORITES, _favorites.value)
    }

    fun removeFromPlaylist(playlistId: String, url: String) = updatePlaylist(playlistId) { songs ->
        songs.filterNot { it.url == url }
    }

    /** Ignora nombres vacíos. */
    fun renamePlaylist(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        savePlaylists(_playlists.value.map { if (it.id == id) it.copy(name = clean) else it })
    }

    /** Mueve la canción de la posición [from] a [to]. Ignora posiciones fuera de rango. */
    fun moveInPlaylist(playlistId: String, from: Int, to: Int) =
        updatePlaylist(playlistId) { songs ->
            if (from !in songs.indices || to !in songs.indices) songs
            else songs.toMutableList().apply { add(to, removeAt(from)) }
        }

    private fun updatePlaylist(id: String, change: (List<Song>) -> List<Song>) = savePlaylists(
        _playlists.value.map { if (it.id == id) it.copy(songs = change(it.songs)) else it }
    )

    fun isFavorite(url: String): Boolean = _favorites.value.any { it.url == url }

    fun toggleFavorite(song: Song) {
        _favorites.value =
            if (isFavorite(song.url)) _favorites.value.filterNot { it.url == song.url }
            else listOf(song) + _favorites.value
        save(KEY_FAVORITES, _favorites.value)
    }

    /** Lo más reciente va primero; no repite la misma canción dos veces seguidas. */
    fun addToHistory(song: Song) {
        if (_history.value.firstOrNull()?.url == song.url) return
        _history.value = (listOf(song) + _history.value).take(MAX_HISTORY)
        save(KEY_HISTORY, _history.value)
    }

    fun clearHistory() {
        _history.value = emptyList()
        save(KEY_HISTORY, _history.value)
    }

    fun recordPlay(song: Song) = updateListeningStat(song) { it.copy(plays = it.plays + 1) }

    fun recordListeningTime(song: Song, elapsedMs: Long) {
        if (elapsedMs <= 0) return
        pendingListening[song.url] = song to ((pendingListening[song.url]?.second ?: 0) + elapsedMs)
        if (pendingListening.values.sumOf { it.second } >= LISTENING_SAVE_INTERVAL_MS) flushListeningTime()
    }

    /** Escribe el tiempo acumulado: reescribir las estadísticas cada pocos segundos gasta batería. */
    fun flushListeningTime() {
        val pending = pendingListening.values.toList()
        pendingListening.clear()
        pending.forEach { (song, ms) ->
            updateListeningStat(song) { it.copy(listenedMs = it.listenedMs + ms) }
        }
    }

    fun clearListeningStats() {
        pendingListening.clear()
        _listeningStats.value = emptyList()
        prefs.edit().remove(KEY_LISTENING_STATS).apply()
    }

    private fun updateListeningStat(song: Song, update: (ListeningStat) -> ListeningStat) {
        val year = Calendar.getInstance().get(Calendar.YEAR)
        val current = _listeningStats.value
        val index = current.indexOfFirst { it.url == song.url && it.year == year }
        val previous = current.getOrNull(index) ?: ListeningStat(
            url = song.url,
            title = song.title,
            artist = song.artist,
            year = year
        )
        val updated = update(previous).copy(title = song.title, artist = song.artist)
        _listeningStats.value = if (index < 0) current + updated
        else current.toMutableList().apply { set(index, updated) }
        prefs.edit().putString(KEY_LISTENING_STATS, statsToJson(_listeningStats.value).toString()).apply()
    }

    private fun loadListeningStats(): List<ListeningStat> = runCatching {
        val array = JSONArray(prefs.getString(KEY_LISTENING_STATS, "[]"))
        List(array.length()) { index ->
            val json = array.getJSONObject(index)
            ListeningStat(
                url = json.getString("url"),
                title = json.optString("title"),
                artist = json.optString("artist"),
                year = json.getInt("year"),
                plays = json.optInt("plays"),
                listenedMs = json.optLong("listenedMs")
            )
        }
    }.getOrDefault(emptyList())

    private fun statsToJson(stats: List<ListeningStat>): JSONArray = JSONArray().apply {
        stats.forEach { stat ->
            put(
                JSONObject()
                    .put("url", stat.url)
                    .put("title", stat.title)
                    .put("artist", stat.artist)
                    .put("year", stat.year)
                    .put("plays", stat.plays)
                    .put("listenedMs", stat.listenedMs)
            )
        }
    }

    private fun load(key: String): List<Song> = runCatching {
        toSongs(JSONArray(prefs.getString(key, "[]")))
    }.getOrDefault(emptyList())

    private fun save(key: String, songs: List<Song>) {
        prefs.edit().putString(key, toJson(songs).toString()).apply()
    }

    private fun loadPlaylists(): List<Playlist> = runCatching {
        val array = JSONArray(prefs.getString(KEY_PLAYLISTS, "[]"))
        List(array.length()) {
            val json = array.getJSONObject(it)
            Playlist(json.getString("id"), json.getString("name"), toSongs(json.getJSONArray("songs")))
        }
    }.getOrDefault(emptyList())

    private fun savePlaylists(playlists: List<Playlist>) {
        _playlists.value = playlists
        val array = JSONArray()
        playlists.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("songs", toJson(it.songs))
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    private fun toSongs(array: JSONArray): List<Song> = List(array.length()) {
        val json = array.getJSONObject(it)
        Song(
            url = json.getString("url"),
            title = json.optString("title"),
            artist = json.optString("artist"),
            durationSeconds = json.optLong("duration"),
            thumbnailUrl = json.optString("art").ifEmpty { null }
        )
    }

    private fun toJson(songs: List<Song>): JSONArray {
        val array = JSONArray()
        songs.forEach {
            array.put(
                JSONObject()
                    .put("url", it.url)
                    .put("title", it.title)
                    .put("artist", it.artist)
                    .put("duration", it.durationSeconds)
                    .put("art", it.thumbnailUrl.orEmpty())
            )
        }
        return array
    }

    companion object {
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_HISTORY = "history"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_LISTENING_STATS = "listening_stats"
        private const val MAX_HISTORY = 50
        private const val LISTENING_SAVE_INTERVAL_MS = 60_000L

        @Volatile
        private var instance: LibraryStore? = null

        fun get(context: Context): LibraryStore = instance ?: synchronized(this) {
            instance ?: LibraryStore(context.applicationContext).also { instance = it }
        }
    }
}
