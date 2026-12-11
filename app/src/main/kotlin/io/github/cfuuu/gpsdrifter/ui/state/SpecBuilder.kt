package io.github.cfuuu.gpsdrifter.ui.state

import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode

/** The three ways to simulate movement. */
enum class DriftMode {
    /** Stay around one point; radius 0 means "hold still" (tiny jitter only). */
    AROUND,

    /** Follow several points and loop back to the first. */
    ROUTE_LOOP,

    /** Follow several points to the end, then back again. */
    ROUTE_PING_PONG,
    ;

    val isRoute: Boolean get() = this != AROUND
}

/** Turns what the user set on the map into a [DriftSpec], or says what is still missing. */
object SpecBuilder {
    sealed interface Result {
        data class Ok(val spec: DriftSpec) : Result
        data object NeedsCenter : Result
        data object NeedsTwoPoints : Result
        data object BadSpeed : Result
    }

    fun build(
        mode: DriftMode,
        center: GeoPoint?,
        radiusMeters: Double,
        anchors: List<GeoPoint>,
        roadPath: List<GeoPoint>?,
        speedKmh: Double,
        strength: DriftStrength,
    ): Result {
        val speed = speedKmh / 3.6
        val speedOk = speed > 0.0 && speed.isFinite()
        return when (mode) {
            DriftMode.AROUND -> when {
                center == null -> Result.NeedsCenter
                radiusMeters <= 0.0 -> Result.Ok(DriftSpec.Stationary(center, strength.stationarySigmaMeters))
                !speedOk -> Result.BadSpeed
                else -> Result.Ok(DriftSpec.Wander(center, radiusMeters, speed))
            }
            DriftMode.ROUTE_LOOP, DriftMode.ROUTE_PING_PONG -> {
                val points = roadPath ?: anchors
                val patrol = if (mode == DriftMode.ROUTE_LOOP) PatrolMode.LOOP else PatrolMode.PING_PONG
                when {
                    points.size < 2 || points.distinct().size < 2 -> Result.NeedsTwoPoints
                    !speedOk -> Result.BadSpeed
                    else -> Result.Ok(DriftSpec.Route(points, patrol, speed, strength.lateralSigmaMeters))
                }
            }
        }
    }
}
