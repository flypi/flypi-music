package com.example.musica.ui

import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.rememberUpdatedState
import coil.request.ImageRequest
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil.compose.AsyncImage
import com.example.musica.data.Download
import com.example.musica.data.DownloadStatus
import com.example.musica.data.extractor.Song
import com.example.musica.player.PlayerState

/** Reproductor a pantalla completa. */
@Composable
internal fun NowPlayingScreen(
    song: Song,
    player: PlayerState,
    favorite: Boolean,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenArtist: (Song) -> Unit,
    onOpenVideo: (Song) -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    download: Download?,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    lyrics: LyricsState,
    positionMs: () -> Long,
    onLoadLyrics: (Song) -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    var carMode by rememberSaveable { mutableStateOf(false) }
    if (carMode) CarMode(song, player.isPlaying, onPrevious, onPlayPause, onNext) { carMode = false }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var artworkColor by remember(song.thumbnailUrl) { mutableStateOf<Color?>(null) }
    // Vuelve a buscar si cambia la canción con la letra abierta
    LaunchedEffect(showLyrics, song.url) {
        if (showLyrics) onLoadLyrics(song)
    }
    Surface(Modifier.fillMaxSize()) {
        val colors = MaterialTheme.colorScheme
        val accent = artworkColor ?: colors.primaryContainer
        val tintAlpha = if (colors.surface.luminance() < 0.5f) 0.72f else 0.36f
        val playerColors = colors.copy(
            primary = accent,
            onPrimary = if (accent.luminance() > 0.5f) Color.Black else Color.White,
            primaryContainer = accent.copy(alpha = 0.28f),
            onPrimaryContainer = colors.onSurface,
            secondary = accent
        )
        MaterialTheme(colorScheme = playerColors) {
            BoxWithConstraints(
            Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = tintAlpha),
                            accent.copy(alpha = tintAlpha * 0.48f),
                            colors.surface
                        )
                    )
                )
                .systemBarsPadding()
            ) {
            // Acotada también por el alto para que entre en horizontal
            val coverSize = min(maxWidth - 48.dp, maxHeight * 0.45f)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ScreenHeader("Reproduciendo", Icons.Collapse, "Cerrar reproductor", onClose)
                Surface(
                    Modifier.padding(bottom = 20.dp),
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh
                ) {
                    Row(Modifier.padding(4.dp)) {
                        listOf(false to "Portada", true to "Letra").forEach { (lyricsTab, label) ->
                            val selected = showLyrics == lyricsTab
                            Text(
                                label,
                                Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                    )
                                    .selectable(selected = selected, role = Role.Tab) {
                                        showLyrics = lyricsTab
                                    }
                                    .padding(horizontal = 28.dp, vertical = 10.dp),
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                if (showLyrics) {
                    LyricsPanel(
                        state = lyrics,
                        songUrl = song.url,
                        positionMs = positionMs,
                        onRetry = { onLoadLyrics(song) },
                        onSeek = onSeek,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 16.dp)
                            // La letra usa más alto que la portada
                            .height(this@BoxWithConstraints.maxHeight * 0.58f)
                    )
                } else {
                    AsyncImage(
                        // Sin bitmap de hardware: sus píxeles se leen para sacar el color
                        model = remember(song.thumbnailUrl) {
                            ImageRequest.Builder(context)
                                .data(largeCoverUrl(song.thumbnailUrl))
                                .allowHardware(false)
                                .build()
                        },
                        contentDescription = "Portada",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(bottom = 16.dp)
                            .size(coverSize)
                            // Deslizar la portada cambia de canción
                            .pointerInput(Unit) {
                                var total = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { total = 0f },
                                    onDragEnd = {
                                        if (total < -80.dp.toPx()) next()
                                        else if (total > 80.dp.toPx()) previous()
                                    }
                                ) { _, amount -> total += amount }
                            }
                            .shadow(24.dp, RoundedCornerShape(28.dp))
                            .clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        onSuccess = { state ->
                            // El color es un adorno: si falla, no debe cerrar la app
                            artworkColor = runCatching {
                                sampleArtworkColor(state.result.drawable)
                            }.getOrNull()
                        }
                    )
                }
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                song.title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                song.artist,
                                modifier = Modifier.clickable { onOpenArtist(song) },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FavoriteButton(favorite, onToggleFavorite)
                    }
                    when (download?.status) {
                        DownloadStatus.DONE -> "Descargada: disponible sin conexión"
                        DownloadStatus.DOWNLOADING -> "Descargando…" +
                            download?.progress?.let { " ${(it * 100).toInt()} %" }.orEmpty()
                        DownloadStatus.ERROR -> download?.error ?: "Falló la descarga"
                        null -> null
                    }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                    player.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    SeekBar(song.url, player, positionMs, onSeek)
                    PlaybackControls(player, onShuffle, onPrevious, onPlayPause, onNext, onRepeat)
                    TextButton(onClick = { carMode = true }, modifier = Modifier.align(Alignment.End)) {
                        Text("Modo auto")
                    }
                    if (player.queue.isNotEmpty()) TextButton(
                        onClick = {
                            val library = com.example.musica.data.LibraryStore.get(context)
                            val name = "Cola " + java.text.SimpleDateFormat("d/M HH:mm", java.util.Locale.getDefault())
                                .format(java.util.Date())
                            library.createPlaylist(name)?.let { library.addToPlaylist(it, player.queue) }
                            android.widget.Toast.makeText(context, "Guardada como $name", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text("Guardar la cola") }
                    TextButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "${song.title} - ${song.artist}\n${song.url}")
                            context.startActivity(Intent.createChooser(send, "Compartir canción"))
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text("Compartir") }
                    Surface(
                        Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surfaceContainer.copy(alpha = 0.82f)
                    ) {
                        Row(
                            Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DownloadButton(download, onDownload, onRemoveDownload)
                            IconButton(onClick = onAddToPlaylist) {
                                Icon(Icons.PlaylistAdd, "Agregar a playlist")
                            }
                            IconButton(onClick = onOpenEqualizer) {
                                Icon(Icons.Equalizer, "Ecualizador")
                            }
                            TextButton(onClick = { onOpenVideo(song) }) { Text("Video") }
                            TextButton(onClick = onOpenQueue) { Text("Cola (${player.queue.size})") }
                        }
                    }
                }
            }
        }
    }
}
}

