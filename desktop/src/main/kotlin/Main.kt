package flypi

import com.example.musica.data.extractor.NewPipeMusicExtractor
import com.example.musica.data.extractor.Song
import com.example.musica.data.lyrics.LyricLine
import com.example.musica.data.podcast.PodcastRepository
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.system.exitProcess
import kotlinx.coroutines.runBlocking
import uk.co.caprica.vlcj.factory.MediaPlayerFactory

private fun vlc() = runCatching { MediaPlayerFactory("--quiet", "--no-video") }.getOrNull()

fun main(args: Array<String>) {
    if (args.firstOrNull() == "--prueba") return test(File(args[1]))
    val folder = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "FlypiMusic")
    val library = Library(File(folder, "biblioteca.json"))
    SwingUtilities.invokeLater {
        try {
            applyTheme(library.dark)
            Window(library, NewPipeMusicExtractor(), vlc()).isVisible = true
        } catch (e: Throwable) {
            JOptionPane.showMessageDialog(null, "No se pudo abrir Flypi Music:\n$e")
            exitProcess(1)
        }
    }
}

/** Reproduce hacia un archivo WAV y comprueba que haya salido audio. */
private fun decodes(source: String, wav: File): Boolean {
    wav.delete()
    val factory = MediaPlayerFactory("--quiet", "--no-video", "--aout=afile", "--audiofile-file=${wav.absolutePath}")
    val player = factory.mediaPlayers().newMediaPlayer()
    player.media().play(source)
    Thread.sleep(6000)
    player.controls().stop()
    player.release()
    factory.release()
    println("$source -> ${wav.length()} bytes de audio")
    return wav.length() > 50_000
}

/** Para la compilación: comprueba VLC y la red, y saca una captura con datos de ejemplo. */
private fun test(output: File) {
    val factory = vlc()
    println("VLC: " + (factory?.application()?.version() ?: "NO SE PUDO CARGAR"))
    // Comprueba que los complementos incluidos alcancen para decodificar, desde disco y por HTTPS
    val sources = listOf("FLYPI_M4A", "FLYPI_WEBM", "FLYPI_URL").mapNotNull(System::getenv)
    val broken = sources.filterNot { decodes(it, File(output, "salida.wav")) }
    if (broken.isNotEmpty()) {
        println("NO SE PUDO DECODIFICAR: $broken")
        exitProcess(1)
    }
    println("Decodificación correcta: ${sources.size} fuentes")
    val extractor = NewPipeMusicExtractor()
    runCatching {
        runBlocking {
            val songs = extractor.search("bach prelude")
            println("Búsqueda: ${songs.size} resultados")
            println("Audio: " + extractor.resolveAudio(songs.first()).mimeType)
        }
    }.onFailure { println("Red (no bloquea la compilación): $it") }

    runCatching {
        runBlocking {
            val repository = PodcastRepository()
            val found = repository.search("historia")
            println("Podcasts: ${found.size} resultados")
            val episodes = repository.episodes(found.first())
            println("Episodios: ${episodes.size}, primero: ${episodes.firstOrNull()?.durationSeconds} s")
            println("Audio del episodio: " + extractor.resolveAudio(episodes.first()).mimeType)
        }
    }.onFailure { println("Podcasts (no bloquea la compilación): $it") }

    val library = Library(File(output, "prueba.json"))
    SwingUtilities.invokeAndWait {
        applyTheme(true)
        val window = Window(library, extractor, factory)
        window.isVisible = true
        val songs = (1..7).map { Song("ejemplo$it", "Canción de ejemplo $it", "Artista de ejemplo", 180L + it, null) }
        window.showResults(songs)
        window.showSong(songs[0])
        window.showLyrics(
            SongLyrics("", (1..8).map { LyricLine(it * 1000L, "Línea de ejemplo número $it") }), ""
        )
        window.setLine(3500)
        window.selectLyricsTab()
    }
    Thread.sleep(2000)
    SwingUtilities.invokeAndWait {
        val window = java.awt.Window.getWindows().first { it.isVisible }
        val image = BufferedImage(window.width, window.height, BufferedImage.TYPE_INT_RGB)
        window.paint(image.createGraphics())
        ImageIO.write(image, "png", File(output, "captura.png"))
    }
    System.gc()
    // Informa la memoria usada; tasklist solo existe en Windows
    if (System.getProperty("os.name").startsWith("Windows")) {
        ProcessBuilder("tasklist", "/FI", "PID eq ${ProcessHandle.current().pid()}", "/FO", "CSV", "/NH")
            .inheritIO().start().waitFor()
    }
    exitProcess(if (factory == null) 1 else 0)
}
