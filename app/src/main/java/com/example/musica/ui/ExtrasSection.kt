package com.example.musica.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.musica.data.LibraryStore
import com.example.musica.data.PlaybackPrefs
import com.example.musica.data.exportJson
import com.example.musica.data.extractor.NewPipeMusicExtractor
import com.example.musica.data.importJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Temporizador, radio automática, respaldo e importación de playlists. */
@Composable
internal fun ExtrasSection() {
    val context = LocalContext.current
    val library = remember { LibraryStore.get(context) }
    val prefs = remember { PlaybackPrefs(context).prefs }
    val scope = rememberCoroutineScope()
    var sleepAt by remember { mutableStateOf(prefs.getLong("sleepAt", 0)) }
    var radio by remember { mutableStateOf(prefs.getBoolean("radio", true)) }
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) message = runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(library.exportJson().toByteArray()) }
            "Biblioteca exportada"
        }.getOrDefault("No se pudo exportar")
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) message = runCatching {
            library.importJson(context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
            "Biblioteca importada"
        }.getOrDefault("Ese archivo no es un respaldo válido")
    }

    Text("Temporizador para dormir")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0, 15, 30, 60).forEach { minutes ->
            FilterChip(minutes == 0 && sleepAt <= System.currentTimeMillis(), {
                val at = if (minutes == 0) 0L else System.currentTimeMillis() + minutes * 60_000L
                sleepAt = at
                prefs.edit().putLong("sleepAt", at).apply()
            }, { Text(if (minutes == 0) "No" else "$minutes min") })
        }
    }
    if (sleepAt > System.currentTimeMillis()) {
        Text("Se pausa a las " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(sleepAt))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Switch(radio, { radio = it; prefs.edit().putBoolean("radio", it).apply() })
        Text("Radio automática al terminar la cola")
    }
    Button(onClick = { save.launch("flypi-biblioteca.json") }) { Text("Exportar biblioteca") }
    OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }) { Text("Importar biblioteca") }
    OutlinedTextField(link, { link = it }, label = { Text("Enlace de playlist de YouTube") }, singleLine = true)
    Button(enabled = !busy && link.isNotBlank(), onClick = {
        busy = true
        message = "Importando…"
        scope.launch {
            message = try {
                val (name, songs) = NewPipeMusicExtractor().playlist(link.trim())
                val id = library.createPlaylist(name.ifBlank { "Playlist importada" })!!
                library.addToPlaylist(id, songs)
                "Se importaron ${songs.size} canciones"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "No se pudo importar ese enlace"
            }
            busy = false
        }
    }) { Text("Importar playlist") }
    OutlinedButton(onClick = {
        com.example.musica.data.Blocked.clear(context)
        message = "Ya no hay artistas bloqueados"
    }) { Text("Quitar artistas bloqueados") }
    OutlinedButton(onClick = {
        val known = (library.history.value + library.favorites.value).associateBy { it.url }
        // Hay una entrada por año: se suman antes de ordenar
        val top = library.listeningStats.value.groupBy { it.url }.values
            .sortedByDescending { years -> years.sumOf { it.plays } }.take(30)
            .map { it.first() }
            .map { known[it.url] ?: com.example.musica.data.extractor.Song(it.url, it.title, it.artist, 0, null) }
        message = if (top.isEmpty()) "Todavía no hay canciones escuchadas" else {
            val name = "Más escuchadas " + java.text.SimpleDateFormat("d/M", java.util.Locale.getDefault())
                .format(java.util.Date())
            val id = library.playlists.value.firstOrNull { it.name == name }?.id ?: library.createPlaylist(name)
            if (id != null) library.addToPlaylist(id, top)
            "Creada: $name"
        }
    }) { Text("Crear playlist de más escuchadas") }
    OutlinedButton(onClick = {
        message = "Buscando actualizaciones…"
        scope.launch {
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            val result = com.example.musica.data.checkUpdate(version)
            val url = result?.url
            message = when {
                result == null -> "No se pudo consultar GitHub"
                url == null -> "Ya tenés la última versión ($version)"
                else -> "Hay una versión nueva: ${result.latest}"
            }
            if (url != null) runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                )
            }
        }
    }) { Text("Buscar actualizaciones") }
    message?.let { Text(it) }
}
