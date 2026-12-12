package io.github.cfuuu.gpsdrifter.simulation

/**
 * 移動冷卻：依兩個位置的距離，算出移動後建議等待的時間，讓位置變化的速度看起來合理。
 * 只是降低異常的機率，並不保證不被偵測。
 */
object Cooldown {
    /** 這個距離以內視為一般走動，不需要冷卻。 */
    const val FREE_METERS = 100.0

    /** 距離上限（公尺）對應的冷卻秒數，由小到大排列。 */
    @Suppress("MagicNumber") // 查詢表本身就是一組常數
    val TABLE: List<Pair<Double, Long>> = listOf(
        1_000.0 to 30L,
        5_000.0 to 120L,
        10_000.0 to 360L,
        25_000.0 to 660L,
        100_000.0 to 2_100L,
        500_000.0 to 3_900L,
        1_000_000.0 to 5_400L,
    )

    /** 超過表格最大距離時的冷卻秒數，也是任何冷卻的上限。 */
    const val MAX_SECONDS = 7_200L

    /** 移動 [distanceMeters] 需要的冷卻秒數。 */
    fun requiredSeconds(distanceMeters: Double): Long {
        if (!distanceMeters.isFinite() || distanceMeters <= FREE_METERS) return 0L
        return TABLE.firstOrNull { distanceMeters <= it.first }?.second ?: MAX_SECONDS
    }

    /** 已經過 [elapsedSeconds] 秒後，還要等待的秒數（不小於 0）。 */
    fun remainingSeconds(distanceMeters: Double, elapsedSeconds: Long): Long =
        (requiredSeconds(distanceMeters) - elapsedSeconds.coerceAtLeast(0L)).coerceAtLeast(0L)
}

/** 一次冷卻檢查的結果。 */
data class CooldownCheck(
    val distanceMeters: Double,
    val requiredSeconds: Long,
    val remainingSeconds: Long,
) {
    val isCoolingDown: Boolean get() = remainingSeconds > 0L
}

/** 從最後位置 [from]（在 [fromMillis] 時）移到 [to]，到 [nowMillis] 為止還要冷卻多久。 */
fun Cooldown.check(from: GeoPoint, fromMillis: Long, to: GeoPoint, nowMillis: Long): CooldownCheck {
    val distance = GeoMath.distanceMeters(from, to)
    val elapsed = (nowMillis - fromMillis) / MILLIS_PER_SECOND
    return CooldownCheck(distance, requiredSeconds(distance), remainingSeconds(distance, elapsed))
}

private const val MILLIS_PER_SECOND = 1000
