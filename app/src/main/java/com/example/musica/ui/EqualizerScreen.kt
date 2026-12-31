package com.example.musica.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.musica.data.equalizer.EqCapabilities
import com.example.musica.data.equalizer.EqPreset
import com.example.musica.data.equalizer.EqSettings

data class EqualizerActions(
    val setEnabled: (Boolean) -> Unit,
    val setLevel: (Int, Int) -> Unit,
    val applyPreset: (EqPreset) -> Unit,
    val setBass: (Int) -> Unit,
    val reset: () -> Unit
)

@Composable
internal fun EqualizerScreen(
    settings: EqSettings,
    capabilities: EqCapabilities?,
    actions: EqualizerActions,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState())) {
            ScreenHeader("Ecualizador", Icons.Back, "Volver", onClose)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    capabilities == null -> Text("Preparando el audio…")
                    capabilities.bandsHz.isEmpty() && !capabilities.bassSupported ->
                        Text("Este dispositivo no permite usar ecualizador ni refuerzo de graves.")
                    else -> Controls(settings, capabilities, actions)
                }
            }
        }
    }
}

@Composable
private fun Controls(settings: EqSettings, caps: EqCapabilities, actions: EqualizerActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (settings.enabled) "Encendido" else "Apagado",
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium
        )
        Switch(
            checked = settings.enabled,
            onCheckedChange = actions.setEnabled,
            modifier = Modifier.semantics { contentDescription = "Ecualizador" }
        )
    }

    if (caps.bandsHz.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val current = List(caps.bandsHz.size) { settings.level(it) }
            EqPreset.entries.forEach { preset ->
                FilterChip(
                    selected = current == preset.levelsFor(caps),
                    onClick = { actions.applyPreset(preset) },
                    enabled = settings.enabled,
                    label = { Text(preset.label) }
                )
            }
        }
        caps.bandsHz.forEachIndexed { band, hz ->
            val level = settings.level(band).coerceIn(caps.minLevel, caps.maxLevel)
            val name = if (hz >= 1000) "%.1f kHz".format(hz / 1000f) else "$hz Hz"
            Row {
                Text(name, Modifier.weight(1f))
                Text("%+.1f dB".format(level / 100f))
            }
            Slider(
                value = level.toFloat(),
                onValueChange = { actions.setLevel(band, it.toInt()) },
                valueRange = caps.minLevel.toFloat()..caps.maxLevel.toFloat(),
                enabled = settings.enabled,
                modifier = Modifier.semantics { contentDescription = name }
            )
        }
    } else {
        Text("Este dispositivo no permite ajustar bandas.")
    }

    HorizontalDivider()
    if (caps.bassSupported) {
        Row {
            Text("Refuerzo de graves", Modifier.weight(1f))
            Text("${settings.bass / 10} %")
        }
        Slider(
            value = settings.bass.toFloat(),
            onValueChange = { actions.setBass(it.toInt()) },
            valueRange = 0f..EqSettings.MAX_BASS.toFloat(),
            enabled = settings.enabled,
            modifier = Modifier.semantics { contentDescription = "Refuerzo de graves" }
        )
    } else {
        Text("Este dispositivo no permite reforzar los graves.")
    }
    OutlinedButton(onClick = actions.reset) { Text("Restablecer") }
}
