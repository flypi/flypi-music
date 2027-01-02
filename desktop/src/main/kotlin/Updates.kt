package flypi

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/** La versión sale de app/build.gradle.kts al compilar, igual que en Android. */
val appVersion: String by lazy {
    object {}.javaClass.getResource("/version.txt")?.readText()?.trim() ?: "0"
}

data class Release(val version: String, val url: String) {
    fun isNewer(): Boolean {
        val a = version.split(".").map { it.toIntOrNull() ?: 0 }
        val b = appVersion.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}

/** Consulta la última release publicada. Bloquea: llamar fuera del hilo de la ventana. */
fun latestRelease(): Release {
    val connection = URL("https://api.github.com/repos/flypi/flypi-music/releases/latest")
        .openConnection() as HttpURLConnection
    connection.connectTimeout = 8000
    connection.readTimeout = 8000
    val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
    return Release(json.getString("tag_name").removePrefix("v"), json.getString("html_url"))
}
