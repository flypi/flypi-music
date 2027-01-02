package com.example.musica.data

import com.example.musica.data.extractor.MusicExtractor
import com.example.musica.data.extractor.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class Shelf(val title: String, val songs: List<Song>)

/** Artistas que más se escuchan: pesan las reproducciones, los favoritos y lo reciente. */
fun topArtists(stats: List<ListeningStat>, favorites: List<Song>, history: List<Song>): List<String> {
    val score = HashMap<String, Int>()
    fun add(artist: String, points: Int) {
        if (artist.isNotBlank()) score.merge(artist.trim(), points, Int::plus)
    }
    stats.forEach { add(it.artist, it.plays) }
    favorites.forEach { add(it.artist, 3) }
    history.take(20).forEach { add(it.artist, 1) }
    return score.entries.sortedByDescending { it.value }.take(3).map { it.key }
}

/** Arma las filas del inicio. [known] son las canciones ya escuchadas o guardadas. */
suspend fun recommend(extractor: MusicExtractor, artists: List<String>, known: Set<String>): List<Shelf> {
    suspend fun find(query: String): List<Song> = try {
        extractor.search(query).distinctBy { it.url }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }
    // Sin historial todavía: selecciones generales
    if (artists.isEmpty()) {
        return listOf("Éxitos del momento" to "éxitos del momento", "Para arrancar" to "música latina")
            .map { (title, query) -> Shelf(title, find(query).take(12)) }
            .filter { it.songs.isNotEmpty() }
    }
    // En paralelo: tarda lo que la búsqueda más lenta y no la suma de todas
    val perArtist = coroutineScope {
        artists.map { artist ->
            async { Shelf("Porque escuchás $artist", find("$artist mix").filter { it.url !in known }.take(12)) }
        }.awaitAll()
    }.filter { it.songs.isNotEmpty() }
    // Mezcla: una de cada artista por turno
    val mix = (0 until 12).flatMap { i -> perArtist.mapNotNull { it.songs.getOrNull(i) } }
        .distinctBy { it.url }.take(20)
    return if (mix.isEmpty()) emptyList() else listOf(Shelf("Descubrimientos para vos", mix)) + perArtist
}
