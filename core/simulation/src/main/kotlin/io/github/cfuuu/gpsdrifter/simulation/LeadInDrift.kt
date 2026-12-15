package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random

/**
 * 先沿 [leadIn]（從目前位置到新路線的連接路）走完，再交給 [then] 繼續。
 * 連接路不到兩點或長度為 0 時直接交給 [then]。改速度時兩者一起改。
 */
class LeadInDrift(
    leadIn: List<GeoPoint>,
    val then: DriftEngine,
    speedMetersPerSecond: Double,
    random: Random = Random.Default
) : DriftEngine,
    SpeedAdjustable {
    private val path = leadIn.toList()
    private val segmentLengths = path.zipWithNext { a, b -> GeoMath.distanceMeters(a, b) }
    private val length = segmentLengths.sum()
    private var speed = speedMetersPerSecond
    private var traveled = 0.0
    private val accuracy = AccuracyModel(random)

    init {
        requireValidSpeed(speedMetersPerSecond)
    }

    /** 還在連接路上。 */
    val isLeadingIn: Boolean get() = traveled < length

    override fun setSpeed(metersPerSecond: Double) {
        requireValidSpeed(metersPerSecond)
        speed = metersPerSecond
        (then as? SpeedAdjustable)?.setSpeed(metersPerSecond)
    }

    override fun next(dtSeconds: Double): LocationSample {
        requirePositiveStep(dtSeconds)
        if (!isLeadingIn) return then.next(dtSeconds)
        traveled = (traveled + speed * dtSeconds).coerceAtMost(length)
        var index = 0
        var remaining = traveled
        while (index < segmentLengths.size - 1 && remaining > segmentLengths[index]) {
            remaining -= segmentLengths[index]
            index++
        }
        val bearing = GeoMath.bearingDegrees(path[index], path[index + 1])
        val point = GeoMath.offset(path[index], remaining.coerceAtMost(segmentLengths[index]), bearing)
        return LocationSample(point, accuracy.next(dtSeconds), bearing, speed)
    }
}

/** 引擎裡的路線引擎：本身是路線，或是連接路後面接的路線；都不是時為 null。 */
val DriftEngine.routeEngine: RoutePatrolDrift?
    get() = this as? RoutePatrolDrift ?: (this as? LeadInDrift)?.then?.routeEngine
