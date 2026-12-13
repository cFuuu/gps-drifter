package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 循環模式：沿道路規劃好的路線已經接回起點時，不再多補一段回程。 */
class ClosedLoopTest {
    private val a = GeoPoint(25.0330, 121.5654)
    private val b = GeoMath.offset(a, 100.0, 90.0)
    private val c = GeoMath.offset(b, 100.0, 0.0)
    private val closingLeg = GeoMath.distanceMeters(c, a)

    @Test
    fun closedPathKeepsItsOwnLength() {
        val open = RoutePatrolDrift(listOf(a, b, c), PatrolMode.LOOP, 10.0, 0.0, Random(1))
        val closed = RoutePatrolDrift(listOf(a, b, c, a), PatrolMode.LOOP, 10.0, 0.0, Random(1))
        assertEquals(200.0 + closingLeg, open.lapLengthMeters, 0.5)
        assertEquals(open.lapLengthMeters, closed.lapLengthMeters, 0.5)
    }

    @Test
    fun closedPathWalksWithoutGlitchesAndArrivesInOrder() {
        val engine = RoutePatrolDrift(
            listOf(a, b, c, a),
            PatrolMode.LOOP,
            10.0,
            0.0,
            Random(1),
            RouteOptions(stops = listOf(a, b, c))
        )
        val order = mutableListOf<Int>()
        var arrivals = 0
        repeat(200) {
            val sample = engine.next(1.0)
            assertTrue(sample.point.latitude.isFinite() && sample.point.longitude.isFinite())
            if (engine.arrivals != arrivals) {
                arrivals = engine.arrivals
                order += engine.lastArrivedIndex
            }
        }
        assertEquals(listOf(1, 2, 0, 1, 2, 0), order.take(6))
    }
}
