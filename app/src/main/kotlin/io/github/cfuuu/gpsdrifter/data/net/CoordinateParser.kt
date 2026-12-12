package io.github.cfuuu.gpsdrifter.data.net

import io.github.cfuuu.gpsdrifter.simulation.GeoPoint

/** 從使用者貼上的文字讀出座標：`25.033, 121.565`、`25.033 121.565`，或 Google 地圖的長網址。 */
object CoordinateParser {
    private const val NUMBER = """[-+]?\d{1,3}(?:\.\d+)?"""

    private val plain = Regex("""^\s*($NUMBER)\s*[,，\s]\s*($NUMBER)\s*$""")

    /** 依優先順序嘗試的網址格式：精確的 !3d!4d 標記優先於 @ 視角中心。 */
    private val urlPatterns = listOf(
        Regex("""!3d($NUMBER)!4d($NUMBER)"""),
        Regex("""[?&](?:q|query|ll|destination|center)=($NUMBER)(?:,|%2C)\s*($NUMBER)"""),
        Regex("""@($NUMBER),($NUMBER)""")
    )

    /** 讀不出座標或座標超出範圍時回傳 null。 */
    fun parse(text: String): GeoPoint? {
        val input = text.trim()
        return plain.find(input)?.let(::toPoint) ?: fromUrl(input)
    }

    private fun fromUrl(input: String): GeoPoint? {
        if (!input.startsWith("http", ignoreCase = true)) return null
        return urlPatterns.firstNotNullOfOrNull { pattern -> pattern.find(input)?.let(::toPoint) }
    }

    private fun toPoint(match: MatchResult): GeoPoint? =
        GeoPoint.parseOrNull(match.groupValues[1], match.groupValues[2])
}
