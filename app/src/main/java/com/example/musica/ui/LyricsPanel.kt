package com.example.musica.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.material3.Button
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.musica.data.lyrics.LyricLine
import com.example.musica.data.lyrics.Lyrics

/** Estado de la letra de una canción; [songUrl] evita mostrar la de la anterior. */
sealed interface LyricsState {
    val songUrl: String?

    data object Idle : LyricsState {
        override val songUrl: String? = null
    }
    data class Loading(override val songUrl: String) : LyricsState
    data class Ready(override val songUrl: String, val lyrics: Lyrics) : LyricsState
    data class Failed(override val songUrl: String) : LyricsState
}

@Composable
internal fun LyricsPanel(
    state: LyricsState,
    songUrl: String,
    positionMs: () -> Long,
    onRetry: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(listOf(colors.primaryContainer, colors.surfaceContainer))
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        // Un estado de otra canción significa que la nueva todavía no empezó a cargar
        val current = state.takeIf { it.songUrl == songUrl }
        when (current) {
            null, LyricsState.Idle, is LyricsState.Loading -> CircularProgressIndicator()
            is LyricsState.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No se pudo buscar la letra. Revisá la conexión.", textAlign = TextAlign.Center)
                OutlinedButton(onClick = onRetry) { Text("Reintentar") }
            }
            is LyricsState.Ready -> when (val lyrics = current.lyrics) {
                Lyrics.NotFound -> Text("No encontramos la letra de esta canción")
                Lyrics.Instrumental -> Text("Tema instrumental")
                is Lyrics.Text ->
                    if (lyrics.lines.isEmpty()) {
                        Text(
                            lyrics.plain,
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 24.dp),
                            style = MaterialTheme.typography.titleLarge,
                            lineHeight = 34.sp
                        )
                    } else {
                        SyncedLyrics(lyrics.lines, positionMs, onSeek)
                    }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, positionMs: () -> Long, onSeek: (Long) -> Unit) {
    // -1 antes de la primera línea
    // Solo se redibuja cuando cambia de línea
    val current by rememberUpdatedState(positionMs)
    val active by remember(lines) { derivedStateOf { lines.indexOfLast { it.timeMs <= current() } } }
    val listState = rememberLazyListState()
    // Al desplazarse a mano la letra deja de seguir a la canción
    var following by remember(lines) { mutableStateOf(true) }
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) following = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // La línea actual queda cerca del primer tercio del panel
        val offset = with(LocalDensity.current) { (maxHeight / 3).roundToPx() }
        LaunchedEffect(lines, active, offset, following) {
            if (following) listState.animateScrollToItem(active.coerceAtLeast(0), -offset)
        }
        val colors = MaterialTheme.colorScheme
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(lines) { index, line ->
                val color by animateColorAsState(
                    when {
                        index == active -> colors.primary
                        index < active -> colors.onSurface.copy(alpha = 0.4f)
                        else -> colors.onSurface.copy(alpha = 0.7f)
                    },
                    label = "lyricColor"
                )
                Text(
                    line.text.ifEmpty { "♪" },
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        // La línea que suena lleva fondo propio
                        .background(if (index == active) colors.surface.copy(alpha = 0.7f) else Color.Transparent)
                        .clickable {
                            onSeek(line.timeMs)
                            following = true
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    style = if (index == active) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.headlineSmall,
                    fontWeight = if (index == active) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = color
                )
            }
        }
        if (!following) Button(
            onClick = { following = true },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
        ) { Text("Volver a lo que suena") }
    }
}
