package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteJoinTest {
    private val a = GeoPoint(25.0330, 121.5654)
    private val b = GeoMath.offset(a, 200.0, 90.0)
    private val c = GeoMath.offset(b, 200.0, 0.0)

    @Test
    fun pointOnTheRouteJoinsAtItsOwnOffset() {
        val on = GeoMath.offset(a, 120.0, 90.0)
        val join = RouteJoin.find(listOf(a, b, c), PatrolMode.LOOP, on)
        assertEquals(120.0, join.offsetMeters, 0.5)
        assertTrue(join.distanceMeters < 0.5)
    }

    @Test
    fun offRoutePointProjectsOntoTheNearestSegment() {
        // b 往北 100 m 再往東 30 m：最近的是第 2 段 b→c 的中點。
        val off = GeoMath.offset(GeoMath.offset(b, 100.0, 0.0), 30.0, 90.0)
        val join = RouteJoin.find(listOf(a, b, c), PatrolMode.LOOP, off)
        assertEquals(300.0, join.offsetMeters, 1.0)
        assertEquals(30.0, join.distanceMeters, 1.0)
    }

    @Test
    fun pingPongPicksOutboundOrInboundByHeading() {
        val on = GeoMath.offset(a, 50.0, 90.0)
        val out = RouteJoin.find(listOf(a, b), PatrolMode.PING_PONG, on, bearingDegrees = 90.0)
        val back = RouteJoin.find(listOf(a, b), PatrolMode.PING_PONG, on, bearingDegrees = 270.0)
        assertEquals(50.0, out.offsetMeters, 0.5)
        assertEquals(350.0, back.offsetMeters, 0.5)
    }

    @Test
    fun loopJoinsOnTheClosingLegToo() {
        // 循環會用直線從 c 接回 a；這段中點附近的點要接在這段上。
        val mid = GeoMath.offset(c, GeoMath.distanceMeters(c, a) / 2, GeoMath.bearingDegrees(c, a))
        val join = RouteJoin.find(listOf(a, b, c), PatrolMode.LOOP, mid)
        val expected = 400.0 + GeoMath.distanceMeters(c, a) / 2
        assertEquals(expected, join.offsetMeters, 1.0)
    }

    @Test
    fun joiningAtTheStartIsTheStartNotTheEndOfTheLap() {
        // 在起點外側、沿最後一段的方向前進：最後一段的終點與第一段的起點是同一點，要接在 0 而不是跑完一圈。
        val closing = GeoMath.bearingDegrees(c, a)
        val beyond = GeoMath.offset(a, 10.0, closing)
        val join = RouteJoin.find(listOf(a, b, c), PatrolMode.LOOP, beyond, bearingDegrees = closing)
        assertEquals(0.0, join.offsetMeters, 0.0)
        assertEquals(10.0, join.distanceMeters, 0.5)
    }

    @Test
    fun pingPongJoiningAtTheStartOnTheWayBackIsTheStart() {
        val behind = GeoMath.offset(a, 10.0, 270.0)
        val join = RouteJoin.find(listOf(a, b), PatrolMode.PING_PONG, behind, bearingDegrees = 270.0)
        assertEquals(0.0, join.offsetMeters, 0.0)
    }

    @Test
    fun resumedEngineStartsAtTheJoinAndKeepsLaps() {
        val on = GeoMath.offset(a, 120.0, 90.0)
        val join = RouteJoin.find(listOf(a, b, c), PatrolMode.LOOP, on)
        val options = RouteOptions(resume = RouteResume(lapsCompleted = 2, offsetMeters = join.offsetMeters))
        val engine = RoutePatrolDrift(listOf(a, b, c), PatrolMode.LOOP, 10.0, 0.0, Random(1), options)
        val first = engine.next(0.1)
        assertTrue(GeoMath.distanceMeters(first.point, on) < 3.0)
        assertEquals(2, engine.lapsCompleted)
        while (engine.lapsCompleted == 2) engine.next(1.0)
        assertEquals(3, engine.lapsCompleted)
    }

    @Test
    fun resumedLapsCountTowardsTheLimit() {
        val options = RouteOptions(maxLaps = 3, resume = RouteResume(lapsCompleted = 2, offsetMeters = 300.0))
        val engine = RoutePatrolDrift(listOf(a, b, c), PatrolMode.LOOP, 10.0, 0.0, Random(2), options)
        assertFalse(engine.isFinished)
        var steps = 0
        while (!engine.isFinished && steps < 1_000) {
            engine.next(1.0)
            steps++
        }
        // 一圈約 683 m，從 300 m 處開始只剩約 383 m。
        assertTrue("steps=$steps", steps in 25..60)
        assertEquals(3, engine.lapsCompleted)
    }
}
