package com.example.musica.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.example.musica.data.equalizer.EqCapabilities
import com.example.musica.data.equalizer.EqSettings
import com.example.musica.data.equalizer.EqualizerStore

/**
 * Ecualizador y refuerzo de graves sobre la sesión de audio del reproductor. Muchos
 * dispositivos no los soportan o fallan: ningún error de acá puede cortar la reproducción.
 */
internal class AudioEffectsController(private val store: EqualizerStore) {

    private var sessionId = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    fun attach(audioSessionId: Int) {
        // 0 es "sin sesión" (y como sesión de efectos sería la salida global)
        if (audioSessionId <= 0 || audioSessionId == sessionId) return
        release()
        sessionId = audioSessionId
        equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        store.setCapabilities(readCapabilities())
        apply(store.settings.value)
    }

    fun apply(settings: EqSettings) {
        equalizer?.let { eq ->
            runCatching {
                if (settings.enabled) {
                    val range = eq.bandLevelRange
                    for (band in 0 until eq.numberOfBands) {
                        val level = settings.level(band)
                            .coerceIn(range[0].toInt(), range[1].toInt())
                        eq.setBandLevel(band.toShort(), level.toShort())
                    }
                }
                eq.setEnabled(settings.enabled)
            }
        }
        bassBoost?.let { boost ->
            runCatching {
                val active = settings.enabled && settings.bass > 0
                if (active) boost.setStrength(settings.bass.toShort())
                boost.setEnabled(active)
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        sessionId = 0
    }

    private fun readCapabilities(): EqCapabilities {
        var bands = emptyList<Int>()
        var min = 0
        var max = 0
        equalizer?.let { eq ->
            runCatching {
                val range = eq.bandLevelRange
                // getCenterFreq devuelve miliHz
                val frequencies = List(eq.numberOfBands.toInt()) {
                    eq.getCenterFreq(it.toShort()) / 1000
                }
                min = range[0].toInt()
                max = range[1].toInt()
                bands = frequencies
            }
        }
        val bass = bassBoost?.let { runCatching { it.strengthSupported }.getOrDefault(false) }
        return EqCapabilities(bands, min, max, bass == true)
    }
}
