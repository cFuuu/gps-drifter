package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.SpecBuilder
import io.github.cfuuu.gpsdrifter.ui.state.SpecBuilder.Result
import org.junit.Assert.assertEquals
import org.junit.Test

class SpecBuilderTest {
    private val a = GeoPoint(25.0, 121.5)
    private val b = GeoPoint(25.1, 121.6)

    private fun build(
        mode: DriftMode,
        center: GeoPoint? = a,
        radius: Double = 30.0,
        anchors: List<GeoPoint> = emptyList(),
        road: List<GeoPoint>? = null,
        speed: Double = 1.4,
        strength: DriftStrength = DriftStrength.NORMAL,
    ) = SpecBuilder.build(mode, center, radius, anchors, road, speed, PatrolMode.LOOP, strength)

    @Test
    fun stationaryUsesStrengthSigma() {
        assertEquals(Result.Ok(DriftSpec.Stationary(a, 4.5)), build(DriftMode.STATIONARY, strength = DriftStrength.HIGH))
        assertEquals(Result.Ok(DriftSpec.Stationary(a, 0.0)), build(DriftMode.STATIONARY, strength = DriftStrength.OFF))
    }

    @Test
    fun centerModesNeedACenter() {
        assertEquals(Result.NeedsCenter, build(DriftMode.STATIONARY, center = null))
        assertEquals(Result.NeedsCenter, build(DriftMode.WANDER, center = null))
    }

    @Test
    fun wanderValidatesRadiusAndSpeed() {
        assertEquals(Result.BadSpeed, build(DriftMode.WANDER, radius = 0.0))
        assertEquals(Result.BadSpeed, build(DriftMode.WANDER, speed = 0.0))
        assertEquals(Result.Ok(DriftSpec.Wander(a, 30.0, 1.4)), build(DriftMode.WANDER))
    }

    @Test
    fun routePrefersRoadPathAndNeedsTwoDistinctPoints() {
        assertEquals(Result.NeedsTwoPoints, build(DriftMode.ROUTE, anchors = listOf(a)))
        assertEquals(Result.NeedsTwoPoints, build(DriftMode.ROUTE, anchors = listOf(a, a)))
        val road = listOf(a, GeoPoint(25.05, 121.55), b)
        val result = build(DriftMode.ROUTE, anchors = listOf(a, b), road = road) as Result.Ok
        val spec = result.spec as DriftSpec.Route
        assertEquals(road, spec.waypoints)
        assertEquals(1.5, spec.lateralSigmaMeters, 0.0)
    }
}
