package io.github.cfuuu.gpsdrifter.ui.state

import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode

enum class DriftMode { STATIONARY, WANDER, ROUTE }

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
        speedMetersPerSecond: Double,
        patrol: PatrolMode,
        strength: DriftStrength,
    ): Result {
        val speedOk = speedMetersPerSecond > 0.0 && speedMetersPerSecond.isFinite()
        return when (mode) {
            DriftMode.STATIONARY ->
                center?.let { Result.Ok(DriftSpec.Stationary(it, strength.stationarySigmaMeters)) } ?: Result.NeedsCenter
            DriftMode.WANDER -> when {
                center == null -> Result.NeedsCenter
                !speedOk || radiusMeters <= 0.0 -> Result.BadSpeed
                else -> Result.Ok(DriftSpec.Wander(center, radiusMeters, speedMetersPerSecond))
            }
            DriftMode.ROUTE -> {
                val points = roadPath ?: anchors
                when {
                    points.size < 2 || points.distinct().size < 2 -> Result.NeedsTwoPoints
                    !speedOk -> Result.BadSpeed
                    else -> Result.Ok(DriftSpec.Route(points, patrol, speedMetersPerSecond, strength.lateralSigmaMeters))
                }
            }
        }
    }
}
