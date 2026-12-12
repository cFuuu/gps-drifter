package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 模擬中改速度：各引擎改速後的平均速度要接近新速度，且不接受不合理的值。 */
class SpeedChangeTest {
    private val start = GeoPoint(25.0, 121.5)
    private val end = GeoMath.offset(start, 50_000.0, 90.0)

    /** 跑 [seconds] 秒（每秒一筆），回傳平均回報速度。 */
    private fun averageSpeed(engine: DriftEngine, seconds: Int): Double =
        (1..seconds).sumOf { engine.next(1.0).speedMetersPerSecond } / seconds

    @Test
    fun routeSpeedFollowsNewTarget() {
        val engine = RoutePatrolDrift(listOf(start, end), PatrolMode.LOOP, 1.4, 0.0, Random(7))
        assertEquals(1.4, averageSpeed(engine, 600), 0.3)
        engine.setSpeed(10.0)
        averageSpeed(engine, 60) // 讓變化收斂
        assertEquals(10.0, averageSpeed(engine, 600), 1.5)
    }

    @Test
    fun routeVariationRangeMovesWithSpeed() {
        val options = RouteOptions(speedVariation = 0.2)
        val engine = RoutePatrolDrift(listOf(start, end), PatrolMode.LOOP, 2.0, 0.0, Random(8), options)
        engine.setSpeed(5.0)
        repeat(600) {
            val speed = engine.next(1.0).speedMetersPerSecond
            assertTrue("speed $speed out of range", speed in 4.0 - 1e-9..6.0 + 1e-9)
        }
    }

    @Test
    fun wanderSpeedFollowsNewTarget() {
        val engine = RandomWalkDrift(start, 500.0, 1.2, random = Random(9))
        engine.setSpeed(3.0)
        averageSpeed(engine, 120)
        assertEquals(3.0, averageSpeed(engine, 1200), 0.5)
    }

    @Test
    fun joystickTopSpeedChanges() {
        val engine = JoystickDrift(start, 8.0, Random(10))
        engine.setInput(1.0, 0.0)
        repeat(10) { engine.next(1.0) }
        engine.setSpeed(2.0)
        repeat(10) { engine.next(1.0) }
        assertEquals(2.0, engine.next(1.0).speedMetersPerSecond, 1e-6)
    }

    @Test
    fun pausableForwardsOnlyToAdjustableEngines() {
        val route = PausableDrift(RoutePatrolDrift(listOf(start, end), random = Random(11)), 0.5)
        assertTrue(route.setSpeed(3.0))
        val stationary = PausableDrift(StationaryDrift(start, random = Random(12)), 0.5)
        assertFalse(stationary.setSpeed(3.0))
    }

    @Test
    fun rejectsInvalidSpeed() {
        val engine = RoutePatrolDrift(listOf(start, end), random = Random(13))
        assertThrows(IllegalArgumentException::class.java) { engine.setSpeed(0.0) }
        assertThrows(IllegalArgumentException::class.java) { engine.setSpeed(Double.NaN) }
    }
}
