package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeoMathTest {
    private val taipei = GeoPoint(25.0330, 121.5654)

    /** Smallest absolute difference between two compass angles (0 and 359.999... are neighbours). */
    private fun angleDiff(a: Double, b: Double): Double {
        val d = Math.abs(a - b) % 360.0
        return if (d > 180.0) 360.0 - d else d
    }

    @Test
    fun `one degree of latitude is about 111 km`() {
        val d = GeoMath.distanceMeters(GeoPoint(0.0, 0.0), GeoPoint(1.0, 0.0))
        assertEquals(111_195.0, d, 100.0)
    }

    @Test
    fun `patrol length closes the loop and doubles ping-pong`() {
        // 三點沿赤道各相距 1 度經度：單程 2 段，循環再加回起點的 2 度。
        val points = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0), GeoPoint(0.0, 2.0))
        val leg = GeoMath.distanceMeters(points[0], points[1])
        assertEquals(4 * leg, GeoMath.patrolLengthMeters(points, PatrolMode.LOOP), 1.0)
        assertEquals(4 * leg, GeoMath.patrolLengthMeters(points, PatrolMode.PING_PONG), 1.0)
        val triangle = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0), GeoPoint(1.0, 0.0))
        val closing = GeoMath.distanceMeters(triangle[2], triangle[0])
        val oneWay = leg + GeoMath.distanceMeters(triangle[1], triangle[2])
        assertEquals(oneWay + closing, GeoMath.patrolLengthMeters(triangle, PatrolMode.LOOP), 1e-6)
        assertEquals(oneWay * 2, GeoMath.patrolLengthMeters(triangle, PatrolMode.PING_PONG), 1e-6)
    }

    @Test
    fun `patrol length needs at least two points`() {
        assertEquals(0.0, GeoMath.patrolLengthMeters(emptyList(), PatrolMode.LOOP), 0.0)
        assertEquals(0.0, GeoMath.patrolLengthMeters(listOf(taipei), PatrolMode.PING_PONG), 0.0)
    }

    @Test
    fun `distance to self is zero`() {
        assertEquals(0.0, GeoMath.distanceMeters(taipei, taipei), 1e-9)
    }

    @Test
    fun `bearing to cardinal directions`() {
        assertEquals(0.0, GeoMath.bearingDegrees(GeoPoint(0.0, 0.0), GeoPoint(1.0, 0.0)), 1e-6)
        assertEquals(90.0, GeoMath.bearingDegrees(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)), 1e-6)
        assertEquals(180.0, GeoMath.bearingDegrees(GeoPoint(1.0, 0.0), GeoPoint(0.0, 0.0)), 1e-6)
        assertEquals(270.0, GeoMath.bearingDegrees(GeoPoint(0.0, 1.0), GeoPoint(0.0, 0.0)), 1e-6)
    }

    @Test
    fun `offset then measure round-trips distance and bearing`() {
        for (bearing in listOf(0.0, 45.0, 135.0, 225.0, 359.0)) {
            val moved = GeoMath.offset(taipei, 250.0, bearing)
            assertEquals("distance @ $bearing", 250.0, GeoMath.distanceMeters(taipei, moved), 0.01)
            assertEquals("bearing @ $bearing", 0.0, angleDiff(bearing, GeoMath.bearingDegrees(taipei, moved)), 0.01)
        }
    }

    @Test
    fun `offset wraps across the antimeridian`() {
        val moved = GeoMath.offset(GeoPoint(0.0, 179.9999), 100.0, 90.0)
        // 100 m east at the equator is ~0.0009 deg: 179.9999 + 0.0009 = 180.0008 -> wraps to -179.9992
        assertEquals(-179.9992, moved.longitude, 1e-5)
    }

    @Test
    fun `GeoPoint rejects out-of-range coordinates`() {
        assertThrows(IllegalArgumentException::class.java) { GeoPoint(91.0, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { GeoPoint(0.0, 181.0) }
    }
}
