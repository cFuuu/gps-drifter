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
        speedKmh: Double = 5.0,
        strength: DriftStrength = DriftStrength.NORMAL,
    ) = SpecBuilder.build(mode, center, radius, anchors, road, speedKmh, strength)

    @Test
    fun zeroRadiusHoldsStillUsingStrengthSigma() {
        assertEquals(Result.Ok(DriftSpec.Stationary(a, 4.5)), build(DriftMode.AROUND, radius = 0.0, strength = DriftStrength.HIGH))
        assertEquals(Result.Ok(DriftSpec.Stationary(a, 0.0)), build(DriftMode.AROUND, radius = 0.0, strength = DriftStrength.OFF))
    }

    @Test
    fun zeroRadiusIgnoresSpeed() {
        assertEquals(Result.Ok(DriftSpec.Stationary(a, 2.5)), build(DriftMode.AROUND, radius = 0.0, speedKmh = 0.0))
    }

    @Test
    fun aroundNeedsACenter() = assertEquals(Result.NeedsCenter, build(DriftMode.AROUND, center = null))

    @Test
    fun positiveRadiusWandersAndConvertsKmhToMetersPerSecond() {
        val result = build(DriftMode.AROUND, speedKmh = 3.6) as Result.Ok
        assertEquals(DriftSpec.Wander(a, 30.0, 1.0), result.spec)
        assertEquals(Result.BadSpeed, build(DriftMode.AROUND, speedKmh = 0.0))
    }

    @Test
    fun routeNeedsTwoDistinctPointsAndPrefersRoadPath() {
        assertEquals(Result.NeedsTwoPoints, build(DriftMode.ROUTE_LOOP, anchors = listOf(a)))
        assertEquals(Result.NeedsTwoPoints, build(DriftMode.ROUTE_LOOP, anchors = listOf(a, a)))
        val road = listOf(a, GeoPoint(25.05, 121.55), b)
        val spec = (build(DriftMode.ROUTE_LOOP, anchors = listOf(a, b), road = road) as Result.Ok).spec as DriftSpec.Route
        assertEquals(road, spec.waypoints)
        assertEquals(1.5, spec.lateralSigmaMeters, 0.0)
    }

    @Test
    fun routeModeSelectsPatrolStyle() {
        fun patrol(mode: DriftMode) = ((build(mode, anchors = listOf(a, b)) as Result.Ok).spec as DriftSpec.Route).mode
        assertEquals(PatrolMode.LOOP, patrol(DriftMode.ROUTE_LOOP))
        assertEquals(PatrolMode.PING_PONG, patrol(DriftMode.ROUTE_PING_PONG))
    }
}
