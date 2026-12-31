package com.example.musica.data

import android.content.Context
import com.example.musica.data.extractor.MusicExtractor
import com.example.musica.data.extractor.NewPipeMusicExtractor
import com.example.musica.data.extractor.PlayableAudio
import com.example.musica.data.extractor.Song
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

enum class DownloadStatus { DOWNLOADING, DONE, ERROR }

data class Download(
    val song: Song,
    val status: DownloadStatus,
    val bytes: Long = 0,
    /** De 0 a 1 mientras descarga; null si todavía no se conoce el tamaño. No se guarda. */
    val progress: Float? = null,
    val error: String? = null
)

/**
 * Descargas para escuchar sin conexión, en `filesDir/downloads` (aparte de la caché LRU).
 * Una sola instancia por proceso. Modificar solo desde el hilo principal; [fileFor] se
 * puede llamar desde cualquier hilo.
 *
 * Las descargas viven mientras viva el proceso de la app: si Android lo cierra, quedan
 * marcadas con error y se pueden reintentar.
 */
class DownloadStore private constructor(context: Context) {

    private val dir = File(context.filesDir, "downloads").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    private val extractor: MusicExtractor by lazy { NewPipeMusicExtractor() }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val slots = Semaphore(MAX_PARALLEL)
    private val jobs = HashMap<String, Job>()

    private val _downloads = MutableStateFlow(load())

    /** Por URL de canción, en el orden en que se pidieron. */
    val downloads: StateFlow<Map<String, Download>> = _downloads.asStateFlow()

    init {
        // Restos de descargas que quedaron a medias
        dir.listFiles()?.filter { it.name.endsWith(PART) }?.forEach { it.delete() }
    }

    /** El archivo completo de la canción, o null si no está descargada. */
    fun fileFor(songUrl: String): File? = target(songUrl).takeIf { it.isFile }

