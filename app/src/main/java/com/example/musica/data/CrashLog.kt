package com.example.musica.data

import android.content.Context
import android.os.Build

/** Guarda el último cierre inesperado para poder reportarlo. No se envía solo. */
object CrashLog {
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val prefs = PlaybackPrefs(context.applicationContext).prefs
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            prefs.edit().putString("crash", error.stackTraceToString().take(1500)).commit()
            previous?.uncaughtException(thread, error)
        }
    }

    fun report(context: Context): String {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        val crash = PlaybackPrefs(context).prefs.getString("crash", null) ?: "sin cierres registrados"
        return "Flypi Music $version · Android ${Build.VERSION.RELEASE} · ${Build.MODEL}\nQué pasó: \n\n$crash"
    }
}
