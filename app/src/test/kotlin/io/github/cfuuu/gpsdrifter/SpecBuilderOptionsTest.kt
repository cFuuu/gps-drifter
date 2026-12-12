package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.RouteOptions
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.SpecBuilder
import io.github.cfuuu.gpsdrifter.ui.state.SpecBuilder.Result
import org.junit.Assert.assertEquals
import org.junit.Test

class SpecBuilderOptionsTest {
    private val a = GeoPoint(25.0, 121.5)
    private val b = GeoPoint(25.1, 121.6)
    private val mid = GeoPoint(25.05, 121.55)

    private fun route(road: List<GeoPoint>?, options: RouteOptions): DriftSpec.Route {
        val built = SpecBuilder.build(DriftMode.ROUTE_LOOP, null, 0.0, listOf(a, b), road, 5.0, DriftStrength.NORMAL)
        val result = SpecBuilder.withRouteOptions(built, options, listOf(a, b))
        return (result as Result.Ok).spec as DriftSpec.Route
    }

    @Test
    fun optionsArePassedToTheRoute() {
        val spec = route(null, RouteOptions(maxLaps = 3, speedVariation = 0.2, dwellSeconds = 10.0))
        assertEquals(3, spec.options.maxLaps)
        assertEquals(0.2, spec.options.speedVariation, 0.0)
        assertEquals(10.0, spec.options.dwellSeconds, 0.0)
    }

    @Test
    fun dwellStopsAreTheClickedPointsNotTheRoadVertices() {
        val spec = route(listOf(a, mid, b), RouteOptions(dwellSeconds = 5.0))
        assertEquals(listOf(a, mid, b), spec.waypoints)
        assertEquals(listOf(a, b), spec.options.stops)
    }

    @Test
    fun defaultOptionsKeepTheOldBehaviour() {
        val spec = route(null, RouteOptions())
        assertEquals(0, spec.options.maxLaps)
        assertEquals(0.0, spec.options.dwellSeconds, 0.0)
    }
}