private fun sampleArtworkColor(drawable: Drawable): Color? {
    val copy = drawable.constantState?.newDrawable()?.mutate() ?: return null
    val bitmap = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    copy.setBounds(0, 0, bitmap.width, bitmap.height)
    copy.draw(canvas)
    var red = 0f
    var green = 0f
    var blue = 0f
    for (x in 0 until bitmap.width) {
        for (y in 0 until bitmap.height) {
            val pixel = Color(bitmap.getPixel(x, y))
            red += pixel.red
            green += pixel.green
            blue += pixel.blue
        }
    }
    val count = (bitmap.width * bitmap.height).toFloat()
    bitmap.recycle()
    return Color(red / count, green / count, blue / count)
}

/** Cola actual, en el orden en que va a sonar. */
@Composable
internal fun QueueScreen(
    player: PlayerState,
    onClose: () -> Unit,
    onSkipTo: (Int, String) -> Unit,
    onRemove: (Int, String) -> Unit
) {
    BackHandler(onBack = onClose)
    // Se abre posicionada en la canción actual
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = player.playOrder.indexOf(player.currentIndex).coerceAtLeast(0)
    )
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding()) {
            ScreenHeader("Cola (${player.queue.size})", Icons.Back, "Volver", onClose)
            if (player.shuffle) {
                Text(
                    "Aleatorio activado: este es el orden en que van a sonar",
                    Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LazyColumn(Modifier.weight(1f), state = listState) {
                // La clave lleva el índice porque una canción puede estar repetida
                itemsIndexed(
                    player.playOrder,
                    key = { _, index -> "$index ${player.queue.getOrNull(index)?.url}" }
                ) { _, index ->
                    val song = player.queue.getOrNull(index) ?: return@itemsIndexed
                    QueueRow(
                        song = song,
                        current = index == player.currentIndex,
                        playing = player.playWhenReady && player.error == null,
                        onClick = { onSkipTo(index, song.url) },
                        onRemove = { onRemove(index, song.url) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueRow(
    song: Song,
    current: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (current) colors.primaryContainer else colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Cover(song.thumbnailUrl, 48.dp)
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (current) colors.onPrimaryContainer else colors.onSurface
            )
            Text(song.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall)
            if (current) {
                Text(
                    if (playing) "Sonando" else "En pausa",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onPrimaryContainer
                )
            }
        }
        Text(formatTime(song.durationSeconds * 1000), style = MaterialTheme.typography.bodySmall)
        IconButton(onClick = onRemove) { Icon(Icons.Remove, "Quitar de la cola") }
    }
}

/** Pide a Google una portada más grande; las demás URLs quedan igual. */
private fun largeCoverUrl(url: String?): String? =
    url?.replace(Regex("=w\\d+-h\\d+"), "=w720-h720")

/** Controles gigantes y pantalla siempre encendida. */
@Composable
private fun CarMode(
    song: Song,
    playing: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
            ) {
                Text(song.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2)
                Text(song.artist, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                val big = Modifier.fillMaxWidth().weight(1f)
                androidx.compose.material3.Button(onPlayPause, big) {
                    Text(if (playing) "Pausa" else "Reproducir", style = MaterialTheme.typography.headlineLarge)
                }
                androidx.compose.material3.Button(onNext, big) {
                    Text("Siguiente", style = MaterialTheme.typography.headlineLarge)
                }
                androidx.compose.material3.OutlinedButton(onPrevious, big) {
                    Text("Anterior", style = MaterialTheme.typography.headlineMedium)
                }
                TextButton(onClick = onClose) { Text("Salir del modo auto") }
            }
        }
    }
}
