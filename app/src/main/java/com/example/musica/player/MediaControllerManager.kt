package com.example.musica.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.example.musica.data.extractor.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerState(
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    /** Índices de [queue] en el orden en que se reproducen (cambia con aleatorio). */
    val playOrder: List<Int> = emptyList(),
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val error: String? = null
)

/** Debe crearse y usarse siempre en el hilo principal. */
class MediaControllerManager(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val executor = ContextCompat.getMainExecutor(context)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** Va aparte de [state]: cambia dos veces por segundo y solo la miran las barras y la letra. */
    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val future = MediaController.Builder(
        context.applicationContext,
        SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
    ).buildAsync()

    private var controller: MediaController? = null
    private var queue: List<Song> = emptyList()
    private var playOrder: List<Int> = emptyList()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED
                )
            ) readQueue(player)
            publish()
        }
    }

    init {
        withController {
            controller = it
            it.addListener(listener)
            readQueue(it) // recupera lo que ya esté sonando
            publish()
        }
        scope.launch {
            while (isActive) {
                val player = controller
                if (player?.isPlaying == true && _position.subscriptionCount.value > 0) {
                    _position.value = player.currentPosition.coerceAtLeast(0)
                }
                delay(500)
            }
        }
    }

    fun playQueue(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        withController {
            it.setMediaItems(
                songs.map { song -> song.toMediaItem() },
                startIndex.coerceIn(songs.indices),
                0L
            )
            it.prepare()
            it.play()
        }
    }

    /** Agrega a continuación de la actual o al final. Sin cola, la reproduce. */
    fun enqueue(song: Song, next: Boolean) = withController {
        val index = if (next) it.currentMediaItemIndex + 1 else it.mediaItemCount
        if (it.mediaItemCount == 0) {
            it.setMediaItem(song.toMediaItem())
            it.prepare()
            it.play()
        } else it.addMediaItem(index.coerceIn(0, it.mediaItemCount), song.toMediaItem())
    }

    fun togglePlayPause() = withController {
        when {
            it.playerError != null || it.playbackState == Player.STATE_IDLE -> {
                it.prepare()
                it.play()
            }
            it.playbackState == Player.STATE_ENDED -> {
                it.seekToDefaultPosition()
                it.play()
            }
            it.playWhenReady -> it.pause()
            else -> it.play()
        }
    }

    fun next() = withController { it.seekToNextMediaItem() }

    /** Reinicia la canción si ya avanzó unos segundos; si no, va a la anterior. */
    fun previous() = withController { it.seekToPrevious() }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs.coerceAtLeast(0)) }

    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    fun cycleRepeatMode() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Salta a un elemento de la cola. Si ya es el actual, no lo reinicia. */
    fun skipTo(index: Int, url: String) = withController {
        if (!it.hasItemAt(index, url)) return@withController
        if (index != it.currentMediaItemIndex) it.seekToDefaultPosition(index)
        else if (it.playbackState == Player.STATE_ENDED) it.seekToDefaultPosition()
        if (it.playbackState == Player.STATE_IDLE) it.prepare()
        it.play()
    }

    fun removeFromQueue(index: Int, url: String) = withController {
        if (it.hasItemAt(index, url)) it.removeMediaItem(index)
    }

    /** La caché pertenece al servicio. [onResult] recibe los bytes liberados, o null si falló. */
    fun clearCache(onResult: (Long?) -> Unit) = withController {
        val future = it.sendCustomCommand(
            SessionCommand(COMMAND_CLEAR_CACHE, Bundle.EMPTY),
            Bundle.EMPTY
        )
        future.addListener({
            val result = runCatching { future.get() }.getOrNull()
            onResult(
                result?.takeIf { r -> r.resultCode == SessionResult.RESULT_SUCCESS }
                    ?.extras?.getLong(EXTRA_FREED_BYTES)
            )
        }, executor)
    }

    /** Evita actuar sobre otro elemento si la cola cambió desde que se dibujó la lista. */
    private fun MediaController.hasItemAt(index: Int, url: String) =
        index in 0 until mediaItemCount && getMediaItemAt(index).mediaId == url

    /** Solo desconecta la UI: el servicio sigue reproduciendo. */
    fun release() {
        scope.cancel()
        controller?.removeListener(listener)
        controller = null
        MediaController.releaseFuture(future)
    }

    /** La conexión es asíncrona: las órdenes tempranas se ejecutan al conectar. */
    private fun withController(block: (MediaController) -> Unit) {
        future.addListener({
            if (future.isCancelled) return@addListener
            try {
                block(future.get())
            } catch (e: java.util.concurrent.ExecutionException) {
                _state.value = _state.value.copy(error = "No se pudo conectar con el reproductor")
            }
        }, executor)
    }

    private fun readQueue(player: Player) {
        queue = List(player.mediaItemCount) { player.getMediaItemAt(it).toSong() }

        val timeline = player.currentTimeline
        val shuffle = player.shuffleModeEnabled
        playOrder = buildList {
            var i = timeline.getFirstWindowIndex(shuffle)
            while (i != C.INDEX_UNSET && size < timeline.windowCount) {
                add(i)
                i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, shuffle)
            }
        }
    }

    private fun publish() {
        val player = controller ?: return
        val index = if (player.mediaItemCount == 0) -1 else player.currentMediaItemIndex
        _position.value = player.currentPosition.coerceAtLeast(0)
        _state.value = PlayerState(
            queue = queue,
            currentIndex = index,
            playOrder = playOrder,
            isPlaying = player.isPlaying,
            playWhenReady = player.playWhenReady &&
                player.playbackState != Player.STATE_ENDED &&
                player.playbackState != Player.STATE_IDLE,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
                ?: queue.getOrNull(index)?.let { it.durationSeconds * 1000 } ?: 0,
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            error = player.playerError?.let { "Error de reproducción: ${it.errorCodeName}" }
        )
    }
}

private fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(url)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(thumbnailUrl?.let(Uri::parse))
            .setDurationMs(durationSeconds.coerceAtLeast(0) * 1000)
            .build()
    )
    .build()

private fun MediaItem.toSong() = Song(
    url = mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    durationSeconds = (mediaMetadata.durationMs ?: 0) / 1000,
    thumbnailUrl = mediaMetadata.artworkUri?.toString()
)
