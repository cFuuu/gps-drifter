package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteReturnTest {
    private val a = GeoPoint(25.0330, 121.5654)
    private val b = GeoMath.offset(a, 200.0, 90.0)
    private val c = GeoMath.offset(b, 200.0, 0.0)

    private fun loop(options: RouteOptions = RouteOptions()) =
        RoutePatrolDrift(listOf(a, b, c), PatrolMode.LOOP, 10.0, 0.0, Random(1), options)

    @Test
    fun returnsAlongTheRouteToTheStartThenPatrolsAgain() {
        val engine = loop()
        // 往東走約 150 m，還在第 1 段上。
        repeat(15) { engine.next(1.0) }
        engine.isReturning = true
        assertTrue(engine.isReturning)
        val back = mutableListOf<LocationSample>()
        while (engine.isReturning && back.size < 100) back += engine.next(1.0)
        assertFalse(engine.isReturning)
        assertTrue(GeoMath.distanceMeters(back.last().point, a) < 1.0)
        // 往回走時方向朝西。
        val first = back.first()
        assertTrue("bearing=${first.bearingDegrees}", first.bearingDegrees in 260.0..280.0)
        // 回到起點後恢復往前（往東）走。
        val after = List(3) { engine.next(1.0) }.last()
        assertTrue("bearing=${after.bearingDegrees}", after.bearingDegrees in 80.0..100.0)
        assertTrue(GeoMath.distanceMeters(after.point, a) > 10.0)
    }

    @Test
    fun cancelResumesForward() {
        val engine = loop()
        repeat(15) { engine.next(1.0) }
        engine.isReturning = true
        repeat(3) { engine.next(1.0) }
        engine.isReturning = false
        assertFalse(engine.isReturning)
        val s1 = engine.next(1.0)
        val s2 = engine.next(1.0)
        assertTrue(GeoMath.distanceMeters(s2.point, a) > GeoMath.distanceMeters(s1.point, a))
    }

    @Test
    fun returningDoesNotCountLapsOrArrivals() {
        val engine = loop()
        // 走過第 2 點（約 200 m）後返回，途中再經過第 2 點也不算抵達。
        repeat(30) { engine.next(1.0) }
        val arrivals = engine.arrivals
        engine.isReturning = true
        repeat(40) { engine.next(1.0) }
        assertEquals(arrivals, engine.arrivals)
        assertEquals(0, engine.lapsCompleted)
    }

    @Test
    fun returnSkipsDwellOnTheWayBack() {
        val engine = loop(RouteOptions(dwellSeconds = 30.0))
        repeat(25) { engine.next(1.0) }
        // 停在第 2 點時不能返回，等停留結束後才行。
        assertTrue(engine.isDwelling)
        assertFalse(engine.canReturn)
        while (engine.isDwelling) engine.next(1.0)
        engine.next(1.0)
        engine.isReturning = true
        assertTrue(engine.isReturning)
        val back = List(30) { engine.next(1.0) }
        assertTrue(back.none { it.speedMetersPerSecond == 0.0 })
    }

    @Test
    fun pingPongCanOnlyReturnOnTheOutboundHalf() {
        val engine = RoutePatrolDrift(listOf(a, b), PatrolMode.PING_PONG, 10.0, 0.0, Random(2))
        repeat(5) { engine.next(1.0) }
        assertTrue(engine.canReturn)
        // 走到 b 後折返，回程半段不能再返回。
        repeat(25) { engine.next(1.0) }
        assertFalse(engine.canReturn)
        engine.isReturning = true
        assertFalse(engine.isReturning)
    }

    @Test
    fun cannotReturnAtTheStartOrWhenFinished() {
        val engine = loop(RouteOptions(maxLaps = 1))
        assertFalse(engine.canReturn)
        while (!engine.isFinished) engine.next(1.0)
        assertFalse(engine.canReturn)
    }
}
