package com.example.musica.data

import android.content.Context

/** Artistas que no deben aparecer en recomendaciones ni en la radio. */
object Blocked {
    fun all(context: Context): Set<String> =
        PlaybackPrefs(context).prefs.getStringSet("blocked", emptySet()).orEmpty().toSet()

    fun add(context: Context, artist: String) = save(context, all(context) + artist.trim().lowercase())

    fun clear(context: Context) = save(context, emptySet())

    private fun save(context: Context, set: Set<String>) =
        PlaybackPrefs(context).prefs.edit().putStringSet("blocked", set).apply()
}
