package com.example.musica.ui

import android.Manifest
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
import androidx.compose.material3.HorizontalDivider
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

private enum class Confirm { HISTORY, CACHE }

@Composable
internal fun SettingsScreen(
    historyCount: Int,
    cacheMessage: String?,
    onClearHistory: () -> Unit,
    onClearCache: () -> Unit,
    onClose: () -> Unit,
    onOpenEqualizer: () -> Unit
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
                NotificationSection()
                HorizontalDivider()

                Text("Sonido", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onOpenEqualizer) { Text("Ecualizador y graves") }
                HorizontalDivider()

                Text("Historial", style = MaterialTheme.typography.titleMedium)
                Text("Canciones guardadas: $historyCount")
                Button(
                    onClick = { confirm = Confirm.HISTORY },
                    enabled = historyCount > 0
                ) { Text("Borrar historial") }
                HorizontalDivider()

                Text("Caché de audio", style = MaterialTheme.typography.titleMedium)
                Text("Guarda hasta 512 MB para no volver a descargar lo que ya escuchaste.")
                Button(onClick = { confirm = Confirm.CACHE }) { Text("Vaciar caché") }
                cacheMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary)
                }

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
                Text(if (action == Confirm.HISTORY) "¿Borrar el historial?" else "¿Vaciar la caché?")
            },
            text = {
                Text(
                    if (action == Confirm.HISTORY) {
                        "Tus favoritos y playlists no se tocan."
                    } else {
                        "La canción cargada en el reproductor se conserva. Las demás se " +
                            "vuelven a descargar cuando las escuches. Las descargas no se borran."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (action == Confirm.HISTORY) onClearHistory() else onClearCache()
                    confirm = null
                }) { Text(if (action == Confirm.HISTORY) "Borrar" else "Vaciar") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun NotificationSection() {
    Text("Notificaciones", style = MaterialTheme.typography.titleMedium)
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
