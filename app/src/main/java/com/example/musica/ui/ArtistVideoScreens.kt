package com.example.musica.ui

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.musica.data.extractor.PlayableVideo
import com.example.musica.data.extractor.Song

data class ArtistPageState(
    val artist: String = "",
    val artworkUrl: String? = null,
    val songs: List<Song> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

data class VideoPageState(
    val song: Song,
    val video: PlayableVideo? = null,
    val isLoading: Boolean = true,
    val error: String? = null
)

@Composable
internal fun ArtistPageScreen(
    state: ArtistPageState,
    onClose: () -> Unit,
    onPlaySong: (List<Song>, Int) -> Unit,
    onOpenVideo: (Song) -> Unit
) {
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize()) {
        Column {
            ScreenHeader(state.artist, Icons.Back, "Volver", onClose)
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                AsyncImage(
                    model = state.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(2.4f)
                        .clip(MaterialTheme.shapes.large)
                )
                Box(
                    Modifier.fillMaxWidth().aspectRatio(2.4f)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                            )
                        )
                )
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                    Text(
                        "PÁGINA DEL ARTISTA",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        state.artist,
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
            }
            Text(
                "Más de ${state.artist}",
                Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleLarge
            )
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.padding(24.dp))
                state.error != null -> Text(
                    state.error,
                    Modifier.padding(20.dp),
                    color = MaterialTheme.colorScheme.error
                )
                else -> LazyColumn(Modifier.weight(1f)) {
                    if (state.songs.isEmpty()) {
                        item { Text("No encontramos canciones.", Modifier.padding(20.dp)) }
                    }
                    itemsIndexed(state.songs, key = { index, song -> "$index:${song.url}" }) { index, song ->
                        ArtistTrackRow(
                            song = song,
                            onClick = { onPlaySong(state.songs, index) },
                            onOpenVideo = { onOpenVideo(song) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoPlayerScreen(
    song: Song,
    video: PlayableVideo?,
    isLoading: Boolean,
    error: String?,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var playbackError by remember(song.url) { mutableStateOf<String?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ScreenHeader("Video musical", Icons.Back, "Cerrar video", onClose)
            Text(song.title, style = MaterialTheme.typography.titleLarge)
            Text(song.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "La música sigue sonando; el video se reproduce sin audio.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            when {
                isLoading -> CircularProgressIndicator(Modifier.padding(24.dp))
                error != null -> Text(error, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error)
                video != null -> {
                    val controller = remember(context) { MediaController(context) }
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        factory = { viewContext ->
                            VideoView(viewContext).apply {
                                tag = video.url
                                videoView = this
                                setMediaController(controller)
                                controller.setAnchorView(this)
                                setOnErrorListener { _, _, _ ->
                                    playbackError = "No se pudo reproducir este video."
                                    true
                                }
                                setVideoURI(Uri.parse(video.url), mapOf("User-Agent" to video.userAgent))
                                setOnPreparedListener {
                                    it.setVolume(0f, 0f)
                                    it.start()
                                }
                            }
                        },
                        update = { view ->
                            if (view.tag != video.url) {
                                view.tag = video.url
                                view.setVideoURI(
                                    Uri.parse(video.url),
                                    mapOf("User-Agent" to video.userAgent)
                                )
                                view.setOnPreparedListener {
                                    it.setVolume(0f, 0f)
                                    it.start()
                                }
                            }
                        }
                    )
                    playbackError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    DisposableEffect(video.url) {
                        onDispose { videoView?.stopPlayback() }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistTrackRow(song: Song, onClick: () -> Unit, onOpenVideo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(song.thumbnailUrl, 52.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                song.artist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Button(onClick = onOpenVideo) { Text("Video") }
    }
}
