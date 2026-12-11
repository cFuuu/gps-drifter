package io.github.cfuuu.gpsdrifter.ui.home

import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.simulation.parseWaypointsOrNull

enum class DriftMode { STATIONARY, WANDER, ROUTE }

/** Raw text from the form, turned into a [DriftSpec] or a specific error. */
data class DriftForm(
    val mode: DriftMode = DriftMode.STATIONARY,
    val latitude: String = "25.0330",
    val longitude: String = "121.5654",
    val radius: String = "30",
    val speed: String = "1.2",
    val waypoints: String = "25.0330,121.5654\n25.0340,121.5654\n25.0340,121.5664\n25.0330,121.5664",
    val patrol: PatrolMode = PatrolMode.LOOP,
) {
    sealed interface Result {
        data class Ok(val spec: DriftSpec) : Result
        data object BadCoordinates : Result
        data object BadWaypoints : Result
        data object BadNumber : Result
    }

    fun toSpec(): Result {
        val positiveSpeed = speed.trim().toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
        return when (mode) {
            DriftMode.STATIONARY -> GeoPoint.parseOrNull(latitude, longitude)
                ?.let { Result.Ok(DriftSpec.Stationary(it)) } ?: Result.BadCoordinates
            DriftMode.WANDER -> {
                val center = GeoPoint.parseOrNull(latitude, longitude) ?: return Result.BadCoordinates
                val r = radius.trim().toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
                if (r == null || positiveSpeed == null) Result.BadNumber
                else Result.Ok(DriftSpec.Wander(center, r, positiveSpeed))
            }
            DriftMode.ROUTE -> {
                val points = parseWaypointsOrNull(waypoints)?.takeIf { it.size >= 2 } ?: return Result.BadWaypoints
                if (positiveSpeed == null) Result.BadNumber
                else Result.Ok(DriftSpec.Route(points, patrol, positiveSpeed))
            }
        }
    }
}
