package com.example.musica.ui

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.key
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
    val related: List<Song> = emptyList(),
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
    favorites: List<Song>,
    onOpenArtist: (Song) -> Unit,
    onClose: () -> Unit,
    onPlaySong: (List<Song>, Int) -> Unit,
    onOpenVideo: (Song) -> Unit
) {
    BackHandler(onBack = onClose)
    var expanded by remember(state.artist) { mutableStateOf(false) }
    val saved = favorites.filter { it.artist.equals(state.artist, ignoreCase = true) }
    val background = MaterialTheme.colorScheme.surface
    Surface(Modifier.fillMaxSize()) {
        key(state.artist) {
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
                item {
                    Box(Modifier.fillMaxWidth().height(320.dp)) {
                        AsyncImage(
                            model = state.artworkUrl?.replace(Regex("=w\\d+-h\\d+"), "=w720-h720"),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent, background)
                                )
                            )
                        )
                        IconButton(onClick = onClose, Modifier.statusBarsPadding().padding(8.dp)) {
                            Icon(Icons.Back, "Volver", tint = Color.White)
                        }
                        Text(
                            state.artist,
                            Modifier.align(Alignment.BottomStart).padding(16.dp),
                            style = MaterialTheme.typography.displaySmall
                        )
                    }
                }
                if (state.isLoading) item { CircularProgressIndicator(Modifier.padding(24.dp)) }
                state.error?.let {
                    item { Text(it, Modifier.padding(20.dp), color = MaterialTheme.colorScheme.error) }
                }
                if (state.songs.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(onClick = { onPlaySong(state.songs, 0) }) { Text("Reproducir") }
                            OutlinedButton(onClick = { onPlaySong(state.songs.shuffled(), 0) }) {
                                Text("Aleatorio")
                            }
                        }
                    }
                    item { ArtistTitle("Populares") }
                    val shown = if (expanded) state.songs else state.songs.take(5)
                    itemsIndexed(shown, key = { i, song -> "top$i:${song.url}" }) { i, song ->
                        ArtistTrackRow(i + 1, song, { onPlaySong(state.songs, i) }, { onOpenVideo(song) })
                    }
                    if (state.songs.size > 5) item {
                        TextButton(onClick = { expanded = !expanded }, Modifier.padding(horizontal = 8.dp)) {
                            Text(if (expanded) "Ver menos" else "Ver más")
                        }
                    }
                }
                if (saved.isNotEmpty()) {
                    item { ArtistTitle("Tus favoritas") }
                    itemsIndexed(saved, key = { i, song -> "fav$i:${song.url}" }) { i, song ->
                        ArtistTrackRow(i + 1, song, { onPlaySong(saved, i) }, { onOpenVideo(song) })
                    }
                }
                if (state.related.isNotEmpty()) {
                    item { ArtistTitle("También te puede gustar") }
                    item {
                        LazyRow {
                            items(state.related, key = { it.artist }) { ArtistCircle(it) { onOpenArtist(it) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistTitle(text: String) {
    Text(text, Modifier.padding(16.dp, 20.dp, 16.dp, 8.dp), style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun ArtistCircle(song: Song, onClick: () -> Unit) {
    Column(
        Modifier.width(112.dp).clickable(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(96.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Text(
            song.artist,
            Modifier.padding(top = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall
        )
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
private fun ArtistTrackRow(number: Int, song: Song, onClick: () -> Unit, onOpenVideo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$number", Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Cover(song.thumbnailUrl, 48.dp)
        Text(
            song.title,
            Modifier.weight(1f).padding(horizontal = 12.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        TextButton(onClick = onOpenVideo) { Text("Video") }
    }
}
