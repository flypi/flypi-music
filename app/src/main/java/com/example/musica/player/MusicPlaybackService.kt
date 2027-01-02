@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.musica.player

import android.app.PendingIntent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.example.musica.data.DownloadStore
import com.example.musica.data.LibraryStore
import com.example.musica.data.PlaybackPrefs
import com.example.musica.data.equalizer.EqualizerStore
import com.example.musica.data.extractor.MusicExtractor
import com.example.musica.data.extractor.NewPipeMusicExtractor
import com.example.musica.data.extractor.PlayableAudio
import com.example.musica.data.extractor.Song
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val COMMAND_CLEAR_CACHE = "com.flypimusic.music.CLEAR_CACHE"
internal const val EXTRA_FREED_BYTES = "freed_bytes"

class MusicPlaybackService : MediaSessionService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var session: MediaSession? = null
    private lateinit var resolver: StreamResolver
    private lateinit var downloads: DownloadStore
    private var effects: AudioEffectsController? = null
    private var extras: PlaybackExtrasController? = null
    private lateinit var store: QueueStore
    private lateinit var databaseProvider: StandaloneDatabaseProvider
    private lateinit var cache: SimpleCache

    override fun onCreate() {
        super.onCreate()
        resolver = StreamResolver(NewPipeMusicExtractor())

        downloads = DownloadStore.get(this)
        databaseProvider = StandaloneDatabaseProvider(this)
        cache = SimpleCache(
            File(cacheDir, "audio"),
            LeastRecentlyUsedCacheEvictor(CACHE_MAX_BYTES),
            databaseProvider
        )
        // La caché va por fuera: si la canción está completa en disco no se usa la red.
        // La clave es la URL de la canción (mediaId), nunca la URL firmada del audio.
        val dataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setCacheKeyFactory { it.key ?: it.uri.toString() }
            .setUpstreamDataSourceFactory(
                DataSource.Factory { ResolvingAudioDataSource(resolver, cache) }
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        // Una canción descargada se lee del archivo, sin pasar por la caché ni la red
        val localFirstFactory = DataSource.Factory {
            LocalFirstDataSource(downloads::fileFor, dataSourceFactory.createDataSource())
        }

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(ProgressiveMediaSource.Factory(localFirstFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        // Restaurar antes de escuchar cambios, para no pisar lo guardado
        store = QueueStore(this)
        store.restore(player)
        player.addListener(RecoveryListener(player))
        player.addListener(store.saver(player))
        player.addListener(radio(player))
        val library = LibraryStore.get(this)
        val historyRecorder = HistoryRecorder(player, library)
        player.addListener(historyRecorder)
        // Al pausar se guarda el tiempo acumulado
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) library.flushListeningTime()
            }
        })
        attachEffects(player)
        extras = PlaybackExtrasController(player, PlaybackPrefs(this), scope).also { it.start() }
        scope.launch(Dispatchers.Main) {
            while (isActive) {
                delay(5_000)
                val now = SystemClock.elapsedRealtime()
                val elapsed = (now - previousStatsTick).coerceIn(0, 10_000)
                previousStatsTick = now
                if (player.isPlaying) {
                    store.savePosition(player)
                    player.currentMediaItem?.let { historyRecorder.recordListeningTime(it, elapsed) }
                }
            }
        }

        val builder = MediaSession.Builder(this, player).setCallback(SessionCallback())
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            builder.setSessionActivity(
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
            )
        }
        session = builder.build()
    }

    /** Al llegar a la última canción, suma parecidas a la cola. */
    private fun radio(player: ExoPlayer) = object : Player.Listener {
        private var loading = false
        private var tried: String? = null
        private val prefs = PlaybackPrefs(this@MusicPlaybackService).prefs
        private val extractor = NewPipeMusicExtractor()

        override fun onEvents(p: Player, events: Player.Events) {
            if (loading || !player.playWhenReady || player.repeatMode != Player.REPEAT_MODE_OFF ||
                player.hasNextMediaItem() || !prefs.getBoolean("radio", true)
            ) return
            val data = player.currentMediaItem?.mediaMetadata ?: return
            val artist = data.artist?.toString().orEmpty()
            // Los audios largos suelen ser podcasts
            if (artist.isBlank() || (data.durationMs ?: 0) > 15 * 60_000) return
            // Un intento por canción: sin red no repite la búsqueda en cada evento
            val id = player.currentMediaItem?.mediaId
            if (id == tried) return
            tried = id
            loading = true
            scope.launch(Dispatchers.Main) {
                try {
                    val found = extractor.search("$artist mix")
                    // La cola pudo cambiar mientras se buscaba
                    if (player.currentMediaItem?.mediaId != id || player.hasNextMediaItem()) {
                        tried = null
                        loading = false
                        return@launch
                    }
                    val queued = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }.toSet()
                    val blocked = com.example.musica.data.Blocked.all(this@MusicPlaybackService)
                    val more = found.filter { it.url !in queued && it.artist.trim().lowercase() !in blocked }.distinctBy { it.url }.take(10).map {
                        MediaItem.Builder().setMediaId(it.url).setUri(it.url).setMediaMetadata(
                            MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist)
                                .setArtworkUri(it.thumbnailUrl?.let(Uri::parse))
                                .setDurationMs(it.durationSeconds.coerceAtLeast(0) * 1000).build()
                        ).build()
                    }
                    val ended = player.playbackState == Player.STATE_ENDED
                    val first = player.mediaItemCount
                    player.addMediaItems(more)
                    if (ended && more.isNotEmpty()) player.seekToDefaultPosition(first)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
                loading = false
            }
        }
    }

    /** Los efectos siguen a la sesión de audio y a los ajustes, sin tocar la reproducción. */
    private fun attachEffects(player: ExoPlayer) {
        val equalizerStore = EqualizerStore.get(this)
        val controller = AudioEffectsController(equalizerStore)
        effects = controller
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                controller.attach(audioSessionId)
            }
        })
        controller.attach(player.audioSessionId)
        scope.launch(Dispatchers.Main) {
            equalizerStore.settings.collect { controller.apply(it) }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        scope.cancel()
        LibraryStore.get(this).flushListeningTime()
        effects?.release()
        effects = null
        extras?.release()
        extras = null
        session?.run {
            store.savePosition(player)
            player.release()
            release()
        }
        session = null
        // Después de liberar el reproductor, que es quien usa la caché
        cache.release()
        databaseProvider.close()
        super.onDestroy()
    }

    /** El controller no envía la URI: se reconstruye desde el mediaId (URL de la canción). */
    private inner class SessionCallback : MediaSession.Callback {
        /** El comando para vaciar la caché solo se habilita para la propia app. */
        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.ConnectionResult> {
            val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
            if (controller.packageName == packageName) {
                result.setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(SessionCommand(COMMAND_CLEAR_CACHE, Bundle.EMPTY))
                        .build()
                )
            }
            return Futures.immediateFuture(result.build())
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> =
            if (customCommand.customAction == COMMAND_CLEAR_CACHE) clearCache(session.player)
            else Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { it.buildUpon().setUri(it.mediaId).build() })
    }

    /**
     * Borra el audio guardado, salvo la canción que está cargada en el reproductor.
     * Se llama en el hilo principal; el borrado corre en segundo plano.
     */
    private fun clearCache(player: Player): ListenableFuture<SessionResult> {
        val inUse = player.currentMediaItem?.mediaId
            .takeIf { player.playbackState != Player.STATE_IDLE }
        val result = SettableFuture.create<SessionResult>()
        scope.launch {
            try {
                val before = cache.cacheSpace
                cache.keys.toList().filter { it != inUse }.forEach(cache::removeResource)
                val extras = Bundle().apply {
                    putLong(EXTRA_FREED_BYTES, (before - cache.cacheSpace).coerceAtLeast(0))
                }
                result.set(SessionResult(SessionResult.RESULT_SUCCESS, extras))
            } catch (e: Exception) {
                result.set(SessionResult(SessionError.ERROR_UNKNOWN))
            }
        }
        return result
    }

    /** Anota en el historial lo que realmente suena, aun con la app cerrada. */
    private class HistoryRecorder(
        private val player: Player,
        private val library: LibraryStore
    ) : Player.Listener {
        private var pendingPlay = false

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem == null) return
            pendingPlay = true
            recordPendingPlay()
        }

        override fun onEvents(p: Player, events: Player.Events) {
            if (!events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_IS_PLAYING_CHANGED
                ) || !player.isPlaying
            ) return
            val item = player.currentMediaItem ?: return
            val data = item.mediaMetadata
            library.addToHistory(
                Song(
                    url = item.mediaId,
                    title = data.title?.toString().orEmpty(),
                    artist = data.artist?.toString().orEmpty(),
                    durationSeconds = (data.durationMs ?: 0) / 1000,
                    thumbnailUrl = data.artworkUri?.toString()
                )
            )
            recordPendingPlay()
        }

        fun recordListeningTime(mediaItem: MediaItem, elapsedMs: Long) {
            val data = mediaItem.mediaMetadata
            library.recordListeningTime(
                Song(
                    url = mediaItem.mediaId,
                    title = data.title?.toString().orEmpty(),
                    artist = data.artist?.toString().orEmpty(),
                    durationSeconds = (data.durationMs ?: 0) / 1000,
                    thumbnailUrl = data.artworkUri?.toString()
                ),
                elapsedMs
            )
        }

        private fun recordPendingPlay() {
            if (!pendingPlay || !player.isPlaying) return
            val item = player.currentMediaItem ?: return
            val data = item.mediaMetadata
            library.recordPlay(
                Song(
                    url = item.mediaId,
                    title = data.title?.toString().orEmpty(),
                    artist = data.artist?.toString().orEmpty(),
                    durationSeconds = (data.durationMs ?: 0) / 1000,
                    thumbnailUrl = data.artworkUri?.toString()
                )
            )
            pendingPlay = false
        }
    }

    private inner class RecoveryListener(private val player: ExoPlayer) : Player.Listener {
        private var retries = 0
        private var skips = 0

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            retries = 0
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                retries = 0
                skips = 0
            }
        }

        override fun onEvents(p: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED
                )
            ) prefetchNext()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode !in 2000..2999) return // solo errores de E/S
            player.currentMediaItem?.let { resolver.invalidate(it.mediaId) }
            if (retries < MAX_RETRIES) {
                retries++
                player.prepare() // conserva la posición y vuelve a resolver
            } else if (player.hasNextMediaItem() && skips < MAX_SKIPS) {
                skips++
                player.seekToNextMediaItem()
                player.prepare()
            }
        }

        private fun prefetchNext() {
            val next = player.nextMediaItemIndex
            if (next == C.INDEX_UNSET) return
            val id = player.getMediaItemAt(next).mediaId
            if (downloads.fileFor(id) != null) return
            scope.launch {
                try {
                    resolver.get(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Se reintentará cuando el reproductor llegue a esta canción
                }
            }
        }
    }

    private companion object {
        const val CACHE_MAX_BYTES = 512L * 1024 * 1024
        const val MAX_RETRIES = 2
        const val MAX_SKIPS = 3
    }

    private var previousStatsTick = SystemClock.elapsedRealtime()
}

