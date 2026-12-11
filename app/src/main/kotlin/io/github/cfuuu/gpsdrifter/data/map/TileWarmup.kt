package io.github.cfuuu.gpsdrifter.data.map

import java.net.HttpURLConnection
import java.net.URL

/**
 * Opens connections to the tile server before the map asks for tiles.
 *
 * On a slow or high-latency network the first request to a host costs about two seconds (DNS, TCP and TLS
 * handshakes), while later requests on a reused connection take 0.1 to 0.3 s. The map fires several tile
 * requests at once, so each would otherwise pay that setup cost itself. Warming up pays it once, early,
 * and the connections stay in the platform's pool for the tile downloader to reuse.
 */
object TileWarmup {
    private const val PARALLEL_CONNECTIONS = 6

    /** Returns immediately; the connections are opened on background threads. Failures are ignored. */
    fun start(layer: MapLayer) {
        val url = layer.warmupUrl
        repeat(PARALLEL_CONNECTIONS) {
            Thread {
                try {
                    val connection = URL(url).openConnection() as HttpURLConnection
                    connection.connectTimeout = 8_000
                    connection.readTimeout = 8_000
                    // Read the body fully and do NOT disconnect: that returns the connection to the pool.
                    connection.inputStream.use { stream ->
                        val buffer = ByteArray(8_192)
                        while (stream.read(buffer) >= 0) { /* discard */ }
                    }
                } catch (_: java.io.IOException) {
                    // Warm-up is best effort.
                }
            }.apply { isDaemon = true; name = "tile-warmup" }.start()
        }
    }
}
