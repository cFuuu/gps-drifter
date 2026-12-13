package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 沿道路規劃的路線：停留點是使用者點的位置，路線會繞路開到附近再折返。 */
class ArrivalRoadTest {
    private val a = GeoPoint(25.0330, 121.5654)

    @Test
    fun roadDetourStillStopsAtUserPoint() {
        // a 往西 30 m、往北 300 m、往東 200 m、往南 150 m 到 b，再原路折返到橋上，最後繞回 a。
        val w = GeoMath.offset(a, 30.0, 270.0)
        val n = GeoMath.offset(w, 300.0, 0.0)
        val e = GeoMath.offset(n, 200.0, 90.0)
        val b = GeoMath.offset(e, 150.0, 180.0)
        val back = GeoMath.offset(e, 200.0, 90.0)
        val down = GeoMath.offset(back, 300.0, 180.0)
        val road = listOf(a, w, n, e, b, e, back, down, a)
        val userB = GeoMath.offset(b, 8.0, 45.0) // 使用者點的位置離道路約 8 m
        val engine = RoutePatrolDrift(
            road,
            PatrolMode.LOOP,
            11.0,
            0.0,
            Random(3),
            RouteOptions(stops = listOf(a, userB), waitAtStops = true)
        )
        var steps = 0
        while (!engine.isWaiting && steps < 300) {
            engine.next(1.0)
            steps++
        }
        assertTrue("never stopped, steps=$steps", engine.isWaiting)
        assertEquals(1, engine.lastArrivedIndex)
    }

    @Test
    fun dividedRoadStopsOnTheWayInNotOnTheWayBack() {
        // 雙向分隔道路：去程停在使用者點的位置旁 10 m，回程走對向車道、反而離使用者點只有 4 m。
        val user = GeoMath.offset(a, 400.0, 0.0)
        val inbound = GeoMath.offset(user, 10.0, 270.0)
        val outbound = GeoMath.offset(user, 4.0, 90.0)
        val uTurn = GeoMath.offset(user, 300.0, 0.0)
        val road = listOf(
            a,
            inbound,
            GeoMath.offset(uTurn, 10.0, 270.0),
            GeoMath.offset(uTurn, 4.0, 90.0),
            outbound,
            GeoMath.offset(a, 4.0, 90.0)
        )
        val engine = RoutePatrolDrift(
            road,
            PatrolMode.LOOP,
            10.0,
            0.0,
            Random(4),
            RouteOptions(stops = listOf(a, user), waitAtStops = true)
        )
        var traveled = 0.0
        var steps = 0
        while (!engine.isWaiting && steps < 300) {
            traveled += engine.next(1.0).speedMetersPerSecond
            steps++
        }
        assertTrue(engine.isWaiting)
        // 去程約 400 m 就該停下，不是繞過 U 型迴轉後的 1000 m。
        assertTrue("stopped after $traveled m", traveled < 500.0)
    }
}