/** Cache en memoria de URLs resueltas, con vencimiento. */
private class StreamResolver(private val extractor: MusicExtractor) {

    private class Entry(val audio: PlayableAudio, val expiresAtMs: Long)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun get(songUrl: String): PlayableAudio =
        locks.getOrPut(songUrl) { Mutex() }.withLock {
            cache[songUrl]?.takeIf { System.currentTimeMillis() < it.expiresAtMs }?.audio
                ?: extractor.resolveAudio(Song(songUrl, "", "", 0, null)).also {
                    cache[songUrl] = Entry(it, expiryOf(it.url))
                }
        }

    fun invalidate(songUrl: String) {
        cache.remove(songUrl)
    }

    private fun expiryOf(streamUrl: String): Long {
        val expire = Uri.parse(streamUrl).getQueryParameter("expire")?.toLongOrNull()
        return if (expire != null) expire * 1000 - 10 * 60_000
        else System.currentTimeMillis() + 60 * 60_000
    }
}

/**
 * Traduce la URL de la canción a la URL de audio justo al abrirla (hilo de carga)
 * y crea el DataSource HTTP con el User-Agent propio de esa canción.
 */
private class ResolvingAudioDataSource(
    private val resolver: StreamResolver,
    private val cache: Cache
) : DataSource {

    private val listeners = mutableListOf<TransferListener>()
    private var upstream: DataSource? = null
    private var songUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        val songUrl = dataSpec.uri.toString()
        songUri = dataSpec.uri
        return try {
            openResolved(songUrl, dataSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode != 403 && e.responseCode != 410) throw e
            // URL vencida: se extrae otra y se reintenta una vez
            close()
            resolver.invalidate(songUrl)
            openResolved(songUrl, dataSpec)
        }
    }

    private fun openResolved(songUrl: String, dataSpec: DataSpec): Long {
        val audio = try {
            runBlocking { resolver.get(songUrl) }
        } catch (e: InterruptedException) {
            throw InterruptedIOException()
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("No se pudo extraer el audio", e)
        }
        checkSameFormat(dataSpec.key ?: songUrl, audio)
        val source = DefaultHttpDataSource.Factory()
            .setUserAgent(audio.userAgent)
            .setAllowCrossProtocolRedirects(true)
            .createDataSource()
        listeners.forEach(source::addTransferListener)
        upstream = source
        return source.open(dataSpec.withUri(Uri.parse(audio.url)))
    }

    /**
     * Una URL nueva puede traer otro formato. Sus bytes no se pueden mezclar con los
     * ya guardados: se borra la canción de la caché y el reproductor vuelve a abrirla.
     */
    private fun checkSameFormat(key: String, audio: PlayableAudio) {
        val url = Uri.parse(audio.url)
        val format = listOf("itag", "clen", "lmt")
            .joinToString("-") { url.getQueryParameter(it).orEmpty() } + "-" + audio.mimeType
        val saved = cache.getContentMetadata(key).get(KEY_FORMAT, null as String?)
        if (saved == format) return

        val stale = cache.getCachedSpans(key).isNotEmpty()
        val mutations = ContentMetadataMutations()
        if (stale) {
            cache.removeResource(key)
            mutations.remove(ContentMetadata.KEY_CONTENT_LENGTH)
        }
        cache.applyContentMetadataMutations(key, mutations.set(KEY_FORMAT, format))
        // FileNotFoundException: Media3 no reintenta solo; lo hace RecoveryListener desde cero
        if (stale) throw FileNotFoundException("Cambió el formato de la canción en caché")
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        checkNotNull(upstream).read(buffer, offset, length)

    // Se informa la URL estable para que la caché no guarde la URL firmada
    override fun getUri(): Uri? = if (upstream != null) songUri else null

    override fun getResponseHeaders(): Map<String, List<String>> =
        upstream?.responseHeaders.orEmpty()

    override fun close() {
        try {
            upstream?.close()
        } finally {
            upstream = null
        }
    }

    private companion object {
        const val KEY_FORMAT = "custom_format"
    }
}
