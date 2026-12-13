package io.github.cfuuu.gpsdrifter.ui.state

import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode

/** The ways to simulate movement. JOYSTICK means the user drives the position with a floating joystick. */
enum class DriftMode {
    /** Stay around one point; radius 0 means "hold still" (tiny jitter only). */
    AROUND,

    /** Follow several points and loop back to the first. */
    ROUTE_LOOP,

    /** Follow several points to the end, then back again. */
    ROUTE_PING_PONG,
    JOYSTICK;

    val isRoute: Boolean get() = this == ROUTE_LOOP || this == ROUTE_PING_PONG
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
        val speed = (speedKmh / 3.6).takeIf { it > 0.0 && it.isFinite() }
        return when (mode) {
            DriftMode.AROUND -> around(center, radiusMeters, speed, strength)
            DriftMode.JOYSTICK -> joystick(center, speed)
            DriftMode.ROUTE_LOOP, DriftMode.ROUTE_PING_PONG -> route(mode, roadPath ?: anchors, speed, strength)
        }
    }

    /** 選了沿道路規劃（[roadRequired]）但還沒有 [roadPath] 時，不可退回直線：可開始的路線改成 [NeedsRoad]。 */
    fun requireRoad(result: Result, roadRequired: Boolean, roadPath: List<GeoPoint>?): Result {
        val route = (result as? Result.Ok)?.spec is DriftSpec.Route
        return if (route && roadRequired && roadPath == null) NeedsRoad else result
    }

    /** 要沿道路走，但道路路線還沒規劃好（規劃中或失敗）。寫在這裡而非 [Result] 內，是為了不讓 [build] 的行號位移。 */
    data object NeedsRoad : Result

    private fun around(center: GeoPoint?, radius: Double, speed: Double?, strength: DriftStrength): Result = when {
        center == null -> Result.NeedsCenter
        radius <= 0.0 -> Result.Ok(DriftSpec.Stationary(center, strength.stationarySigmaMeters))
        speed == null -> Result.BadSpeed
        else -> Result.Ok(DriftSpec.Wander(center, radius, speed))
    }

    private fun joystick(center: GeoPoint?, speed: Double?): Result = when {
        center == null -> Result.NeedsCenter
        speed == null -> Result.BadSpeed
        else -> Result.Ok(DriftSpec.Joystick(center, speed))
    }

    private fun route(mode: DriftMode, points: List<GeoPoint>, speed: Double?, strength: DriftStrength): Result {
        val patrol = if (mode == DriftMode.ROUTE_LOOP) PatrolMode.LOOP else PatrolMode.PING_PONG
        return when {
            points.size < 2 || points.distinct().size < 2 -> Result.NeedsTwoPoints
            speed == null -> Result.BadSpeed
            else -> Result.Ok(DriftSpec.Route(points, patrol, speed, strength.lateralSigmaMeters))
        }
    }

    /** 把路線選項套到建好的路線上。停留只發生在使用者點選的點，因為沿道路規劃後路徑點會很多。 */
    fun withRouteOptions(
        result: Result,
        options: io.github.cfuuu.gpsdrifter.simulation.RouteOptions,
        anchors: List<GeoPoint>
    ): Result {
        val spec = (result as? Result.Ok)?.spec as? DriftSpec.Route ?: return result
        return Result.Ok(spec.copy(options = options.copy(stops = options.stops.ifEmpty { anchors })))
    }
}
