package com.example.musica.ui

import com.example.musica.data.playback.PlaybackRules
import com.example.musica.data.PlaybackPrefs
import androidx.compose.material3.Switch
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

private enum class Confirm { HISTORY, CACHE, WRAPPED }

private const val DISCORD_USER = "flypi"
private const val DISCORD_INVITE = "https://discord.gg/4gtWeN2btB"

@Composable
internal fun SettingsScreen(
    historyCount: Int,
    cacheMessage: String?,
    onClearHistory: () -> Unit,
    onClearCache: () -> Unit,
    onClose: () -> Unit,
    onOpenEqualizer: () -> Unit,
    wrappedPlayCount: Int,
    onOpenWrapped: () -> Unit,
    onClearWrapped: () -> Unit
) {
    BackHandler(onBack = onClose)
    var confirm by rememberSaveable { mutableStateOf<Confirm?>(null) }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState())) {
            ScreenHeader("Ajustes", Icons.Back, "Volver", onClose)
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionCard("Notificaciones") { NotificationSection() }
                SectionCard("Reproducción") { PlaybackSection() }
                SectionCard("Sonido") {
                    Button(onClick = onOpenEqualizer) { Text("Ecualizador y graves") }
                }
                SectionCard("Tu Wrapped") {
                    Text("$wrappedPlayCount reproducciones guardadas en este dispositivo.")
                    Button(onClick = onOpenWrapped) { Text("Ver resumen del año") }
                    OutlinedButton(
                        onClick = { confirm = Confirm.WRAPPED },
                        enabled = wrappedPlayCount > 0
                    ) { Text("Borrar estadísticas") }
                }
                SectionCard("Historial") {
                    Text("Canciones guardadas: $historyCount")
                    Button(
                        onClick = { confirm = Confirm.HISTORY },
                        enabled = historyCount > 0
                    ) { Text("Borrar historial") }
                }
                SectionCard("Caché de audio") {
                    Text("Guarda hasta 512 MB para no volver a descargar lo que ya escuchaste.")
                    Button(onClick = { confirm = Confirm.CACHE }) { Text("Vaciar caché") }
                    cacheMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.primary)
                    }
                }
                SectionCard("Extras") { ExtrasSection() }
                SectionCard("Contacto") { ContactSection() }

                Wordmark(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 24.dp)
                        .height(40.dp)
                )
            }
        }
    }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = {
                Text(
                    when (action) {
                        Confirm.HISTORY -> "¿Borrar el historial?"
                        Confirm.CACHE -> "¿Vaciar la caché?"
                        Confirm.WRAPPED -> "¿Borrar las estadísticas?"
                    }
                )
            },
            text = {
                Text(
                    when (action) {
                        Confirm.HISTORY -> "Tus favoritos y playlists no se tocan."
                        Confirm.CACHE -> "La canción cargada en el reproductor se conserva. " +
                            "Las demás se vuelven a descargar cuando las escuches. " +
                            "Las descargas no se borran."
                        Confirm.WRAPPED -> "Se borrarán las estadísticas locales de escucha. " +
                            "Tu historial, favoritos y playlists no se modifican."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    when (action) {
                        Confirm.HISTORY -> onClearHistory()
                        Confirm.CACHE -> onClearCache()
                        Confirm.WRAPPED -> onClearWrapped()
                    }
                    confirm = null
                }) {
                    Text(if (action == Confirm.CACHE) "Vaciar" else "Borrar")
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } }
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackSection() {
    val context = LocalContext.current
    val prefs = remember { PlaybackPrefs(context) }
    var speed by remember { mutableStateOf(prefs.speed) }
    var leveling by remember { mutableStateOf(prefs.leveling) }
    var fade by remember { mutableStateOf(prefs.fade) }
    var skip by remember { mutableStateOf(prefs.skipNonMusic) }
    var colors by remember { mutableStateOf(prefs.coverColors) }

    Text("Velocidad")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlaybackRules.SPEEDS.forEach { value ->
            FilterChip(speed == value, { speed = value; prefs.speed = value }, { Text("${value}x") })
        }
    }
    Toggle("Volumen parejo (Android 9 o superior)", leveling) { leveling = it; prefs.leveling = it }
    Toggle("Fundido entre canciones", fade) { fade = it; prefs.fade = it }
    Toggle("Saltar partes sin música (SponsorBlock)", skip) { skip = it; prefs.skipNonMusic = it }
    Toggle("Colores según la portada", colors) { colors = it; prefs.coverColors = it }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
private fun ContactSection() {
    val context = LocalContext.current
    fun copy(text: String, message: String) {
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Discord", text))
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    Text("Discord: $DISCORD_USER")
    Button(onClick = {
        // Si no hay ninguna app que abra el enlace, se copia
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DISCORD_INVITE)))
        }.onFailure { copy(DISCORD_INVITE, "Enlace copiado") }
    }) { Text("Unirme al servidor") }
    OutlinedButton(onClick = { copy(DISCORD_USER, "Usuario copiado") }) { Text("Copiar usuario") }
    OutlinedButton(onClick = {
        copy(com.example.musica.data.CrashLog.report(context), "Datos copiados: pegalos en el servidor")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DISCORD_INVITE))) }
    }) { Text("Reportar un error") }
}

@Composable
private fun NotificationSection() {
    // Antes de Android 13 no existe el permiso
    if (Build.VERSION.SDK_INT < 33) {
        Text("Tu versión de Android no necesita un permiso.")
        return
    }
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasNotificationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }
    // Puede haber cambiado desde los ajustes del sistema
    LifecycleResumeEffect(Unit) {
        granted = hasNotificationPermission(context)
        onPauseOrDispose {}
    }
    if (granted) {
        Text("Permiso concedido.")
    } else {
        Text("Sin permiso. Los controles de reproducción se siguen mostrando.")
        Button(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
            Text("Permitir notificaciones")
        }
        // Si Android ya no muestra el diálogo, hay que activarlo desde acá
        OutlinedButton(onClick = {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )
        }) { Text("Abrir ajustes de Android") }
    }
}

/** Pide el permiso una sola vez, la primera vez que se reproduce algo. */
@Composable
internal fun RequestNotificationPermissionOnFirstPlay(playing: Boolean) {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}
    LaunchedEffect(playing) {
        if (!playing || hasNotificationPermission(context)) return@LaunchedEffect
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (prefs.getBoolean("notifications_asked", false)) return@LaunchedEffect
        prefs.edit().putBoolean("notifications_asked", true).apply()
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

private fun hasNotificationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
