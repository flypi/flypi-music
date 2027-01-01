package com.example.musica.data

import android.content.Context
import android.content.SharedPreferences

/** Opciones de reproducción. La pantalla escribe y el servicio escucha los cambios. */
class PlaybackPrefs(context: Context) {
    val prefs: SharedPreferences = context.getSharedPreferences("playback", Context.MODE_PRIVATE)
    private val resume = context.getSharedPreferences("resume", Context.MODE_PRIVATE)

    var speed: Float
        get() = prefs.getFloat("speed", 1f)
        set(value) = prefs.edit().putFloat("speed", value).apply()
    var leveling: Boolean
        get() = prefs.getBoolean("leveling", false)
        set(value) = prefs.edit().putBoolean("leveling", value).apply()
    var fade: Boolean
        get() = prefs.getBoolean("fade", false)
        set(value) = prefs.edit().putBoolean("fade", value).apply()
    var skipNonMusic: Boolean
        get() = prefs.getBoolean("skip_non_music", false)
        set(value) = prefs.edit().putBoolean("skip_non_music", value).apply()
    var coverColors: Boolean
        get() = prefs.getBoolean("cover_colors", false)
        set(value) = prefs.edit().putBoolean("cover_colors", value).apply()

    fun resumePoint(url: String): Long = resume.getLong(url, 0)

    fun setResumePoint(url: String, positionMs: Long?) {
        if (positionMs == null) resume.edit().remove(url).apply()
        else resume.edit().putLong(url, positionMs).apply()
    }
}
