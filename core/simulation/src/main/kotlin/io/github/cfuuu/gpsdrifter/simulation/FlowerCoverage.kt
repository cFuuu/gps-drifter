package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.ceil
import kotlin.math.floor

/** 軌跡上的一個點與當時的時間（epoch 毫秒）。 */
data class TrackPoint(val point: GeoPoint, val atMs: Long)

/** 種花格子：經緯度以 [FlowerCoverage.CELL_DEGREES] 切成的方格索引（x 對應經度、y 對應緯度）。 */
data class FlowerCell(val x: Int, val y: Int) {
    /** 格子西南角的座標。 */
    val southWest: GeoPoint
        get() = GeoPoint(y * FlowerCoverage.CELL_DEGREES, x * FlowerCoverage.CELL_DEGREES)

    /** 格子東北角的座標。 */
    val northEast: GeoPoint
        get() = GeoPoint((y + 1) * FlowerCoverage.CELL_DEGREES, (x + 1) * FlowerCoverage.CELL_DEGREES)
}

/** 每次種花涵蓋的範圍（格數）；南北向比東西向多一格。 */
data class PlantingArea(val eastWestCells: Int, val northSouthCells: Int) {
    companion object {
        const val MAX_SQUAD = 40
        private const val SQUAD_PER_TIER = 10

        /** 依隊伍隻數：1–9 隻 1×2、10–19 隻 2×3 … 40 隻 5×6（東西×南北）。 */
        fun forSquad(size: Int): PlantingArea {
            val tier = size.coerceIn(1, MAX_SQUAD) / SQUAD_PER_TIER
            return PlantingArea(tier + 1, tier + 2)
        }
    }
}

/** 覆蓋結果：每一格被種過的次數。 */
data class CoverageResult(val visits: Map<FlowerCell, Int>) {
    val coveredCells: Int get() = visits.size

    /** 種過不只一次的格子佔全部格子的比例（0–1）。 */
    val repeatRatio: Double
        get() = if (visits.isEmpty()) 0.0 else visits.values.count { it > 1 }.toDouble() / visits.size
}

/**
 * 依軌跡估算種花覆蓋的格子（規則取自社群整理的公開資料，僅供參考）：
 * - 世界切成約 5m 見方、以經緯度固定的格子
 * - 移動時以所在格為中心種下 [PlantingArea] 大小的範圍
 * - 速度超過 [MAX_PLANTING_MPS] 不種；同一格 [REPLANT_MS] 內不會重種；花保留 [LIFETIME_MS]
 */
object FlowerCoverage {
    const val CELL_DEGREES = 0.000045

    /** 花在地圖上保留的時間（7 天）。 */
    const val LIFETIME_MS = 7L * 24 * 60 * 60 * 1000

    /** 同一格重種的最短間隔（5 分鐘）。 */
    const val REPLANT_MS = 5L * 60 * 1000

    /** 超過這個速度（約 16 km/h）不種花。 */
    const val MAX_PLANTING_MPS = 16.0 / 3.6

    /** 相鄰兩點間隔超過這個時間，視為不同次的模擬，不補中間的格子。 */
    const val MAX_GAP_MS = 60_000L

    /** 補點的間距：比格子小一些，確保中間的格子都被走到。 */
    private const val FILL_STEP_METERS = 2.5

    private const val MILLIS_PER_SECOND = 1000.0

    fun cellOf(point: GeoPoint): FlowerCell =
        FlowerCell(floor(point.longitude / CELL_DEGREES).toInt(), floor(point.latitude / CELL_DEGREES).toInt())

    /** 計算 [nowMs] 時仍存在的花所覆蓋的格子；[track] 不需要事先排序。 */
    fun cover(track: List<TrackPoint>, area: PlantingArea, nowMs: Long): CoverageResult {
        val fresh = track.filter { nowMs - it.atMs in 0..LIFETIME_MS }.sortedBy { it.atMs }
        val lastPlanted = HashMap<FlowerCell, Long>()
        val visits = HashMap<FlowerCell, Int>()
        fun plant(point: GeoPoint, atMs: Long) {
            val center = cellOf(point)
            for (dx in -(area.eastWestCells - 1) / 2..area.eastWestCells / 2) {
                for (dy in -(area.northSouthCells - 1) / 2..area.northSouthCells / 2) {
                    val cell = FlowerCell(center.x + dx, center.y + dy)
                    val last = lastPlanted[cell]
                    if (last == null || atMs - last >= REPLANT_MS) {
                        lastPlanted[cell] = atMs
                        visits[cell] = (visits[cell] ?: 0) + 1
                    }
                }
            }
        }
        fresh.forEachIndexed { index, current ->
            val previous = fresh.getOrNull(index - 1)
            if (previous == null || !plantsAlong(previous, current)) {
                plant(current.point, current.atMs)
            } else {
                fillSegment(previous, current, ::plant)
            }
        }
        return CoverageResult(visits)
    }

    /** 兩點之間是同一次模擬、且速度在可種花範圍內，才把中間也算進去。 */
    private fun plantsAlong(from: TrackPoint, to: TrackPoint): Boolean {
        val dt = to.atMs - from.atMs
        if (dt <= 0 || dt > MAX_GAP_MS) return false
        return GeoMath.distanceMeters(from.point, to.point) / (dt / MILLIS_PER_SECOND) <= MAX_PLANTING_MPS
    }

    // 從上一點（已種過）之後沿線取樣到這一點，時間依比例內插。
    private fun fillSegment(from: TrackPoint, to: TrackPoint, plant: (GeoPoint, Long) -> Unit) {
        val distance = GeoMath.distanceMeters(from.point, to.point)
        val steps = ceil(distance / FILL_STEP_METERS).toInt().coerceAtLeast(1)
        for (i in 1..steps) {
            val f = i.toDouble() / steps
            val point = GeoPoint(
                from.point.latitude + (to.point.latitude - from.point.latitude) * f,
                from.point.longitude + (to.point.longitude - from.point.longitude) * f
            )
            plant(point, from.atMs + ((to.atMs - from.atMs) * f).toLong())
        }
    }
}
