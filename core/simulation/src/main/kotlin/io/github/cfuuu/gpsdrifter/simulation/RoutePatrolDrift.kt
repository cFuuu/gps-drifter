package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random

/** How a [RoutePatrolDrift] behaves at the end of its route. */
enum class PatrolMode {
    /** Treat the route as a closed ring: last waypoint connects back to the first. */
    LOOP,

    /** Walk to the end, then turn around and walk back, repeatedly. */
    PING_PONG,
}

/**
 * Walks along [waypoints] at roughly [speedMetersPerSecond], with a little sideways wobble
 * ([lateralSigmaMeters]) so the track is not a perfectly straight line.
 */
class RoutePatrolDrift(
    waypoints: List<GeoPoint>,
    private val mode: PatrolMode = PatrolMode.LOOP,
    speedMetersPerSecond: Double = 1.4,
    lateralSigmaMeters: Double = 1.5,
    random: Random = Random.Default,
) : DriftEngine {
    private val path: List<GeoPoint> = when (mode) {
        PatrolMode.LOOP -> waypoints + waypoints.first()
        PatrolMode.PING_PONG -> waypoints.toList()
    }
    private val segmentLengths: DoubleArray
    private val routeLength: Double

    init {
        require(waypoints.size >= 2) { "need at least 2 waypoints" }
        require(speedMetersPerSecond > 0.0) { "speedMetersPerSecond must be positive" }
        require(lateralSigmaMeters >= 0.0) { "lateralSigmaMeters must be >= 0" }
        segmentLengths = DoubleArray(path.size - 1) { GeoMath.distanceMeters(path[it], path[it + 1]) }
        routeLength = segmentLengths.sum()
        require(routeLength > 0.0) { "route has zero length" }
    }

    private val speedNoise = MeanRevertingNoise(random, speedMetersPerSecond, speedMetersPerSecond * 0.15, 15.0)
    private val lateral = MeanRevertingNoise(random, 0.0, lateralSigmaMeters, 10.0)
    private val accuracy = AccuracyModel(random)
    private var traveled = 0.0

    override fun next(dtSeconds: Double): LocationSample {
        requirePositiveStep(dtSeconds)
        val speed = speedNoise.step(dtSeconds).coerceAtLeast(0.1)
        traveled += speed * dtSeconds

        val reversed: Boolean
        val s: Double
        when (mode) {
            PatrolMode.LOOP -> {
                reversed = false
                s = traveled % routeLength
            }
            PatrolMode.PING_PONG -> {
                val u = traveled % (2 * routeLength)
                reversed = u > routeLength
                s = if (reversed) 2 * routeLength - u else u
            }
        }

        var index = 0
        var remaining = s
        while (index < segmentLengths.size - 1 && remaining > segmentLengths[index]) {
            remaining -= segmentLengths[index]
            index++
        }
        val from = path[index]
        val to = path[index + 1]
        val forwardBearing = GeoMath.bearingDegrees(from, to)
        val onRoute = GeoMath.offset(from, remaining.coerceAtMost(segmentLengths[index]), forwardBearing)

        val wobble = lateral.step(dtSeconds)
        val side = (forwardBearing + 90.0) % 360.0
        val point = if (wobble >= 0) GeoMath.offset(onRoute, wobble, side) else GeoMath.offset(onRoute, -wobble, (side + 180.0) % 360.0)

        val travelBearing = if (reversed) (forwardBearing + 180.0) % 360.0 else forwardBearing
        return LocationSample(point, accuracy.next(dtSeconds), travelBearing, speed)
    }
}
