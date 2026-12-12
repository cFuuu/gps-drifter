package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.Library
import io.github.cfuuu.gpsdrifter.data.library.withImported
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.GpxFile
import io.github.cfuuu.gpsdrifter.simulation.GpxRoute
import io.github.cfuuu.gpsdrifter.simulation.GpxWaypoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.library.gpxFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryImportTest {
    private val p = GeoPoint(1.0, 2.0)
    private val q = GeoPoint(3.0, 4.0)

    @Test
    fun importAddsRoutesAsLoopAndWaypointsAsPlaces() {
        val base = Library(places = listOf(FavoritePlace(5, "家", p)))
        val file = GpxFile(listOf(GpxRoute("R", listOf(p, q)), GpxRoute("", listOf(p, q))), listOf(GpxWaypoint("", q)))
        val merged = base.withImported(file, "路線預設", "地點預設")
        assertEquals(listOf("家", "地點預設"), merged.places.map { it.name })
        assertEquals(listOf("R", "路線預設"), merged.routes.map { it.name })
        assertTrue(merged.routes.all { it.patrol == PatrolMode.LOOP })
        val ids = merged.places.map { it.id } + merged.routes.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun fileNamesAreSanitised() {
        assertEquals("a_b_c.gpx", gpxFileName("a/b:c"))
        assertEquals("route.gpx", gpxFileName("  ... "))
        assertEquals("夜跑.gpx", gpxFileName("夜跑"))
        assertEquals(60 + 4, gpxFileName("x".repeat(100)).length)
    }
}
