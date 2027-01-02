package com.example.musica.data

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private fun newer(latest: String, current: String): Boolean {
    val a = latest.split(".").map { it.toIntOrNull() ?: 0 }
    val b = current.split(".").map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

/** Resultado de consultar GitHub. [url] es null si ya se tiene la última. */
data class UpdateCheck(val url: String?, val latest: String)

/** Devuelve null si no se pudo consultar. */
suspend fun checkUpdate(current: String): UpdateCheck? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = URL("https://api.github.com/repos/flypi/flypi-music/releases/latest")
            .openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val latest = json.getString("tag_name").removePrefix("v")
        UpdateCheck(json.getString("html_url").takeIf { newer(latest, current) }, latest)
    }.getOrNull()
}

/** Dirección de la release más nueva, o null si no hay o no se pudo consultar. */
suspend fun findUpdate(current: String): String? = checkUpdate(current)?.url
