package io.github.cfuuu.gpsdrifter.data.net

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val USER_AGENT = "GPSDrifter/0.1 (+https://github.com/cFuuu/gps-drifter)"

/** GETs [url] and returns the body, or null on any network/HTTP failure. */
internal suspend fun httpGet(url: String): String? = withContext(Dispatchers.IO) {
    try {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode in 200..299) connection.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            connection.disconnect()
        }
    } catch (_: java.io.IOException) {
        null
    }
}
