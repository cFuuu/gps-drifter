package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random

/** A user-facing description of how the location should behave; turns into a [DriftEngine]. */
sealed interface DriftSpec {
    fun createEngine(random: Random = Random.Default): DriftEngine

    /** Sits at [center] with tiny natural jitter (about [sigmaMeters]). */
    data class Stationary(val center: GeoPoint, val sigmaMeters: Double = 2.5) : DriftSpec {
        override fun createEngine(random: Random): DriftEngine = StationaryDrift(center, sigmaMeters, random = random)
    }

    /** Wanders at walking pace within [radiusMeters] of [center]. */
    data class Wander(
        val center: GeoPoint,
        val radiusMeters: Double,
        val speedMetersPerSecond: Double = 1.2,
    ) : DriftSpec {
        override fun createEngine(random: Random): DriftEngine =
            RandomWalkDrift(center, radiusMeters, speedMetersPerSecond, random = random)
    }

    /** Follows [waypoints] in a loop or back and forth. */
    data class Route(
        val waypoints: List<GeoPoint>,
        val mode: PatrolMode = PatrolMode.LOOP,
        val speedMetersPerSecond: Double = 1.4,
        val lateralSigmaMeters: Double = 1.5,
        val options: RouteOptions = RouteOptions()
    ) : DriftSpec {
        override fun createEngine(random: Random): DriftEngine =
            RoutePatrolDrift(waypoints, mode, speedMetersPerSecond, lateralSigmaMeters, random, options)
    }

    /** 由懸浮搖桿即時控制：從 [start] 出發，搖桿推到底時的速度是 [maxSpeedMetersPerSecond]。 */
    data class Joystick(val start: GeoPoint, val maxSpeedMetersPerSecond: Double = DEFAULT_MAX_SPEED) : DriftSpec {
        override fun createEngine(random: Random): DriftEngine = JoystickDrift(start, maxSpeedMetersPerSecond, random)

        companion object {
            /** 搖桿推到底時的預設速度（約 29 km/h）。 */
            const val DEFAULT_MAX_SPEED = 8.0
        }
    }
}
