package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.net.PlaceSearch
import io.github.cfuuu.gpsdrifter.data.net.RoutePlanner
import io.github.cfuuu.gpsdrifter.data.net.RoutingProfile
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetParsingTest {
    @Test
    fun osrmGeometryIsConvertedFromLonLatToLatLon() {
        val json = """{"code":"Ok","routes":[{"geometry":{"type":"LineString","coordinates":[[121.5,25.0],[121.6,25.1]]}}]}"""
        assertEquals(listOf(GeoPoint(25.0, 121.5), GeoPoint(25.1, 121.6)), RoutePlanner.parseOsrmRoute(json))
    }

    @Test
    fun osrmFailuresGiveNull() {
        assertNull(RoutePlanner.parseOsrmRoute("""{"code":"NoRoute","routes":[]}"""))
        assertNull(RoutePlanner.parseOsrmRoute("not json"))
        assertNull(RoutePlanner.parseOsrmRoute("""{"code":"Ok","routes":[]}"""))
        assertNull(RoutePlanner.parseOsrmRoute("""{"code":"Ok","routes":[{"geometry":{"coordinates":[[121.5,25.0]]}}]}"""))
        assertNull(RoutePlanner.parseOsrmRoute("""{"code":"Ok","routes":[{"geometry":{"coordinates":[[121.5,95.0],[121.6,25.0]]}}]}"""))
    }

    @Test
    fun osrmUrlsUseLonLatAndTryBothServers() {
        val urls = RoutePlanner.candidateUrls(GeoPoint(25.0, 121.5), GeoPoint(25.1, 121.6), RoutingProfile.FOOT)
        assertEquals(2, urls.size)
        assertTrue(urls[0].startsWith("https://routing.openstreetmap.de/routed-foot/route/v1/foot/121.5,25.0;121.6,25.1"))
        assertTrue(urls[1].startsWith("https://router.project-osrm.org/route/v1/foot/"))
    }

    @Test
    fun nominatimResultsAreParsedAndBadEntriesSkipped() {
        val json = """[{"lat":"25.0330","lon":"121.5654","display_name":"Taipei 101"},{"lat":"x","lon":"1"},{"lat":"99","lon":"1"}]"""
        assertEquals(listOf("Taipei 101"), PlaceSearch.parseNominatim(json).map { it.name })
        assertEquals(emptyList<Any>(), PlaceSearch.parseNominatim("oops"))
    }
}
