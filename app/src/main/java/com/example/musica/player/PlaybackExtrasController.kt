@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.musica.player

import android.content.SharedPreferences
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.musica.data.PlaybackPrefs
import com.example.musica.data.playback.PlaybackRules
import com.example.musica.data.playback.Segment
import com.example.musica.data.playback.SponsorBlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Velocidad, volumen parejo, fundido, partes sin música y retomar audios largos. */
internal class PlaybackExtrasController(
    private val player: ExoPlayer,
    private val prefs: PlaybackPrefs,
    private val scope: CoroutineScope
) : Player.Listener {

    private val sponsorBlock = SponsorBlock()
    private var segments: List<Segment> = emptyList()
    private var segmentsJob: Job? = null
    private var leveler: DynamicsProcessing? = null

    // Hay que conservar la referencia: SharedPreferences la guarda de forma débil
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> apply() }

    fun start() {
        player.addListener(this)
        prefs.prefs.registerOnSharedPreferenceChangeListener(changes)
        apply()
        scope.launch(Dispatchers.Main) {
            var ticks = 0
            while (isActive) {
                delay(250)
                if (!player.isPlaying) continue
                val sleepAt = prefs.prefs.getLong("sleepAt", 0)
                if (sleepAt > 0 && System.currentTimeMillis() >= sleepAt) {
                    // Un temporizador viejo (ya estaba en pausa) no debe frenar la música
                    if (System.currentTimeMillis() - sleepAt < 5_000) player.pause()
                    prefs.prefs.edit().putLong("sleepAt", 0).apply()
                }
                val position = player.currentPosition
                player.volume =
                    if (prefs.fade && player.duration != C.TIME_UNSET) {
                        PlaybackRules.fade(position, player.duration)
                    } else 1f
                segments.firstOrNull { position >= it.startMs && position < it.endMs - 500 }
                    ?.let { player.seekTo(it.endMs) }
                if (++ticks % 20 == 0) remember()
            }
        }
    }

    fun release() {
        remember()
        prefs.prefs.unregisterOnSharedPreferenceChangeListener(changes)
        leveler?.release()
        leveler = null
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val item = mediaItem ?: return
        val duration = item.mediaMetadata.durationMs ?: 0
        val saved = prefs.resumePoint(item.mediaId)
        // Al restaurar la sesión ya viene con posición: no se pisa
        if (PlaybackRules.isLong(duration) && saved > 0 && player.currentPosition < 1_000) {
            player.seekTo(saved)
        }
        loadSegments(item.mediaId)
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        if (oldPosition.mediaItemIndex == newPosition.mediaItemIndex) return
        val item = oldPosition.mediaItem ?: return
        val duration = item.mediaMetadata.durationMs ?: 0
        if (PlaybackRules.isLong(duration)) {
            prefs.setResumePoint(item.mediaId, PlaybackRules.resumePoint(oldPosition.positionMs, duration))
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!isPlaying) remember()
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) = level()

    private fun remember() {
        val item = player.currentMediaItem ?: return
        val duration = item.mediaMetadata.durationMs ?: 0
        if (PlaybackRules.isLong(duration)) {
            prefs.setResumePoint(item.mediaId, PlaybackRules.resumePoint(player.currentPosition, duration))
        }
    }

    private fun apply() {
        player.setPlaybackSpeed(prefs.speed)
        if (!prefs.fade) player.volume = 1f
        level()
        loadSegments(player.currentMediaItem?.mediaId)
    }

    private fun loadSegments(url: String?) {
        segmentsJob?.cancel()
        segments = emptyList()
        if (url == null || !prefs.skipNonMusic) return
        segmentsJob = scope.launch(Dispatchers.Main) {
            segments = withContext(Dispatchers.IO) { sponsorBlock.nonMusic(url) }
        }
    }

    /** Comprime el rango dinámico para que no haya saltos de volumen. Android 9 o superior. */
    private fun level() {
        leveler?.release()
        leveler = null
        if (Build.VERSION.SDK_INT < 28 || !prefs.leveling) return
        if (player.audioSessionId == C.AUDIO_SESSION_ID_UNSET) return
        leveler = runCatching {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2, false, 0, true, 1, false, 0, true
            ).build()
            DynamicsProcessing(0, player.audioSessionId, config).apply {
                setMbcBandAllChannelsTo(
                    0,
                    DynamicsProcessing.MbcBand(
                        true, 20_000f, 10f, 200f, 3f, -24f, 6f, -90f, 1f, 0f, 6f
                    )
                )
                enabled = true
            }
        }.getOrNull()
    }
}
