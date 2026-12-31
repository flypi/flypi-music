package com.example.musica.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.musica.data.ListeningStat
import com.example.musica.data.wrappedSummary
import java.util.Calendar

@Composable
internal fun WrappedScreen(stats: List<ListeningStat>, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val year = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val summary = remember(stats, year) { stats.wrappedSummary(year) }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
            ScreenHeader("Tu Wrapped ${summary.year}", Icons.Back, "Volver", onClose)
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionCard("Tu año en música") {
                    if (summary.totalPlays == 0) {
                        Text("Tu resumen aparecerá a medida que escuches música.")
                    } else {
                        Text(
                            "${summary.listenedMs / 3_600_000} h " +
                                "${(summary.listenedMs / 60_000) % 60} min escuchados",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${summary.totalPlays}", style = MaterialTheme.typography.titleLarge)
                                Text("reproducciones", style = MaterialTheme.typography.bodySmall)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("${summary.uniqueSongs}", style = MaterialTheme.typography.titleLarge)
                                Text("canciones", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (summary.topArtist != null) {
                    SectionCard("Tu artista más escuchado") {
                        Text(summary.topArtist, style = MaterialTheme.typography.headlineSmall)
                        Text("${summary.topArtistPlays} reproducciones")
                    }
                }
                if (summary.topSongs.isNotEmpty()) {
                    SectionCard("Tus canciones favoritas del año") {
                        summary.topSongs.forEachIndexed { index, song ->
                            WrappedSongRow(index + 1, song)
                        }
                    }
                }
                Text(
                    "Las estadísticas se cuentan desde esta versión y se guardan solo " +
                        "en este dispositivo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun WrappedSongRow(rank: Int, song: ListeningStat) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("$rank", color = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1)
            Text(
                song.artist,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text("${song.plays}×", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
