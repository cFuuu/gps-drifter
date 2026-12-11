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
