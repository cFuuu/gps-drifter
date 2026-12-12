package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.net.CoordinateParser
import io.github.cfuuu.gpsdrifter.data.net.ShortLinkResolver
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortLinkResolverTest {
    @Test
    fun acceptsOnlyHttpsShortHosts() {
        assertTrue(ShortLinkResolver.isShortLink("https://maps.app.goo.gl/AbC123"))
        assertTrue(ShortLinkResolver.isShortLink("  https://goo.gl/maps/AbC123  "))
        assertTrue(ShortLinkResolver.isShortLink("HTTPS://Maps.App.Goo.GL/x"))
    }

    @Test
    fun rejectsEverythingElse() {
        assertFalse(ShortLinkResolver.isShortLink("http://maps.app.goo.gl/AbC123"))
        assertFalse(ShortLinkResolver.isShortLink("https://goo.gl/other/AbC123"))
        assertFalse(ShortLinkResolver.isShortLink("https://evil.com/?u=https://maps.app.goo.gl/x"))
        assertFalse(ShortLinkResolver.isShortLink("https://maps.app.goo.gl.evil.com/x"))
        assertFalse(ShortLinkResolver.isShortLink("https://user@maps.app.goo.gl/x"))
        assertFalse(ShortLinkResolver.isShortLink("https://www.google.com/maps/@25.0,121.0,17z"))
        assertFalse(ShortLinkResolver.isShortLink("25.033, 121.565"))
        assertFalse(ShortLinkResolver.isShortLink("not a url %%"))
    }

    @Test
    fun locationIsMadeAbsolute() {
        val current = "https://maps.app.goo.gl/AbC123"
        val long = "https://www.google.com/maps/@1,2,3z"
        assertEquals(long, ShortLinkResolver.absoluteLocation(current, long))
        assertEquals("https://maps.app.goo.gl/next", ShortLinkResolver.absoluteLocation(current, "/next"))
        assertNull(ShortLinkResolver.absoluteLocation(current, null))
        assertNull(ShortLinkResolver.absoluteLocation(current, "  "))
        assertNull(ShortLinkResolver.absoluteLocation(current, "http://bad host/"))
    }

    @Test
    fun finalLongUrlIsParsed() {
        val final = "https://www.google.com/maps/place/101/@25.0,121.0,17z/data=!3d25.033!4d121.565?entry=tts"
        assertEquals(GeoPoint(25.033, 121.565), CoordinateParser.parse(final))
    }
}
