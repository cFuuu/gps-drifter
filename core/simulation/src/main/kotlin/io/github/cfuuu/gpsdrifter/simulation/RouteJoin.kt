package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.abs
import kotlin.math.cos

/** 中途換路線時，找出目前位置要接到新路線的哪裡。 */
object RouteJoin {
    /**
     * 接上的位置：[offsetMeters] 是在一圈（見 [RoutePatrolDrift.lapLengthMeters]）裡從起點量起的距離，
     * 可直接放進 [RouteResume]；[point] 是路線上對應的點，[distanceMeters] 是目前位置到它的距離。
     */
    data class Result(val offsetMeters: Double, val point: GeoPoint, val distanceMeters: Double)

    /** 比最近的候選遠多少以內都算「夠近」，再從中挑方向最順的（雙向分隔道路兩側車道的寬度量級）。 */
    private const val SLACK_METERS = 15.0
    private const val HALF_CIRCLE = 180.0
    private const val FULL_CIRCLE = 360.0

    /** 接上點離一圈終點在這距離內就視為起點；只用來吸收浮點誤差。 */
    private const val LAP_END_EPSILON_METERS = 1e-6

    private class Candidate(val offset: Double, val point: GeoPoint, val distance: Double, val bearing: Double)

    /**
     * 把 [from] 投影到 [waypoints] 組成的路線（依 [mode] 與引擎相同的方式接成環線或來回）。
     * 有 [bearingDegrees]（目前行進方向）時，在夠近的候選中取方向最接近的：
     * 來回模式可分辨去程或回程，路線來回經過同一條路時也不會接到反方向。
     */
    fun find(waypoints: List<GeoPoint>, mode: PatrolMode, from: GeoPoint, bearingDegrees: Double? = null): Result {
        require(waypoints.size >= 2) { "need at least 2 waypoints" }
        val path = patrolPath(waypoints, mode)
        val oneWay = path.zipWithNext { a, b -> GeoMath.distanceMeters(a, b) }.sum()
        val candidates = mutableListOf<Candidate>()
        var start = 0.0
        for (i in 0 until path.size - 1) {
            val a = path[i]
            val b = path[i + 1]
            val length = GeoMath.distanceMeters(a, b)
            if (length > 0.0) {
                val along = length * projectFraction(a, b, from)
                val bearing = GeoMath.bearingDegrees(a, b)
                val point = GeoMath.offset(a, along, bearing)
                val distance = GeoMath.distanceMeters(point, from)
                candidates += Candidate(start + along, point, distance, bearing)
                if (mode == PatrolMode.PING_PONG) {
                    // 回程：同一點在一圈的後半段，方向相反。
                    val backBearing = (bearing + HALF_CIRCLE) % FULL_CIRCLE
                    candidates += Candidate(2 * oneWay - (start + along), point, distance, backBearing)
                }
            }
            start += length
        }
        require(candidates.isNotEmpty()) { "route has zero length" }
        val nearest = candidates.minOf { it.distance }
        val close = candidates.filter { it.distance <= nearest + SLACK_METERS }
        val best = if (bearingDegrees == null) {
            close.minBy { it.distance }
        } else {
            close.minWith(compareBy<Candidate> { angleBetween(it.bearing, bearingDegrees) }.thenBy { it.distance })
        }
        // 一圈的終點就是起點：接在這裡要從 0 開始，否則引擎會立刻算完一圈。
        val lapLength = if (mode == PatrolMode.PING_PONG) 2 * oneWay else oneWay
        val offset = if (lapLength - best.offset < LAP_END_EPSILON_METERS) 0.0 else best.offset
        return Result(offset, best.point, best.distance)
    }

    /** [p] 投影到線段 [a]→[b] 的位置比例（0..1）；距離只有數百公尺，用平面近似即可。 */
    private fun projectFraction(a: GeoPoint, b: GeoPoint, p: GeoPoint): Double {
        val scale = cos(Math.toRadians(a.latitude))
        val bx = (b.longitude - a.longitude) * scale
        val by = b.latitude - a.latitude
        val px = (p.longitude - a.longitude) * scale
        val py = p.latitude - a.latitude
        val lengthSquared = bx * bx + by * by
        if (lengthSquared == 0.0) return 0.0
        return ((px * bx + py * by) / lengthSquared).coerceIn(0.0, 1.0)
    }

    private fun angleBetween(a: Double, b: Double): Double {
        val diff = abs(a - b) % FULL_CIRCLE
        return if (diff > HALF_CIRCLE) FULL_CIRCLE - diff else diff
    }
}
