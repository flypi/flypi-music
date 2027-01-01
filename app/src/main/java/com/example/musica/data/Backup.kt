package com.example.musica.data

import com.example.musica.data.extractor.Song
import org.json.JSONArray
import org.json.JSONObject

private fun songs(list: List<Song>) = JSONArray().apply {
    list.forEach {
        put(JSONObject().put("url", it.url).put("title", it.title).put("artist", it.artist)
            .put("duration", it.durationSeconds).put("thumbnail", it.thumbnailUrl))
    }
}

private fun parse(array: JSONArray?): List<Song> = List(array?.length() ?: 0) {
    val o = array!!.getJSONObject(it)
    Song(o.getString("url"), o.optString("title"), o.optString("artist"), o.optLong("duration"),
        o.optString("thumbnail").ifEmpty { null })
}

fun LibraryStore.exportJson(): String = JSONObject()
    .put("favorites", songs(favorites.value))
    .put("playlists", JSONArray().apply {
        playlists.value.forEach { put(JSONObject().put("name", it.name).put("songs", songs(it.songs))) }
    })
    .toString()

/** Suma lo importado a lo que ya hay: nunca borra. Falla antes de tocar nada si el archivo no sirve. */
fun LibraryStore.importJson(text: String) {
    val json = JSONObject(text)
    val favs = parse(json.getJSONArray("favorites"))
    val lists = json.getJSONArray("playlists").let { array ->
        List(array.length()) { array.getJSONObject(it) }.map { it.getString("name") to parse(it.getJSONArray("songs")) }
    }
    favs.asReversed().forEach { if (!isFavorite(it.url)) toggleFavorite(it) }
    lists.forEach { (name, items) ->
        val id = playlists.value.firstOrNull { it.name == name }?.id ?: createPlaylist(name)
        if (id != null) items.forEach { addToPlaylist(id, it) }
    }
}
