package com.example.musica.data.lyrics

import java.text.Normalizer
import kotlin.math.abs

/** Lógica sin dependencias de Android: limpieza de nombres, elección de resultado y LRC. */

data class LyricLine(val timeMs: Long, val text: String)

data class Candidate(
    val title: String,
    val artist: String,
    /** Segundos; 0 si no se conoce. */
    val duration: Double,
    val instrumental: Boolean,
    val plain: String?,
    val synced: String?
)

/** Aclaraciones de los títulos de YouTube que LRCLIB no suele tener. */
private val NOISE = Regex(
    "\\s*[(\\[][^)\\]]*\\b(official|oficial|video|audio|lyrics?|letra|visualizer|remaster(ed|izado)?|" +
        "feat\\.?|ft\\.)[^)\\]]*[)\\]]",
    RegexOption.IGNORE_CASE
)
private val TRAILING = Regex(
    "\\s+(-\\s+(\\d{4}\\s+)?remaster(ed)?(\\s+\\d{4})?|(feat\\.|ft\\.)\\s.*)$",
    RegexOption.IGNORE_CASE
)

fun cleanTitle(title: String): String =
    title.replace(NOISE, "").replace(TRAILING, "").trim().ifEmpty { title.trim() }

fun cleanArtist(artist: String): String = artist.removeSuffix(" - Topic").trim()

/** El primer artista cuando vienen varios juntos. */
fun primaryArtist(artist: String): String =
    cleanArtist(artist).split(",", " & ", " y ", " x ", " feat. ", " ft. ").first().trim()

/** Minúsculas, sin acentos ni signos, para comparar. */
fun normalize(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

private const val SYNC_TOLERANCE = 3.0
private const val MAX_DIFFERENCE = 10.0

/**
 * Elige la mejor coincidencia, o null. Es preferible no mostrar nada a mostrar otra letra.
 * Si la duración difiere más de [SYNC_TOLERANCE] segundos, se descartan los tiempos.
 */
fun pickBest(
    candidates: List<Candidate>,
    title: String,
    artist: String,
    durationSeconds: Long
): Candidate? {
    val wantedTitle = normalize(cleanTitle(title))
    val wantedArtist = normalize(primaryArtist(artist))

    fun difference(c: Candidate) =
        if (durationSeconds <= 0 || c.duration <= 0) null else abs(c.duration - durationSeconds)

    val best = candidates.filter {
        val foundArtist = normalize(it.artist)
        normalize(cleanTitle(it.title)) == wantedTitle &&
            (wantedArtist.isEmpty() || " $foundArtist ".contains(" $wantedArtist ")) &&
            (difference(it) ?: 0.0) <= MAX_DIFFERENCE &&
            (it.instrumental || it.plain != null || it.synced != null)
    }.minWithOrNull(
        compareBy<Candidate>(
            { (difference(it) ?: MAX_DIFFERENCE) > SYNC_TOLERANCE },
            { it.synced == null },
            { difference(it) ?: MAX_DIFFERENCE }
        )
    ) ?: return null

    val canSync = difference(best)?.let { it <= SYNC_TOLERANCE } ?: false
    return if (canSync || best.synced == null) best
    else best.copy(
        synced = null,
        plain = best.plain ?: parseLrc(best.synced).joinToString("\n") { it.text }
    )
}

private val TIMESTAMP = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")

/** Acepta varias marcas por línea; ignora las etiquetas como `[ar:...]`. */
fun parseLrc(lrc: String): List<LyricLine> = lrc.lineSequence().flatMap { raw ->
    var rest = raw.trim()
    val times = mutableListOf<Long>()
    while (true) {
        val match = TIMESTAMP.find(rest)?.takeIf { it.range.first == 0 } ?: break
        val (minutes, seconds, fraction) = match.destructured
        times += minutes.toLong() * 60_000 + seconds.toLong() * 1_000 +
            fraction.padEnd(3, '0').toLong()
        rest = rest.substring(match.value.length).trimStart()
    }
    times.asSequence().map { LyricLine(it, rest) }
}.sortedBy { it.timeMs }.toList()
