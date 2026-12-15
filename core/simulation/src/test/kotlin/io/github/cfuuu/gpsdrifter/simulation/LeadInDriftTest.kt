package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LeadInDriftTest {
    private val a = GeoPoint(25.0330, 121.5654)
    private val b = GeoMath.offset(a, 200.0, 90.0)
    private val here = GeoMath.offset(a, 50.0, 180.0)

    private fun route() = RoutePatrolDrift(listOf(a, b), PatrolMode.PING_PONG, 10.0, 0.0, Random(1))

    @Test
    fun walksTheLeadInThenFollowsTheRoute() {
        val route = route()
        val engine = LeadInDrift(listOf(here, a), route, 10.0, Random(2))
        val lead = List(4) { engine.next(1.0) }
        // 往北走向 a，每秒 10 m。
        assertTrue(lead.all { it.bearingDegrees < 1.0 || it.bearingDegrees > 359.0 })
        assertEquals(40.0, GeoMath.distanceMeters(here, lead.last().point), 0.5)
        engine.next(1.0)
        assertFalse(engine.isLeadingIn)
        // 之後交給路線，往東走。
        val onRoute = engine.next(1.0)
        assertTrue("bearing=${onRoute.bearingDegrees}", onRoute.bearingDegrees in 80.0..100.0)
    }

    @Test
    fun emptyLeadInGoesStraightToTheRoute() {
        val engine = LeadInDrift(listOf(here), route(), 10.0)
        assertFalse(engine.isLeadingIn)
        val sample = engine.next(1.0)
        assertTrue(GeoMath.distanceMeters(sample.point, a) < 20.0)
    }

    @Test
    fun speedChangeReachesTheRouteToo() {
        val route = route()
        val engine = LeadInDrift(listOf(here, a), route, 10.0)
        engine.setSpeed(2.0)
        assertEquals(2.0, engine.next(1.0).speedMetersPerSecond, 0.0)
        repeat(30) { engine.next(1.0) }
        val speeds = List(20) { engine.next(1.0).speedMetersPerSecond }
        assertTrue("avg=${speeds.average()}", speeds.average() < 4.0)
    }

    @Test
    fun swappingTheEngineWhilePausedKeepsThePause() {
        val pausable = PausableDrift(route(), holdSigmaMeters = 0.0, random = Random(3))
        repeat(5) { pausable.next(1.0) }
        pausable.pause()
        val held = pausable.next(1.0).point
        // 暫停中仍記得停下前往東走。
        assertEquals(90.0, pausable.movingBearingDegrees, 5.0)
        pausable.moving = LeadInDrift(listOf(held, here), route(), 10.0)
        assertTrue(pausable.isPaused)
        assertTrue(GeoMath.distanceMeters(pausable.next(1.0).point, held) < 1.0)
        pausable.resume()
        // 停在 a 東方約 50 m，here 在 a 南方 50 m：繼續後先沿連接路往西南走。
        val bearing = pausable.next(1.0).bearingDegrees
        assertTrue("bearing=$bearing", bearing in 215.0..235.0)
    }

    @Test
    fun routeEngineLooksThroughTheLeadIn() {
        val route = route()
        assertSame(route, route.routeEngine)
        assertSame(route, LeadInDrift(listOf(here, a), route, 10.0).routeEngine)
        assertNull(StationaryDrift(a).routeEngine)
    }
}
