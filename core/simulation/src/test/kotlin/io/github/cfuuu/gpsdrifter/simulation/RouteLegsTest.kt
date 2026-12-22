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

    @Test
    fun distancesToNextCloseTheLoop() {
        val a = GeoPoint(25.0, 121.5)
        val b = GeoMath.offset(a, 300.0, 90.0)
        val c = GeoMath.offset(b, 400.0, 0.0)
        val loop = RouteLegs.distancesToNext(listOf(a, b, c), null, loop = true)
        assertEquals(listOf(300, 400, 500), loop.map { Math.round(it!!).toInt() })
        // 沿道路時最後一段是整條路線剩下的長度。
        val path = listOf(a, b, c, b, a)
        val road = RouteLegs.distancesToNext(listOf(a, b, c), path, loop = true)
        assertEquals(listOf(300, 400, 700), road.map { Math.round(it!!).toInt() })
    }

    @Test
    fun distancesToNextEndWithoutALoop() {
        val a = GeoPoint(25.0, 121.5)
        val b = GeoMath.offset(a, 300.0, 90.0)
        assertEquals(null, RouteLegs.distancesToNext(listOf(a, b), null, loop = false).last())
        assertEquals(listOf<Double?>(null), RouteLegs.distancesToNext(listOf(a), null, loop = true))
        assertEquals(emptyList<Double?>(), RouteLegs.distancesToNext(emptyList(), null, loop = true))
    }
}
