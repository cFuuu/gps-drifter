package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PausableAndStepsTest {
    private val start = GeoPoint(25.0, 121.5)
    private val end = GeoMath.offset(start, 1000.0, 90.0)

    @Test
    fun pausedEngineStaysPutAndResumesMoving() {
        val engine = PausableDrift(RoutePatrolDrift(listOf(start, end), PatrolMode.PING_PONG, 2.0, 0.0, Random(1)), 0.5, Random(2))
        repeat(30) { engine.next(1.0) }
        engine.pause()
        assertTrue(engine.isPaused)
        val held = engine.next(1.0).point
        repeat(60) { assertTrue(GeoMath.distanceMeters(held, engine.next(1.0).point) < 6.0) }
        engine.resume()
        assertFalse(engine.isPaused)
        val before = engine.next(1.0).point
        repeat(30) { engine.next(1.0) }
        assertTrue(GeoMath.distanceMeters(before, engine.next(1.0).point) > 30.0)
    }

    @Test
    fun pauseBeforeFirstSampleIsIgnored() {
        val engine = PausableDrift(StationaryDrift(start, random = Random(3)), 1.0)
        engine.pause()
        assertFalse(engine.isPaused)
    }

    @Test
    fun stepsAccumulateAndCarryRemainder() {
        val counter = StepCounter(0.5)
        assertEquals(0, counter.add(0.4))
        assertEquals(1, counter.add(0.2)) // 0.6 total -> 1 step, 0.1 left
        assertEquals(3, counter.add(1.45)) // 1.55 total -> 3 steps, 0.05 left
        assertEquals(0, counter.add(0.0))
    }

    @Test
    fun stepCounterRejectsBadInput() {
        try { StepCounter(0.0); throw AssertionError("expected") } catch (_: IllegalArgumentException) {}
        try { StepCounter().add(-1.0); throw AssertionError("expected") } catch (_: IllegalArgumentException) {}
    }

    @Test
    fun strengthOffGivesNoJitter() {
        val e = DriftSpec.Stationary(start, DriftStrength.OFF.stationarySigmaMeters).createEngine(Random(4))
        repeat(20) { assertEquals(start, e.next(1.0).point) }
    }
}
