package io.github.cfuuu.gpsdrifter.data.cooldown

import android.content.Context
import androidx.core.content.edit
import io.github.cfuuu.gpsdrifter.simulation.Cooldown
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint

/**
 * 記住「最後位置」與「模擬開始前的真實位置」，供冷卻時間計算。
 * 只存在 App 私有儲存空間（App 已關閉備份），座標用 raw bits 存放以免精度損失。
 */
class CooldownStore(context: Context) {
    private val prefs = context.getSharedPreferences("cooldown", Context.MODE_PRIVATE)

    /** 某個位置與當時的時間（epoch 毫秒）。 */
    data class Fix(val point: GeoPoint, val atMillis: Long)

    /** 最後一次被其他服務看到的位置：模擬中是模擬位置，停止後是真實位置。 */
    fun lastFix(): Fix? {
        val point = read(LAST) ?: return null
        return Fix(point, prefs.getLong(LAST_TIME, 0L))
    }

    fun saveLastFix(point: GeoPoint, atMillis: Long) {
        prefs.edit {
            write(LAST, point)
            putLong(LAST_TIME, atMillis)
        }
    }

    /** 開始模擬前量到的真實位置；停止模擬後位置會回到這裡。 */
    fun realOrigin(): GeoPoint? = read(REAL)

    fun saveRealOrigin(point: GeoPoint) {
        prefs.edit { write(REAL, point) }
    }

    /** 停止模擬時位置會跳回真實位置：回傳該次移動的距離與建議冷卻秒數，不需要冷卻就回傳 null。 */
    fun stopJump(current: GeoPoint): Pair<Double, Long>? {
        val real = realOrigin() ?: return null
        val distance = GeoMath.distanceMeters(current, real)
        val seconds = Cooldown.requiredSeconds(distance)
        return if (seconds > 0L) distance to seconds else null
    }

    private fun read(key: String): GeoPoint? {
        if (!prefs.contains("${key}_lat")) return null
        return try {
            GeoPoint(
                Double.fromBits(prefs.getLong("${key}_lat", 0L)),
                Double.fromBits(prefs.getLong("${key}_lon", 0L))
            )
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun android.content.SharedPreferences.Editor.write(key: String, point: GeoPoint) {
        putLong("${key}_lat", point.latitude.toRawBits())
        putLong("${key}_lon", point.longitude.toRawBits())
    }

    private companion object {
        const val LAST = "last"
        const val LAST_TIME = "last_time"
        const val REAL = "real"
    }
}
