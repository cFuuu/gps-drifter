package io.github.cfuuu.gpsdrifter.simulation

import java.io.IOException
import java.io.InputStream

/** GPX 中的路線（<rte> 或 <trk>）。 */
data class GpxRoute(val name: String, val points: List<GeoPoint>)

/** GPX 中的航點（<wpt>）。 */
data class GpxWaypoint(val name: String, val point: GeoPoint)

/** 讀取 GPX 的結果；格式錯誤或沒有有效內容時兩個清單皆為空。 */
data class GpxFile(val routes: List<GpxRoute> = emptyList(), val waypoints: List<GpxWaypoint> = emptyList()) {
    val isEmpty: Boolean get() = routes.isEmpty() && waypoints.isEmpty()
}

/**
 * GPX 1.1 編解碼（純 JDK，不依賴 Android）。
 * 輸入視為不受信任：禁用 DOCTYPE／外部實體、限制檔案大小、名稱長度與每條路線的點數。
 */
object Gpx {
    const val MAX_BYTES = 5 * 1024 * 1024
    const val MAX_NAME_LENGTH = 60
    const val MAX_POINTS = 5000
    private const val MIN_ROUTE_POINTS = 2
    private const val NAMESPACE = "http://www.topografix.com/GPX/1/1"

    /** 把一條路線寫成 GPX 1.1 的 <rte>。 */
    fun write(name: String, points: List<GeoPoint>): String = document {
        append("  <rte>\n    <name>").append(escape(clean(name))).append("</name>\n")
        points.forEach { append("    <rtept ").append(coords(it)).append("/>\n") }
        append("  </rte>\n")
    }

    /** 把單一地點寫成 GPX 1.1 的 <wpt>。 */
    fun writeWaypoint(name: String, point: GeoPoint): String = document {
        append("  <wpt ").append(coords(point)).append(">\n    <name>")
        append(escape(clean(name))).append("</name>\n  </wpt>\n")
    }

    /** 解析 GPX 文字；任何錯誤都回傳空結果而不丟例外。 */
    fun read(xml: String): GpxFile {
        val text = xml.removePrefix("﻿")
        val rejected = text.length > MAX_BYTES ||
            text.toByteArray(Charsets.UTF_8).size > MAX_BYTES ||
            text.contains("<!DOCTYPE", ignoreCase = true) ||
            text.contains("<!ENTITY", ignoreCase = true)
        return if (rejected) GpxFile() else GpxParser.parse(text)
    }

    /** 從串流讀取（最多讀 [MAX_BYTES] 個位元組，超過視為無效）。 */
    fun read(input: InputStream): GpxFile = try {
        val bytes = readCapped(input)
        if (bytes.size > MAX_BYTES) GpxFile() else read(String(bytes, Charsets.UTF_8))
    } catch (_: IOException) {
        GpxFile()
    }

    /** 均勻抽樣到最多 [limit] 點，一定保留第一與最後一點。 */
    fun downsample(points: List<GeoPoint>, limit: Int = MAX_POINTS): List<GeoPoint> {
        if (points.size <= limit || limit < MIN_ROUTE_POINTS) return points
        val last = (points.size - 1).toLong()
        return List(limit) { points[(it * last / (limit - 1)).toInt()] }
    }

    private fun document(body: StringBuilder.() -> Unit): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"GPS Drifter\" xmlns=\"").append(NAMESPACE).append("\">\n")
        body()
        append("</gpx>\n")
    }

    private fun coords(p: GeoPoint) = "lat=\"${p.latitude}\" lon=\"${p.longitude}\""

    internal fun clean(name: String) = name.trim().take(MAX_NAME_LENGTH)

    private fun escape(text: String): String = buildString {
        for (c in text) {
            when {
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' -> append("&quot;")
                c == '\'' -> append("&apos;")
                isXmlChar(c) -> append(c)
            }
        }
    }

    /** 控制字元在 XML 1.0 不合法，直接丟棄；代理字元保留（成對才合法，由編碼器處理）。 */
    private fun isXmlChar(c: Char) = c >= ' ' || c == '\t' || c == '\n' || c == '\r'
}

private const val READ_CHUNK = 8192

/** 最多讀 [Gpx.MAX_BYTES] + 1 個位元組（不用 readNBytes，避免舊版 Android 缺少該 API）。 */
private fun readCapped(input: InputStream): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(READ_CHUNK)
    val limit = Gpx.MAX_BYTES + 1
    while (out.size() < limit) {
        val n = input.read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
