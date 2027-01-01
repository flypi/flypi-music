package com.example.musica.ui

import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.example.musica.player.PlayerState
import com.flypimusic.music.R

@Composable
internal fun Cover(url: String?, size: Dp) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}

@Composable
internal fun SeekBar(
    songUrl: String,
    player: PlayerState,
    positionMs: () -> Long,
    onSeek: (Long) -> Unit
) {
    // Mientras se arrastra, el slider ignora la posición del reproductor
    var dragPosition by remember(songUrl) { mutableStateOf<Float?>(null) }
    val duration = player.durationMs.coerceAtLeast(1).toFloat()
    val position = dragPosition ?: positionMs().toFloat().coerceIn(0f, duration)

    Slider(
        value = position,
        onValueChange = { dragPosition = it },
        onValueChangeFinished = {
            dragPosition?.let { onSeek(it.toLong()) }
            dragPosition = null
        },
        valueRange = 0f..duration,
        enabled = player.durationMs > 0
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatTime(position.toLong()), style = MaterialTheme.typography.labelSmall)
        Text(formatTime(player.durationMs), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun PlaybackControls(
    player: PlayerState,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit
) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant
    val playing = player.playWhenReady && player.error == null

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onShuffle) {
            Icon(
                Icons.Shuffle,
                if (player.shuffle) "Desactivar aleatorio" else "Activar aleatorio",
                tint = if (player.shuffle) active else inactive
            )
        }
        IconButton(onClick = onPrevious) { Icon(Icons.Previous, "Anterior") }
        Box(contentAlignment = Alignment.Center) {
            FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(72.dp)) {
                Icon(
                    if (playing) Icons.Pause else Icons.Play,
                    if (playing) "Pausar" else "Reproducir"
                )
            }
            if (player.isBuffering) CircularProgressIndicator(Modifier.size(84.dp))
        }
        IconButton(onClick = onNext) { Icon(Icons.Next, "Siguiente") }
        IconButton(onClick = onRepeat) {
            Icon(
                if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.RepeatOne
                else Icons.Repeat,
                when (player.repeatMode) {
                    Player.REPEAT_MODE_ALL -> "Repetir: todo"
                    Player.REPEAT_MODE_ONE -> "Repetir: una"
                    else -> "Repetir: no"
                },
                tint = if (player.repeatMode == Player.REPEAT_MODE_OFF) inactive else active
            )
        }
    }
}

@Composable
internal fun FavoriteButton(favorite: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            if (favorite) Icons.Heart else Icons.HeartOutline,
            if (favorite) "Quitar de favoritos" else "Agregar a favoritos",
            tint = if (favorite) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Íconos propios para no sumar la dependencia material-icons. */
internal object Icons {
    val Heart = icon(
        "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 " +
            "4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 " +
            "6.86-8.55 11.54L12 21.35z"
    )
    val HeartOutline = icon(
        "M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 " +
            "3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 " +
            "19.58 3 16.5 3zm-4.4 15.55l-.1.1-.1-.1C7.14 14.24 4 11.39 4 8.5 4 6.5 5.5 5 " +
            "7.5 5c1.54 0 3.04.99 3.57 2.36h1.87C13.46 5.99 14.96 5 16.5 5c2 0 3.5 1.5 3.5 " +
            "3.5 0 2.89-3.14 5.74-7.9 10.05z"
    )
    val Theme = icon(
        "M12 22c5.52 0 10-4.48 10-10S17.52 2 12 2 2 6.48 2 12s4.48 10 10 10zm1-17.93c3.94.49 " +
            "7 3.85 7 7.93s-3.05 7.44-7 7.93V4.07z"
    )
    val PlaylistAdd = icon("M14 10H2v2h12v-2zm0-4H2v2h12V6zm4 8v-4h-2v4h-4v2h4v4h2v-4h4v-2h-4zM2 16h8v-2H2v2z")
    val Remove = icon("M19 13H5v-2h14v2z")
    val Delete = icon("M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z")
    val Play = icon("M8 5v14l11-7z")
    val Pause = icon("M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    val Previous = icon("M6 6h2v12H6zm3.5 6l8.5 6V6z")
    val Next = icon("M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z")
    val Shuffle = icon(
        "M10.59 9.17L5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 " +
            "17.96 7.46 20 9.5V4h-5.5zm.33 9.41l-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 " +
            "2.04-3.13-3.13z"
    )
    val Repeat = icon("M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z")
    val RepeatOne = icon(
        "M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4zm-4-2V9h-1l-2 " +
            "1v1h1.5v4H13z"
    )

    val Settings = icon("M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z")
    val Queue = icon("M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z")
    val Back = icon("M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z")
    val Collapse = icon("M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z")

    val Download = icon("M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z")
    val Downloaded = icon("M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z")
    val Retry = icon("M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z")

    val Edit = icon("M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z")
    val Up = icon("M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z")
    val Down = icon("M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z")

    val Search = icon("M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z")
    val History = icon("M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8zm.5-13H11v6l5.25 3.15.75-1.23-4.5-2.67z")
    val Home = icon("M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z")

    val More = icon("M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z")
    val Equalizer = icon("M10 20h4V4h-4v16zm-6 0h4v-8H4v8zM16 9v11h4V9h-4z")

    private fun icon(path: String): ImageVector = ImageVector.Builder(
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black)).build()
}

internal fun formatSize(bytes: Long): String = "%.1f MB".format(bytes / (1024f * 1024f))

internal fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

/** Encabezado de las pantallas superpuestas. */
@Composable
internal fun ScreenHeader(
    title: String,
    icon: ImageVector,
    iconDescription: String,
    onIconClick: () -> Unit,
    action: @Composable () -> Unit = {}
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onIconClick) { Icon(icon, iconDescription) }
        Text(
            title,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.titleMedium
        )
        action()
    }
}

/** Logo horizontal; se elige según el tema aplicado en la app, no el del sistema. */
@Composable
internal fun Wordmark(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Image(
        painter = painterResource(if (dark) R.drawable.logo_wordmark_dark else R.drawable.logo_wordmark_light),
        contentDescription = "Flypi Music",
        modifier = modifier,
        contentScale = ContentScale.Fit
    )
}

/** Bloque con título para Ajustes y Ecualizador. */
@Composable
internal fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
