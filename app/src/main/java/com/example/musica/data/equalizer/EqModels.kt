package com.example.musica.data.equalizer

import kotlin.math.ln
import kotlin.math.roundToInt

/** Modelos y presets, sin dependencias de Android. Niveles en milibelios (100 mB = 1 dB). */

data class EqSettings(
    val enabled: Boolean = false,
    /** Uno por banda del dispositivo; las que falten valen 0. */
    val levels: List<Int> = emptyList(),
    /** De 0 a [MAX_BASS]. */
    val bass: Int = 0
) {
    fun level(band: Int): Int = levels.getOrElse(band) { 0 }

    companion object {
        const val MAX_BASS = 1000
    }
}

/** Lo que soporta el dispositivo. */
data class EqCapabilities(
    val bandsHz: List<Int>,
    val minLevel: Int,
    val maxLevel: Int,
    val bassSupported: Boolean
)

/** Curvas en dB a frecuencias fijas; se adaptan a las bandas de cada dispositivo. */
enum class EqPreset(val label: String, private val curve: List<Pair<Int, Float>>) {
    FLAT("Plano", listOf(1000 to 0f)),
    BASS("Graves", listOf(60 to 6f, 230 to 4f, 910 to 0f, 14000 to 0f)),
    VOICE("Voz", listOf(60 to -2f, 230 to 0f, 910 to 4f, 3600 to 3f, 14000 to 0f)),
    ROCK("Rock", listOf(60 to 4f, 230 to 2f, 910 to -1f, 3600 to 2f, 14000 to 4f)),
    POP("Pop", listOf(60 to -1f, 230 to 2f, 910 to 4f, 3600 to 2f, 14000 to -1f));

    fun levelsFor(caps: EqCapabilities): List<Int> = caps.bandsHz.map {
        (decibelsAt(it) * 100).roundToInt().coerceIn(caps.minLevel, caps.maxLevel)
    }

    /** Interpola en escala logarítmica; fuera de los extremos repite el borde. */
    private fun decibelsAt(hz: Int): Float {
        val (lowHz, lowDb) = curve.lastOrNull { it.first <= hz } ?: return curve.first().second
        val (highHz, highDb) = curve.firstOrNull { it.first > hz } ?: return lowDb
        val position = (ln(hz.toDouble() / lowHz) / ln(highHz.toDouble() / lowHz)).toFloat()
        return lowDb + (highDb - lowDb) * position
    }
}
