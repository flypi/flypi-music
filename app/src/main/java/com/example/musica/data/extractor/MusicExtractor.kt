package com.example.musica.data.extractor

import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream

data class Song(
    val url: String,
    val title: String,
    val artist: String,
    val durationSeconds: Long,
    val thumbnailUrl: String?
)

data class PlayableAudio(
    val url: String,
    val mimeType: String?,
    val bitrateKbps: Int,
    val userAgent: String
)

data class PlayableVideo(
    val url: String,
    val mimeType: String?,
    val resolution: String,
    val userAgent: String
)

/** Contrato del motor de extracción: la UI y el player no conocen NewPipe. */
interface MusicExtractor {
    suspend fun search(query: String): List<Song>
    /** Nombre y canciones de una playlist (hasta 500). */
    suspend fun playlist(url: String): Pair<String, List<Song>>
    suspend fun resolveAudio(song: Song): PlayableAudio
    suspend fun resolveVideo(song: Song): PlayableVideo
}

class NewPipeMusicExtractor(
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : MusicExtractor {

    private val youtube = ServiceList.YouTube

    init {
        initNewPipe()
    }

    override suspend fun search(query: String): List<Song> = withContext(dispatcher) {
        val handler = youtube.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            ""
        )
        SearchInfo.getInfo(youtube, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { item ->
                Song(
                    url = item.url,
                    title = item.name,
                    artist = item.uploaderName.orEmpty(),
                    durationSeconds = item.duration,
                    thumbnailUrl = item.thumbnails.maxByOrNull { it.width }?.url
                )
            }
    }

    override suspend fun playlist(url: String): Pair<String, List<Song>> = withContext(dispatcher) {
        val info = PlaylistInfo.getInfo(youtube, url)
        val items = info.relatedItems.toMutableList()
        var page = info.nextPage
        while (Page.isValid(page) && items.size < 500) {
            val more = PlaylistInfo.getMoreItems(youtube, url, page)
            items += more.items
            page = more.nextPage
        }
        info.name to items.map { item ->
            Song(item.url, item.name, item.uploaderName.orEmpty(), item.duration,
                item.thumbnails.maxByOrNull { it.width }?.url)
        }
    }

    override suspend fun resolveAudio(song: Song): PlayableAudio = withContext(dispatcher) {
        // audioStreams contiene solo pistas sin video
        val info = StreamInfo.getInfo(youtube, song.url)
        val best = pickBest(info.audioStreams)
            ?: throw IOException("No hay un stream de solo audio para esta canción")

        PlayableAudio(
            url = best.content,
            mimeType = best.format?.mimeType,
            bitrateKbps = best.averageBitrate,
            userAgent = userAgentFor(best.content)
        )
    }

    override suspend fun resolveVideo(song: Song): PlayableVideo = withContext(dispatcher) {
        val info = StreamInfo.getInfo(youtube, song.url)
        val best = pickVideo(info.videoStreams)
            ?: throw IOException("No hay un video compatible para esta canción")
        PlayableVideo(
            url = best.content,
            mimeType = best.format?.mimeType,
            resolution = best.resolution,
            userAgent = userAgentFor(best.content)
        )
    }

    private fun pickBest(streams: List<AudioStream>): AudioStream? {
        val direct = streams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }
        // Evita pistas dobladas automáticamente
        val original = direct.filter {
            it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL
        }
        return original.ifEmpty { direct }.maxWithOrNull(
            compareBy<AudioStream> { it.averageBitrate }
                .thenBy { it.format == MediaFormat.WEBMA_OPUS }
        )
    }

    private fun pickVideo(streams: List<VideoStream>): VideoStream? = streams
        .filter {
            it.isUrl &&
                !it.isVideoOnly &&
                it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                it.format?.mimeType == "video/mp4"
        }
        .maxByOrNull { it.resolution.filter(Char::isDigit).toIntOrNull() ?: 0 }

    /** La descarga del audio debe identificarse igual que el cliente que generó la URL. */
    private fun userAgentFor(url: String): String =
        if (YoutubeParsingHelper.isVisionOsStreamingUrl(url)) {
            YoutubeParsingHelper.getVisionOsUserAgent(NewPipe.getPreferredLocalization())
        } else {
            OkHttpDownloader.DEFAULT_USER_AGENT
        }

    private companion object {
        private var initialized = false

        @Synchronized
        fun initNewPipe() {
            if (initialized) return
            val locale = Locale.getDefault()
            val country = locale.country.ifEmpty { "US" }
            NewPipe.init(
                OkHttpDownloader(),
                Localization(locale.language, country),
                ContentCountry(country)
            )
            initialized = true
        }
    }
}

/** NewPipeExtractor no trae cliente HTTP propio: hay que proveerlo. */
private class OkHttpDownloader : Downloader() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val data = request.dataToSend()
        val body = data?.toRequestBody()
            ?: if (method == "POST") ByteArray(0).toRequestBody() else null

        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(method, body)
            .header("User-Agent", DEFAULT_USER_AGENT)

        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }

        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("YouTube pide verificación (429)", request.url())
            }
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body?.string(),
                response.request.url.toString()
            )
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}
