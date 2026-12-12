package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.net.CoordinateParser
import io.github.cfuuu.gpsdrifter.data.net.PlaceResult
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinateParserTest {
    private val taipei = GeoPoint(25.033, 121.565)

    @Test
    fun plainPairs() {
        assertEquals(taipei, CoordinateParser.parse("25.033, 121.565"))
        assertEquals(taipei, CoordinateParser.parse("25.033,121.565"))
        assertEquals(taipei, CoordinateParser.parse("  25.033 121.565  "))
        assertEquals(taipei, CoordinateParser.parse("25.033，121.565"))
        assertEquals(GeoPoint(-33.86, 151.21), CoordinateParser.parse("-33.86, 151.21"))
    }

    @Test
    fun googleMapsUrls() {
        val viewport = "https://www.google.com/maps/@25.033,121.565,17z"
        val place = "https://www.google.com/maps/place/101/@25.0,121.0,17z/data=!3d25.033!4d121.565"
        assertEquals(taipei, CoordinateParser.parse(viewport))
        // 地點標記比視角中心精確，優先採用。
        assertEquals(taipei, CoordinateParser.parse(place))
        assertEquals(taipei, CoordinateParser.parse("https://www.google.com/maps?q=25.033,121.565"))
        assertEquals(taipei, CoordinateParser.parse("https://maps.google.com/?q=25.033%2C121.565&z=15"))
        assertEquals(taipei, CoordinateParser.parse("https://www.google.com/maps/search/?api=1&query=25.033,121.565"))
    }

    @Test
    fun rejectsNonCoordinates() {
        assertNull(CoordinateParser.parse(""))
        assertNull(CoordinateParser.parse("台北 101"))
        assertNull(CoordinateParser.parse("25.033"))
        assertNull(CoordinateParser.parse("91.0, 121.5"))
        assertNull(CoordinateParser.parse("25.0, 181.0"))
        assertNull(CoordinateParser.parse("https://example.com/no/coords"))
    }

    @Test
    fun placeResultSplitsTitleAndAddress() {
        val r = PlaceResult("台北 101, 信義路五段, 信義區, 台北市", taipei)
        assertEquals("台北 101", r.title)
        assertEquals("信義路五段, 信義區, 台北市", r.subtitle)
        val single = PlaceResult("某處", taipei)
        assertEquals("某處", single.title)
        assertEquals("", single.subtitle)
    }
}
