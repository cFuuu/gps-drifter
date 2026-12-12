package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JoystickDriftTest {
    private val start = GeoPoint(25.0330, 121.5654)

    private fun engine(max: Double = 10.0) = JoystickDrift(start, max, Random(1))

    @Test
    fun withoutInputItStaysPutWithTinyWobble() {
        val e = engine()
        val farthest = List(300) { e.next(1.0) }.maxOf { GeoMath.distanceMeters(start, it.point) }
        assertTrue("farthest=$farthest", farthest < 10.0)
    }

    @Test
    fun fullNorthInputMovesNorthWithoutExceedingMaxSpeed() {
        val e = engine()
        e.setInput(0.0, 1.0)
        val samples = List(60) { e.next(1.0) }
        assertTrue(samples.all { it.speedMetersPerSecond <= 10.0 + 1e-9 })
        val last = samples.last()
        val travelled = GeoMath.distanceMeters(start, last.point)
        // 約 3.3 秒加速到 10 m/s，之後等速，60 秒約走 583 m。
        assertTrue("travelled=$travelled", travelled in 560.0..600.0)
        assertEquals(0.0, last.bearingDegrees, 1.0)
        assertTrue(last.point.latitude > start.latitude)
    }

    @Test
    fun speedRampsUpInsteadOfJumping() {
        val e = engine()
        e.setInput(1.0, 0.0)
        val first = e.next(1.0)
        assertEquals(3.0, first.speedMetersPerSecond, 1e-9)
        assertEquals(90.0, e.next(1.0).bearingDegrees, 1.0)
    }

    @Test
    fun diagonalInputIsClippedToUnitLength() {
        val e = engine()
        e.setInput(1.0, 1.0)
        val top = List(30) { e.next(1.0) }.maxOf { it.speedMetersPerSecond }
        assertEquals(10.0, top, 1e-6)
    }

    @Test
    fun releasingTheStickSlowsDownToAStop() {
        val e = engine()
        e.setInput(0.0, 1.0)
        repeat(20) { e.next(1.0) }
        e.setInput(0.0, 0.0)
        val speeds = List(10) { e.next(1.0).speedMetersPerSecond }
        assertTrue(speeds.zipWithNext().all { (a, b) -> b <= a })
        assertEquals(0.0, speeds.last(), 1e-9)
    }

    @Test
    fun invalidInputIsIgnoredAndMaxSpeedMustBePositive() {
        val e = engine()
        e.setInput(Double.NaN, Double.POSITIVE_INFINITY)
        assertEquals(0.0, e.next(1.0).speedMetersPerSecond, 0.0)
        val rejected = try {
            JoystickDrift(start, 0.0)
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue(rejected)
    }
}
