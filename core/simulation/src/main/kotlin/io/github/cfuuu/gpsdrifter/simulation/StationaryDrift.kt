package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Stays around [center], wandering a few meters like a phone sitting still: position is a
 * mean-reverting random process with standard deviation [sigmaMeters] per axis.
 */
class StationaryDrift(
    private val center: GeoPoint,
    sigmaMeters: Double = 2.5,
    reversionSeconds: Double = 60.0,
    random: Random = Random.Default,
) : DriftEngine {
    private val east = MeanRevertingNoise(random, 0.0, sigmaMeters, reversionSeconds)
    private val north = MeanRevertingNoise(random, 0.0, sigmaMeters, reversionSeconds)
    private val accuracy = AccuracyModel(random)
    private var bearing = random.nextDouble(0.0, 360.0)

    init {
        require(sigmaMeters >= 0.0) { "sigmaMeters must be >= 0" }
    }

    private var lastEast = east.value
    private var lastNorth = north.value

    override fun next(dtSeconds: Double): LocationSample {
        requirePositiveStep(dtSeconds)
        val e = east.step(dtSeconds)
        val n = north.step(dtSeconds)
        val dE = e - lastEast
        val dN = n - lastNorth
        lastEast = e
        lastNorth = n
        val distance = hypot(dE, dN)
        val speed = distance / dtSeconds
        if (speed > BEARING_MIN_SPEED) {
            bearing = (Math.toDegrees(atan2(dE, dN)) + 360.0) % 360.0
        }
        return LocationSample(
            point = metersToPoint(center, e, n),
            accuracyMeters = accuracy.next(dtSeconds),
            bearingDegrees = bearing,
            speedMetersPerSecond = speed,
        )
    }

    private companion object {
        /** Below this speed the direction of motion is noise, so the previous bearing is kept. */
        const val BEARING_MIN_SPEED = 0.2
    }
}

/** Converts a local east/north offset in meters to a coordinate. */
internal fun metersToPoint(origin: GeoPoint, east: Double, north: Double): GeoPoint {
    val distance = hypot(east, north)
    if (distance == 0.0) return origin
    return GeoMath.offset(origin, distance, (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0)
}
