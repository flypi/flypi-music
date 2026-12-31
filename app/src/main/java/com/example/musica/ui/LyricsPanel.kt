package com.example.musica.ui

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
    positionMs: Long,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier, contentAlignment = Alignment.Center) {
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
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            textAlign = TextAlign.Center
                        )
                    } else {
                        SyncedLyrics(lyrics.lines, positionMs)
                    }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, positionMs: Long) {
    // -1 antes de la primera línea
    val active = lines.indexOfLast { it.timeMs <= positionMs }
    val listState = rememberLazyListState()
    LaunchedEffect(lines, active) {
        listState.animateScrollToItem((active - 2).coerceAtLeast(0))
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(lines) { index, line ->
            val colors = MaterialTheme.colorScheme
            Text(
                line.text.ifEmpty { "♪" },
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (index == active) FontWeight.Bold else FontWeight.Normal,
                color = if (index == active) colors.primary else colors.onSurfaceVariant
            )
        }
    }
}
