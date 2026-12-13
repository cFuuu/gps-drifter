package io.github.cfuuu.gpsdrifter.service

import android.content.Intent
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.simulation.RouteOptions

/** Serialises a [DriftSpec] into Intent extras and back (specs are small and simple). */
internal object DriftSpecIntent {
    private const val MODE = "spec_mode"
    private const val POINTS = "spec_points" // flat lat,lon,lat,lon...
    private const val RADIUS = "spec_radius"
    private const val SPEED = "spec_speed"
    private const val SIGMA = "spec_sigma"
    private const val PATROL = "spec_patrol"
    private const val LAPS = "spec_laps"
    private const val VARIATION = "spec_variation"
    private const val DWELL = "spec_dwell"
    private const val STOPS = "spec_stops"
    private const val WAIT = "spec_wait"
    private const val JOYSTICK_SPEED = DriftSpec.Joystick.DEFAULT_MAX_SPEED

    fun write(intent: Intent, spec: DriftSpec): Intent = when (spec) {
        is DriftSpec.Stationary -> intent.putExtra(MODE, "stationary")
            .putExtra(POINTS, flatten(listOf(spec.center))).putExtra(SIGMA, spec.sigmaMeters)
        is DriftSpec.Wander -> intent.putExtra(MODE, "wander")
            .putExtra(POINTS, flatten(listOf(spec.center)))
            .putExtra(RADIUS, spec.radiusMeters).putExtra(SPEED, spec.speedMetersPerSecond)
        is DriftSpec.Route -> intent.putExtra(MODE, "route")
            .putExtra(POINTS, flatten(spec.waypoints))
            .putExtra(PATROL, spec.mode.name).putExtra(SPEED, spec.speedMetersPerSecond)
            .putExtra(SIGMA, spec.lateralSigmaMeters)
            .let { writeOptions(it, spec.options) }
        is DriftSpec.Joystick -> intent.putExtra(MODE, "joystick")
            .putExtra(POINTS, flatten(listOf(spec.start))).putExtra(SPEED, spec.maxSpeedMetersPerSecond)
    }

    /** Returns null for missing or invalid extras. */
    fun read(intent: Intent): DriftSpec? = try {
        val points = unflatten(intent.getDoubleArrayExtra(POINTS) ?: return null)
        when (intent.getStringExtra(MODE)) {
            "stationary" -> DriftSpec.Stationary(points.single(), intent.getDoubleExtra(SIGMA, 2.5))
            "wander" -> DriftSpec.Wander(
                points.single(),
                intent.getDoubleExtra(RADIUS, 30.0),
                intent.getDoubleExtra(SPEED, 1.2)
            )
            "route" -> DriftSpec.Route(
                points,
                PatrolMode.valueOf(intent.getStringExtra(PATROL) ?: PatrolMode.LOOP.name),
                intent.getDoubleExtra(SPEED, 1.4),
                intent.getDoubleExtra(SIGMA, 1.5),
                readOptions(intent)
            )
            "joystick" -> DriftSpec.Joystick(points.single(), intent.getDoubleExtra(SPEED, JOYSTICK_SPEED))
            else -> null
        }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: NoSuchElementException) {
        null
    }

    /** 路線選項寫進 Intent；開始模擬與模擬中更新選項共用。 */
    fun writeOptions(intent: Intent, options: RouteOptions): Intent = intent
        .putExtra(LAPS, options.maxLaps)
        .putExtra(VARIATION, options.speedVariation)
        .putExtra(DWELL, options.dwellSeconds)
        .putExtra(STOPS, flatten(options.stops))
        .putExtra(WAIT, options.waitAtStops)

    /** 讀回路線選項；值不合理時丟出 [IllegalArgumentException]。 */
    fun readOptions(intent: Intent) = RouteOptions(
        maxLaps = intent.getIntExtra(LAPS, 0),
        speedVariation = intent.getDoubleExtra(VARIATION, 0.0),
        dwellSeconds = intent.getDoubleExtra(DWELL, 0.0),
        stops = unflatten(intent.getDoubleArrayExtra(STOPS) ?: DoubleArray(0)),
        waitAtStops = intent.getBooleanExtra(WAIT, false)
    )

    /** First coordinate of a spec, used for display. */
    fun anchor(spec: DriftSpec): GeoPoint = when (spec) {
        is DriftSpec.Stationary -> spec.center
        is DriftSpec.Wander -> spec.center
        is DriftSpec.Route -> spec.waypoints.first()
        is DriftSpec.Joystick -> spec.start
    }

    private fun flatten(points: List<GeoPoint>) = DoubleArray(points.size * 2) {
        if (it % 2 == 0) points[it / 2].latitude else points[it / 2].longitude
    }

    private fun unflatten(flat: DoubleArray): List<GeoPoint> {
        require(flat.size % 2 == 0) { "odd coordinate array" }
        return List(flat.size / 2) { GeoPoint(flat[it * 2], flat[it * 2 + 1]) }
    }
}
