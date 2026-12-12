package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Wanders at walking pace inside a circle of [radiusMeters] around [center]. Heading turns
 * gradually, and the walker is steered back toward the middle near the edge, never leaving it.
 */
class RandomWalkDrift(
    private val center: GeoPoint,
    private val radiusMeters: Double,
    averageSpeedMetersPerSecond: Double = 1.2,
    private val turnRateDegreesPerRootSecond: Double = 25.0,
    private val random: Random = Random.Default,
) : DriftEngine,
    SpeedAdjustable {
    init {
        require(radiusMeters > 0.0 && radiusMeters.isFinite()) { "radiusMeters must be positive" }
        require(averageSpeedMetersPerSecond > 0.0) { "averageSpeedMetersPerSecond must be positive" }
    }

    private val speedNoise = MeanRevertingNoise(
        random,
        averageSpeedMetersPerSecond,
        averageSpeedMetersPerSecond * SPEED_SPREAD,
        SPEED_TAU
    )

    override fun setSpeed(metersPerSecond: Double) {
        requireValidSpeed(metersPerSecond)
        speedNoise.retarget(metersPerSecond, metersPerSecond * SPEED_SPREAD)
    }
    private val accuracy = AccuracyModel(random)
    private var east = 0.0
    private var north = 0.0
    private var heading = random.nextDouble(0.0, 360.0)

    override fun next(dtSeconds: Double): LocationSample {
        requirePositiveStep(dtSeconds)
        val speed = speedNoise.step(dtSeconds).coerceAtLeast(0.1)
        heading += turnRateDegreesPerRootSecond * sqrt(dtSeconds) * random.nextGaussian()

        val distFromCenter = hypot(east, north)
        if (distFromCenter > radiusMeters * EDGE_FRACTION) {
            val toCenter = Math.toDegrees(atan2(-east, -north))
            heading += normalizeSigned(toCenter - heading) * EDGE_STEERING.coerceAtMost(1.0)
        }
        heading = (heading % 360.0 + 360.0) % 360.0

        val rad = Math.toRadians(heading)
        east += sin(rad) * speed * dtSeconds
        north += cos(rad) * speed * dtSeconds
        val after = hypot(east, north)
        if (after > radiusMeters) { // hard clamp: step was larger than the margin
            east *= radiusMeters / after
            north *= radiusMeters / after
        }
        return LocationSample(metersToPoint(center, east, north), accuracy.next(dtSeconds), heading, speed)
    }

    private companion object {
        const val EDGE_FRACTION = 0.8
        const val EDGE_STEERING = 0.3
        const val SPEED_SPREAD = 0.25
        const val SPEED_TAU = 20.0

        /** Maps an angle difference into (-180, 180]. */
        fun normalizeSigned(degrees: Double): Double {
            val d = ((degrees % 360.0) + 360.0) % 360.0
            return if (d > 180.0) d - 360.0 else d
        }
    }
}
