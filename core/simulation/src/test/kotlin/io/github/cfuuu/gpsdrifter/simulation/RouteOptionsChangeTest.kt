package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 模擬中替換路線選項：速度浮動、停留方式與秒數、循環次數。 */
class RouteOptionsChangeTest {
    private val start = GeoPoint(25.0, 121.5)
    private val end = GeoMath.offset(start, 100.0, 90.0)

    /** 來回 100 m、每秒 10 m：一圈（去加回）約 20 秒。 */
    private fun engine(options: RouteOptions = RouteOptions(), seed: Int = 1) =
        RoutePatrolDrift(listOf(start, end), PatrolMode.PING_PONG, 10.0, 0.0, Random(seed), options)

    @Test
    fun variationAppliesImmediately() {
        val engine = RoutePatrolDrift(
            listOf(start, GeoMath.offset(start, 50_000.0, 90.0)),
            PatrolMode.LOOP,
            5.0,
            0.0,
            Random(2)
        )
        repeat(30) { engine.next(1.0) }
        engine.updateOptions(RouteOptions(speedVariation = 0.1))
        repeat(600) {
            val speed = engine.next(1.0).speedMetersPerSecond
            assertTrue("speed $speed out of range", speed in 4.5 - 1e-9..5.5 + 1e-9)
        }
    }

    @Test
    fun turningOffWaitContinuesAtOnce() {
        val engine = engine(RouteOptions(waitAtStops = true))
        repeat(15) { engine.next(1.0) } // 到終點後停下等待
        assertTrue(engine.isWaiting)
        engine.updateOptions(RouteOptions())
        assertFalse(engine.isWaiting)
        val before = engine.next(1.0).point
        val after = engine.next(1.0).point
        assertTrue(GeoMath.distanceMeters(before, after) > 5.0)
    }

    @Test
    fun shorterDwellCutsCurrentStop() {
        val engine = engine(RouteOptions(dwellSeconds = 60.0))
        repeat(15) { engine.next(1.0) }
        assertTrue(engine.isDwelling)
        engine.updateOptions(RouteOptions(dwellSeconds = 0.0))
        assertFalse(engine.isDwelling)
    }

    @Test
    fun loweringLapsFinishesCurrentLap() {
        val engine = engine()
        repeat(50) { engine.next(1.0) } // 約第 3 圈中段
        assertEquals(2, engine.lapsCompleted)
        engine.updateOptions(RouteOptions(maxLaps = 1))
        assertEquals(3, engine.maxLaps)
        repeat(100) { engine.next(1.0) }
        assertTrue(engine.isFinished)
        assertEquals(3, engine.lapsCompleted)
    }

    @Test
    fun raisingLapsAfterFinishKeepsGoing() {
        val engine = engine(RouteOptions(maxLaps = 1))
        repeat(40) { engine.next(1.0) }
        assertTrue(engine.isFinished)
        engine.updateOptions(RouteOptions(maxLaps = 3))
        assertFalse(engine.isFinished)
        repeat(100) { engine.next(1.0) }
        assertEquals(3, engine.lapsCompleted)
        // 跑完後調低：維持已完成，不會多跑。
        engine.updateOptions(RouteOptions(maxLaps = 1))
        assertTrue(engine.isFinished)
        assertEquals(3, engine.maxLaps)
    }

    @Test
    fun unlimitedLapsAfterLimit() {
        val engine = engine(RouteOptions(maxLaps = 1))
        repeat(40) { engine.next(1.0) }
        engine.updateOptions(RouteOptions(maxLaps = 0))
        assertEquals(0, engine.maxLaps)
        assertFalse(engine.isFinished)
    }
}
