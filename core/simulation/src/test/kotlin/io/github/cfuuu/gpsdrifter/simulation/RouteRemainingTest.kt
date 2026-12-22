package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 本圈剩餘距離與預估剩餘時間。 */
class RouteRemainingTest {
    private val a = GeoPoint(25.0330, 121.5654)
    private val b = GeoMath.offset(a, 200.0, 90.0)
    private val c = GeoMath.offset(b, 200.0, 0.0)

    private fun route(options: RouteOptions, mode: PatrolMode = PatrolMode.LOOP) =
        RoutePatrolDrift(listOf(a, b, c), mode, 10.0, 0.0, Random(1), options)

    @Test
    fun startsWithTheWholeRouteLeft() {
        val engine = route(RouteOptions(maxLaps = 3))
        assertEquals(engine.lapLengthMeters, engine.lapMetersLeft, 0.01)
        assertEquals(3 * engine.lapLengthMeters / 10.0, engine.secondsLeft!!, 0.1)
    }

    @Test
    fun countsEveryDwellExceptStartAndFinish() {
        // 循環 2 圈：每圈停第 2、3 點，中間回到起點再停一次；開始與結束的起點不算。
        val loop = route(RouteOptions(maxLaps = 2, dwellSeconds = 7.0))
        assertEquals(2 * loop.lapLengthMeters / 10.0 + 5 * 7.0, loop.secondsLeft!!, 0.1)
        // 來回 1 圈：去程第 2、3 點，回程第 2 點。
        val pingPong = route(RouteOptions(maxLaps = 1, dwellSeconds = 7.0), PatrolMode.PING_PONG)
        assertEquals(pingPong.lapLengthMeters / 10.0 + 3 * 7.0, pingPong.secondsLeft!!, 0.1)
    }

    @Test
    fun estimateMatchesTheActualRun() {
        val engine = route(RouteOptions(maxLaps = 2, dwellSeconds = 7.0))
        repeat(40) { engine.next(1.0) }
        val estimate = engine.secondsLeft!!
        var seconds = 0
        while (!engine.isFinished && seconds < 2_000) {
            engine.next(1.0)
            seconds++
        }
        assertTrue("estimate=$estimate actual=$seconds", kotlin.math.abs(estimate - seconds) < seconds * 0.2)
        assertEquals(0.0, engine.secondsLeft!!, 0.0)
        assertEquals(0.0, engine.lapMetersLeft, 0.0)
    }

    @Test
    fun noEstimateWhenTheEndIsUnknown() {
        assertNull(route(RouteOptions(maxLaps = 0)).secondsLeft)
        assertNull(route(RouteOptions(maxLaps = 2, waitAtStops = true)).secondsLeft)
        val returning = route(RouteOptions(maxLaps = 2))
        repeat(15) { returning.next(1.0) }
        returning.isReturning = true
        assertNull(returning.secondsLeft)
        returning.isReturning = false
        assertNotNull(returning.secondsLeft)
    }

    @Test
    fun followsSpeedChanges() {
        val engine = route(RouteOptions(maxLaps = 1))
        engine.setSpeed(20.0)
        assertEquals(engine.lapLengthMeters / 20.0, engine.secondsLeft!!, 0.1)
    }
}
