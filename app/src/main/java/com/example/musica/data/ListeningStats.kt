package com.example.musica.data

data class ListeningStat(
    val url: String,
    val title: String,
    val artist: String,
    val year: Int,
    val plays: Int = 0,
    val listenedMs: Long = 0
)

data class WrappedSummary(
    val year: Int,
    val totalPlays: Int,
    val listenedMs: Long,
    val uniqueSongs: Int,
    val topArtist: String?,
    val topArtistPlays: Int,
    val topSongs: List<ListeningStat>
)

fun List<ListeningStat>.wrappedSummary(year: Int): WrappedSummary {
    val yearStats = filter { it.year == year }
    val artists = yearStats
        .groupBy { it.artist.trim().ifEmpty { "Artista desconocido" } }
        .mapValues { (_, songs) -> songs.sumOf { it.plays } }
    val topArtist = artists.maxByOrNull { it.value }
    return WrappedSummary(
        year = year,
        totalPlays = yearStats.sumOf { it.plays },
        listenedMs = yearStats.sumOf { it.listenedMs },
        uniqueSongs = yearStats.count { it.plays > 0 },
        topArtist = topArtist?.key,
        topArtistPlays = topArtist?.value ?: 0,
        topSongs = yearStats.sortedWith(
            compareByDescending<ListeningStat> { it.plays }
                .thenByDescending { it.listenedMs }
        ).take(5)
    )
}
