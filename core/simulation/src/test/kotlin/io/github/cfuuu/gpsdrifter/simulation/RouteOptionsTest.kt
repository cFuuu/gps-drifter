package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteOptionsTest {
    private val a = GeoPoint(25.0330, 121.5654)
    private val b = GeoMath.offset(a, 100.0, 90.0)
    private val c = GeoMath.offset(b, 100.0, 0.0)

    @Test
    fun finishesAfterConfiguredLapsAndHoldsAtTheEnd() {
        val engine = RoutePatrolDrift(listOf(a, b, c), PatrolMode.LOOP, 10.0, 0.0, Random(1), RouteOptions(maxLaps = 2))
        var steps = 0
        while (!engine.isFinished && steps < 10_000) {
            engine.next(1.0)
            steps++
        }
        assertTrue(engine.isFinished)
        assertEquals(2, engine.lapsCompleted)
        // 一圈約 341 m、每秒 10 m，兩圈約 68 秒左右（速度有浮動，給寬鬆範圍）。
        assertTrue("steps=$steps", steps in 50..90)
        val end = engine.next(1.0)
        assertEquals(0.0, end.speedMetersPerSecond, 0.0)
    }

    @Test
    fun unlimitedLapsNeverFinish() {
        val engine = RoutePatrolDrift(listOf(a, b), PatrolMode.PING_PONG, 20.0, 0.0, Random(2))
        repeat(2_000) { engine.next(1.0) }
        assertFalse(engine.isFinished)
        assertTrue(engine.lapsCompleted >= 1)
    }

    @Test
    fun speedStaysInsideConfiguredRange() {
        val options = RouteOptions(speedVariation = 0.3)
        val engine = RoutePatrolDrift(listOf(a, b), PatrolMode.PING_PONG, 10.0, 0.0, Random(3), options)
        val speeds = List(3_000) { engine.next(1.0).speedMetersPerSecond }
        assertTrue("min=${speeds.min()}", speeds.min() >= 7.0 - 1e-9)
        assertTrue("max=${speeds.max()}", speeds.max() <= 13.0 + 1e-9)
        assertTrue("spread", speeds.max() - speeds.min() > 1.0)
    }

    @Test
    fun dwellsAtEachStopForTheConfiguredTime() {
        val options = RouteOptions(dwellSeconds = 5.0)
        val engine = RoutePatrolDrift(listOf(a, b), PatrolMode.PING_PONG, 10.0, 0.0, Random(4), options)
        val samples = List(120) { engine.next(1.0) }
        val stopped = samples.count { it.speedMetersPerSecond == 0.0 }
        // 100 m 約 10 秒走完，120 秒內會停留數次，每次約 5 秒。
        assertTrue("stopped=$stopped", stopped in 15..60)
    }

    @Test
    fun noDwellMeansNeverStops() {
        val engine = RoutePatrolDrift(listOf(a, b), PatrolMode.PING_PONG, 10.0, 0.0, Random(5))
        assertTrue(List(300) { engine.next(1.0) }.none { it.speedMetersPerSecond == 0.0 })
    }

    @Test
    fun invalidOptionsAreRejected() {
        val bad = listOf(
            { RouteOptions(maxLaps = -1) },
            { RouteOptions(speedVariation = 1.0) },
            { RouteOptions(dwellSeconds = -1.0) }
        )
        for (build in bad) {
            val rejected = try {
                build()
                false
            } catch (_: IllegalArgumentException) {
                true
            }
            assertTrue(rejected)
        }
    }
}
