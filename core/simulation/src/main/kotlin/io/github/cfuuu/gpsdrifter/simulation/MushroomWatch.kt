package io.github.cfuuu.gpsdrifter.simulation

/**
 * 靠近提醒的判斷：進入 [enterMeters] 內觸發一次，要離開到 [exitMeters] 外才重置，
 * 避免在邊界來回時重複提醒。
 */
class ProximityGate(val enterMeters: Double, val exitMeters: Double = enterMeters * EXIT_FACTOR) {
    private val inside = mutableSetOf<Long>()

    /** 依目前位置更新狀態，回傳這次新進入範圍的 id（依距離由近到遠）。 */
    fun update(position: GeoPoint, spots: Map<Long, GeoPoint>): List<Long> {
        inside.retainAll(spots.keys)
        val distances = spots.mapValues { GeoMath.distanceMeters(position, it.value) }
        distances.forEach { (id, d) -> if (d > exitMeters) inside.remove(id) }
        val entered = distances.filter { (id, d) -> d <= enterMeters && id !in inside }
        inside += entered.keys
        return entered.entries.sortedBy { it.value }.map { it.key }
    }

    /** 開始新的一次模擬時清空。 */
    fun reset() = inside.clear()

    companion object {
        const val EXIT_FACTOR = 1.5
    }
}

/** 蘑菇重生倒數。 */
object Respawn {
    /** 在 [clearedAtMs] 打完、重生需要 [respawnMs]，到 [nowMs] 為止還要等多久（不小於 0）。 */
    fun remainingMs(clearedAtMs: Long, respawnMs: Long, nowMs: Long): Long =
        (clearedAtMs + respawnMs - nowMs).coerceAtLeast(0L)
}
