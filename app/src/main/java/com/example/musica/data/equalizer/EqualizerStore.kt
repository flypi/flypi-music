package com.example.musica.data.equalizer

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ajustes persistidos del ecualizador. Una instancia por proceso: la UI los cambia y el
 * servicio los aplica. Usar desde el hilo principal.
 */
class EqualizerStore private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("equalizer", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<EqSettings> = _settings.asStateFlow()

    private val _capabilities = MutableStateFlow<EqCapabilities?>(null)

    /** null hasta que el servicio consulta el audio del dispositivo. */
    val capabilities: StateFlow<EqCapabilities?> = _capabilities.asStateFlow()

    fun setCapabilities(capabilities: EqCapabilities) {
        _capabilities.value = capabilities
    }

    fun setEnabled(enabled: Boolean) = save(_settings.value.copy(enabled = enabled))

    fun setLevel(band: Int, level: Int) {
        val caps = _capabilities.value ?: return
        if (band !in caps.bandsHz.indices) return
        val levels = MutableList(caps.bandsHz.size) { _settings.value.level(it) }
        levels[band] = level.coerceIn(caps.minLevel, caps.maxLevel)
        save(_settings.value.copy(levels = levels))
    }

    fun applyPreset(preset: EqPreset) {
        val caps = _capabilities.value ?: return
        save(_settings.value.copy(levels = preset.levelsFor(caps)))
    }

    fun setBass(strength: Int) =
        save(_settings.value.copy(bass = strength.coerceIn(0, EqSettings.MAX_BASS)))

    /** Bandas y graves a cero; no cambia si está encendido. */
    fun reset() = save(EqSettings(enabled = _settings.value.enabled))

    private fun load() = EqSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        levels = prefs.getString(KEY_LEVELS, "").orEmpty()
            .split(',').mapNotNull { it.toIntOrNull() },
        bass = prefs.getInt(KEY_BASS, 0).coerceIn(0, EqSettings.MAX_BASS)
    )

    private fun save(settings: EqSettings) {
        _settings.value = settings
        prefs.edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putString(KEY_LEVELS, settings.levels.joinToString(","))
            .putInt(KEY_BASS, settings.bass)
            .apply()
    }

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LEVELS = "levels"
        private const val KEY_BASS = "bass"

        @Volatile
        private var instance: EqualizerStore? = null

        fun get(context: Context): EqualizerStore = instance ?: synchronized(this) {
            instance ?: EqualizerStore(context.applicationContext).also { instance = it }
        }
    }
}
