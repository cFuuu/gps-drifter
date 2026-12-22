package io.github.cfuuu.gpsdrifter.ui.map

import java.util.Locale
import kotlin.math.roundToInt

/** 畫面上時間與距離的顯示格式。 */
internal object Formatting {
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L
    private const val METERS_PER_KM = 1_000.0

    /** 不到一小時顯示 `mm:ss`，否則 `h:mm:ss`。 */
    fun duration(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0L)
        val hours = s / SECONDS_PER_HOUR
        val minutes = s % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
        val seconds = s % SECONDS_PER_MINUTE
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }

    /** 讓「17.0 km/h」這類數值換行時整組移到下一行，不會從空格或斜線斷開。 */
    fun unbroken(value: String): String = value.replace(" ", "\u00A0").replace("/", "\u2060/\u2060")

    /** 不到 1 公里顯示公尺，否則顯示一位小數的公里。 */
    fun distance(meters: Double): String = if (meters < METERS_PER_KM) {
        "${meters.coerceAtLeast(0.0).roundToInt()} m"
    } else {
        String.format(Locale.ROOT, "%.1f km", meters / METERS_PER_KM)
    }
}
