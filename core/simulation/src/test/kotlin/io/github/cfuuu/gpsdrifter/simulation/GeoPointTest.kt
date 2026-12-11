package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeoPointTest {
    @Test
    fun `parses valid coordinates and trims whitespace`() {
        assertEquals(GeoPoint(25.033, 121.5654), GeoPoint.parseOrNull(" 25.033 ", "121.5654\n"))
    }

    @Test
    fun `parses negative and boundary values`() {
        assertEquals(GeoPoint(-33.8688, 151.2093), GeoPoint.parseOrNull("-33.8688", "151.2093"))
        assertEquals(GeoPoint(90.0, -180.0), GeoPoint.parseOrNull("90", "-180"))
    }

    @Test
    fun `rejects blank and non-numeric input`() {
        assertNull(GeoPoint.parseOrNull("", "121.5"))
        assertNull(GeoPoint.parseOrNull("25.0", "  "))
        assertNull(GeoPoint.parseOrNull("abc", "121.5"))
        assertNull(GeoPoint.parseOrNull("25,03", "121.5")) // comma decimal is not accepted
    }

    @Test
    fun `rejects NaN, infinity and out-of-range values`() {
        assertNull(GeoPoint.parseOrNull("NaN", "0"))
        assertNull(GeoPoint.parseOrNull("0", "Infinity"))
        assertNull(GeoPoint.parseOrNull("90.0001", "0"))
        assertNull(GeoPoint.parseOrNull("0", "-180.5"))
    }
}
