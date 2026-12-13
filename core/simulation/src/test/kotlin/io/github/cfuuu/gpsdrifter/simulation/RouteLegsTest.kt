package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteLegsTest {
    private val a = GeoPoint(25.0, 121.5)
    private val b = GeoMath.offset(a, 300.0, 90.0)
    private val c = GeoMath.offset(b, 400.0, 0.0)

    @Test
    fun straightLegsWithoutPath() {
        val legs = RouteLegs.distancesFromPrevious(listOf(a, b, c), null)
        assertNull(legs[0])
        assertEquals(300.0, legs[1]!!, 0.5)
        assertEquals(400.0, legs[2]!!, 0.5)
    }

    @Test
    fun roadLegsFollowThePath() {
        // a→b 的道路先往北繞 100 m 再往東、再往南回來：比直線多 200 m。
        val detourNorth = GeoMath.offset(a, 100.0, 0.0)
        val detourEast = GeoMath.offset(detourNorth, 300.0, 90.0)
        val path = listOf(a, detourNorth, detourEast, b, c)
        val legs = RouteLegs.distancesFromPrevious(listOf(a, b, c), path)
        assertEquals(500.0, legs[1]!!, 1.0)
        assertEquals(400.0, legs[2]!!, 1.0)
    }

    @Test
    fun loopPathBackToStartKeepsFirstAnchorAtStart() {
        // 循環的道路路線最後接回起點：第 1 點要對到起點，而不是終點。
        val path = listOf(a, b, c, a)
        val legs = RouteLegs.distancesFromPrevious(listOf(a, b, c), path)
        assertNull(legs[0])
        assertEquals(300.0, legs[1]!!, 0.5)
        assertEquals(400.0, legs[2]!!, 0.5)
    }

    @Test
    fun emptyAndSinglePoint() {
        assertTrue(RouteLegs.distancesFromPrevious(emptyList(), null).isEmpty())
        assertEquals(listOf<Double?>(null), RouteLegs.distancesFromPrevious(listOf(a), null))
    }
}
