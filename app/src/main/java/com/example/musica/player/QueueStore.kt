package com.example.musica.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import org.json.JSONArray
import org.json.JSONObject

/** Persiste cola, índice, posición, shuffle y repeat. Se usa desde el hilo principal. */
class QueueStore(context: Context) {

    private val prefs = context.getSharedPreferences("queue", Context.MODE_PRIVATE)

    /** Carga la última sesión sin preparar ni reproducir (no usa la red). */
    fun restore(player: Player) {
        player.shuffleModeEnabled = prefs.getBoolean(KEY_SHUFFLE, false)
        player.repeatMode = prefs.getInt(KEY_REPEAT, Player.REPEAT_MODE_OFF)

        val items = runCatching {
            val array = JSONArray(prefs.getString(KEY_QUEUE, "[]"))
            List(array.length()) { toMediaItem(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        if (items.isEmpty()) return

        val index = prefs.getInt(KEY_INDEX, 0).coerceIn(items.indices)
        val duration = items[index].mediaMetadata.durationMs ?: 0
        var position = prefs.getLong(KEY_POSITION, 0)
        if (duration > 0 && position >= duration - 1_000) position = 0
        player.setMediaItems(items, index, position)
    }

    /** Listener que guarda los cambios. Agregarlo después de [restore]. */
    fun saver(player: Player): Player.Listener = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                saveQueue(player)
                savePosition(player)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) =
            savePosition(player)

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) = savePosition(player)

        override fun onIsPlayingChanged(isPlaying: Boolean) = savePosition(player)

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            prefs.edit().putBoolean(KEY_SHUFFLE, shuffleModeEnabled).apply()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            prefs.edit().putInt(KEY_REPEAT, repeatMode).apply()
        }
    }

    fun savePosition(player: Player) {
        if (player.mediaItemCount == 0) return
        prefs.edit()
            .putInt(KEY_INDEX, player.currentMediaItemIndex)
            .putLong(KEY_POSITION, player.currentPosition.takeIf { it != C.TIME_UNSET } ?: 0)
            .apply()
    }

    private fun saveQueue(player: Player) {
        val array = JSONArray()
        for (i in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            val data = item.mediaMetadata
            array.put(
                JSONObject()
                    .put("url", item.mediaId)
                    .put("title", data.title?.toString().orEmpty())
                    .put("artist", data.artist?.toString().orEmpty())
                    .put("art", data.artworkUri?.toString().orEmpty())
                    .put("durationMs", data.durationMs ?: 0)
            )
        }
        prefs.edit().putString(KEY_QUEUE, array.toString()).apply()
    }

    private fun toMediaItem(json: JSONObject): MediaItem {
        val url = json.getString("url")
        return MediaItem.Builder()
            .setMediaId(url)
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(json.optString("title"))
                    .setArtist(json.optString("artist"))
                    .setArtworkUri(json.optString("art").ifEmpty { null }?.let(Uri::parse))
                    .setDurationMs(json.optLong("durationMs"))
                    .build()
            )
            .build()
    }

    private companion object {
        const val KEY_QUEUE = "queue"
        const val KEY_INDEX = "index"
        const val KEY_POSITION = "position"
        const val KEY_SHUFFLE = "shuffle"
        const val KEY_REPEAT = "repeat"
    }
}
