package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 抵達路徑點：記錄抵達與第幾點、等待繼續、只通知時不停。 */
class ArrivalTest {
    private val a = GeoPoint(25.0330, 121.5654)
    private val b = GeoMath.offset(a, 100.0, 90.0)
    private val c = GeoMath.offset(b, 100.0, 0.0)

    private fun route(options: RouteOptions, mode: PatrolMode = PatrolMode.LOOP) =
        RoutePatrolDrift(listOf(a, b, c), mode, 10.0, 0.0, Random(1), options)

    /** 一直走到 [arrivals] 增加為止，回傳花了幾步。 */
    private fun RoutePatrolDrift.runUntilArrival(limit: Int = 1_000): Int {
        val before = arrivals
        var steps = 0
        while (arrivals == before && steps < limit) {
            next(1.0)
            steps++
        }
        return steps
    }

    @Test
    fun arrivalsCountInOrderAndLoopBackToFirst() {
        val engine = route(RouteOptions())
        val order = List(4) {
            engine.runUntilArrival()
            engine.lastArrivedIndex
        }
        assertEquals(listOf(1, 2, 0, 1), order)
        assertFalse(engine.isWaiting)
    }

    @Test
    fun notifyOnlyDoesNotStop() {
        val engine = route(RouteOptions())
        engine.runUntilArrival()
        assertTrue(engine.next(1.0).speedMetersPerSecond > 0.0)
    }

    @Test
    fun waitHoldsUntilContinue() {
        val engine = route(RouteOptions(waitAtStops = true))
        engine.runUntilArrival()
        assertTrue(engine.isWaiting)
        val held = engine.next(1.0)
        repeat(120) {
            val sample = engine.next(1.0)
            assertEquals(0.0, sample.speedMetersPerSecond, 0.0)
            assertTrue(GeoMath.distanceMeters(held.point, sample.point) < 5.0)
        }
        engine.continueFromStop()
        assertFalse(engine.isWaiting)
        assertTrue(engine.next(1.0).speedMetersPerSecond > 0.0)
        engine.runUntilArrival()
        assertEquals(2, engine.lastArrivedIndex)
    }

    @Test
    fun waitIgnoresDwellSeconds() {
        val engine = route(RouteOptions(waitAtStops = true, dwellSeconds = 5.0))
        engine.runUntilArrival()
        repeat(30) { engine.next(1.0) }
        assertTrue(engine.isWaiting)
    }

    @Test
    fun pingPongArrivesAtEndOnceThenComesBack() {
        val engine = route(RouteOptions(), PatrolMode.PING_PONG)
        val order = List(4) {
            engine.runUntilArrival()
            engine.lastArrivedIndex
        }
        assertEquals(listOf(1, 2, 1, 0), order)
    }
}
