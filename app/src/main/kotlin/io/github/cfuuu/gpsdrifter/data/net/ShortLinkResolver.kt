package io.github.cfuuu.gpsdrifter.data.net

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Google 地圖短網址（maps.app.goo.gl、goo.gl/maps）：無法離線解析，需跟著轉址取得長網址。 */
object ShortLinkResolver {
    private const val MAX_HOPS = 5
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 5_000
    private const val HTTP_MULTIPLE_CHOICES = 300
    private const val HTTP_BAD_REQUEST = 400
    private const val SHORT_HOST = "maps.app.goo.gl"
    private const val LEGACY_HOST = "goo.gl"
    private const val LEGACY_PATH_PREFIX = "/maps"

    /** 只有 https 且主機是上述兩種短網址才會連線；其他一律不連。 */
    fun isShortLink(text: String): Boolean {
        val uri = parseUri(text.trim())
        val host = uri?.host?.lowercase()
        val path = uri?.path.orEmpty()
        val hostOk = host == SHORT_HOST || (host == LEGACY_HOST && path.startsWith(LEGACY_PATH_PREFIX))
        return hostOk && uri?.scheme.equals("https", ignoreCase = true) && uri?.userInfo == null
    }

    /** 把轉址的 Location 對照目前網址還原成絕對網址；無法解析時回傳 null。 */
    internal fun absoluteLocation(current: String, location: String?): String? {
        val base = parseUri(current)
        return if (base == null || location.isNullOrBlank()) {
            null
        } else {
            try {
                base.resolve(location.trim()).toString()
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    /**
     * 跟著短網址的轉址，直到出現不是短網址的目標就停止（不會去連那個目標），回傳該長網址。
     * 失敗、轉址過多或不是短網址時回傳 null。
     */
    suspend fun resolve(shortUrl: String): String? = withContext(Dispatchers.IO) {
        var current = shortUrl.trim()
        var result: String? = null
        var hops = 0
        while (result == null && hops < MAX_HOPS && isShortLink(current)) {
            val next = absoluteLocation(current, fetchLocation(current)) ?: break
            if (isShortLink(next)) current = next else result = next
            hops++
        }
        result
    }

    /** 對單一短網址發 GET 但不自動轉址，回傳 Location 標頭；非轉址回應或失敗時為 null。 */
    private fun fetchLocation(url: String): String? = try {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code in HTTP_MULTIPLE_CHOICES until HTTP_BAD_REQUEST) connection.getHeaderField("Location") else null
        } finally {
            connection.disconnect()
        }
    } catch (_: java.io.IOException) {
        null
    }

    private fun parseUri(text: String): URI? = try {
        URI(text)
    } catch (_: java.net.URISyntaxException) {
        null
    }
}
