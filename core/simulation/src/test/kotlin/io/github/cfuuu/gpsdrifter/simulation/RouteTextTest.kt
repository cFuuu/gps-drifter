package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteTextTest {
    @Test
    fun parsesLinesAndIgnoresBlanks() {
        val result = parseWaypointsOrNull("25.03, 121.56\n\n  25.04,121.57  \r\n")
        assertEquals(listOf(GeoPoint(25.03, 121.56), GeoPoint(25.04, 121.57)), result)
    }

    @Test
    fun emptyTextGivesEmptyList() {
        assertEquals(emptyList<GeoPoint>(), parseWaypointsOrNull("  \n "))
    }

    @Test
    fun anyBadLineRejectsEverything() {
        assertNull(parseWaypointsOrNull("25.03,121.56\nabc,def"))
        assertNull(parseWaypointsOrNull("25.03"))
        assertNull(parseWaypointsOrNull("25.03,121.56,5"))
        assertNull(parseWaypointsOrNull("91,0"))
    }
}