    /** No hace nada si la canción ya está descargada o descargándose. */
    fun download(song: Song) {
        if (song.url in jobs) return
        if (_downloads.value[song.url]?.status == DownloadStatus.DONE &&
            fileFor(song.url) != null
        ) return
        put(Download(song, DownloadStatus.DOWNLOADING))

        val job = scope.launch(start = CoroutineStart.LAZY) {
            val part = File(dir, "${UUID.randomUUID()}$PART")
            try {
                slots.withPermit {
                    withContext(Dispatchers.IO) { fetchWithRetry(song, part) }
                }
                val file = target(song.url)
                if (!part.renameTo(file)) throw IOException("No se pudo guardar el archivo")
                put(Download(song, DownloadStatus.DONE, bytes = file.length()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                val message =
                    if (dir.usableSpace < FREE_MARGIN) NO_SPACE
                    else e.message ?: "Falló la descarga"
                put(Download(song, DownloadStatus.ERROR, error = message))
            } finally {
                part.delete()
                // Puede haber una descarga más nueva de la misma canción
                if (jobs[song.url] === coroutineContext[Job]) jobs.remove(song.url)
            }
        }
        jobs[song.url] = job
        job.start()
    }

    /** Borra la descarga, o la cancela si está en curso. */
    fun remove(songUrl: String) {
        jobs.remove(songUrl)?.cancel()
        target(songUrl).delete()
        _downloads.value = _downloads.value - songUrl
        save()
    }

    private suspend fun fetchWithRetry(song: Song, part: File) {
        try {
            fetch(song, extractor.resolveAudio(song), part)
        } catch (e: ExpiredUrlException) {
            // URL vencida: se extrae otra y se empieza de cero
            fetch(song, extractor.resolveAudio(song), part)
        }
    }

    /** Baja el audio por tramos; YouTube frena las descargas pedidas de una sola vez. */
    private suspend fun fetch(song: Song, audio: PlayableAudio, part: File) {
        var position = 0L
        var total = -1L
        part.outputStream().use { output ->
            do {
                currentCoroutineContext().ensureActive()
                val request = Request.Builder()
                    .url(audio.url)
                    .header("User-Agent", audio.userAgent)
                    .header("Range", "bytes=$position-${position + CHUNK - 1}")
                    .build()
                client.newCall(request).execute().use { response ->
                    val code = response.code
                    if (code == 403 || code == 410) throw ExpiredUrlException()
                    // 200 significa que el servidor mandó el archivo entero
                    if (code != 206 && !(code == 200 && position == 0L)) {
                        throw IOException("El servidor respondió $code")
                    }
                    val body = checkNotNull(response.body)
                    if (total < 0) {
                        total = if (code == 206) {
                            response.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
                                ?: throw IOException("El servidor no informó el tamaño")
                        } else body.contentLength()
                        if (total > 0 && dir.usableSpace < total + FREE_MARGIN) {
                            throw IOException(NO_SPACE)
                        }
                    }
                    val read = body.byteStream().copyTo(output)
                    if (read == 0L) throw IOException("La descarga se cortó")
                    position += read
                    if (code == 200 && total < 0) total = position
                }
                if (total > 0) report(song.url, (position.toFloat() / total).coerceAtMost(1f))
            } while (position < total)
        }
        if (position != total) throw IOException("La descarga quedó incompleta")
    }

    private suspend fun report(songUrl: String, progress: Float) {
        // Si se canceló, withContext no llega a ejecutar el bloque
        withContext(Dispatchers.Main) {
            val current = _downloads.value[songUrl] ?: return@withContext
            _downloads.value = _downloads.value + (songUrl to current.copy(progress = progress))
        }
    }

    private fun put(download: Download) {
        _downloads.value = _downloads.value + (download.song.url to download)
        save()
    }

    private fun target(songUrl: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(songUrl.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.audio")
    }

    private fun load(): Map<String, Download> = runCatching {
        val array = JSONArray(prefs.getString(KEY, "[]"))
        val result = LinkedHashMap<String, Download>()
        for (i in 0 until array.length()) {
            val json = array.getJSONObject(i)
            val song = Song(
                url = json.getString("url"),
                title = json.optString("title"),
                artist = json.optString("artist"),
                durationSeconds = json.optLong("duration"),
                thumbnailUrl = json.optString("art").ifEmpty { null }
            )
            val file = target(song.url)
            val download = when (json.optString("status")) {
                // Marcada como descargada pero sin archivo: se descarta
                DownloadStatus.DONE.name ->
                    if (file.isFile) Download(song, DownloadStatus.DONE, file.length()) else null
                DownloadStatus.DOWNLOADING.name ->
                    // El proceso pudo morir justo después de guardar el archivo
                    if (file.isFile) Download(song, DownloadStatus.DONE, file.length())
                    else Download(song, DownloadStatus.ERROR, error = "Descarga interrumpida")
                else -> Download(
                    song, DownloadStatus.ERROR, error = json.optString("error").ifEmpty { null }
                )
            }
            if (download != null) result[song.url] = download
        }
        result
    }.getOrDefault(emptyMap<String, Download>())

    private fun save() {
        val array = JSONArray()
        _downloads.value.values.forEach {
            array.put(
                JSONObject()
                    .put("url", it.song.url)
                    .put("title", it.song.title)
                    .put("artist", it.song.artist)
                    .put("duration", it.song.durationSeconds)
                    .put("art", it.song.thumbnailUrl.orEmpty())
                    .put("status", it.status.name)
                    .put("error", it.error.orEmpty())
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private class ExpiredUrlException : IOException("La URL del audio venció")

    companion object {
        private const val KEY = "downloads"
        private const val PART = ".part"
        private const val NO_SPACE = "No hay espacio suficiente"
        private const val CHUNK = 1024L * 1024
        private const val FREE_MARGIN = 50L * 1024 * 1024
        private const val MAX_PARALLEL = 2

        @Volatile
        private var instance: DownloadStore? = null

        fun get(context: Context): DownloadStore = instance ?: synchronized(this) {
            instance ?: DownloadStore(context.applicationContext).also { instance = it }
        }
    }
}
