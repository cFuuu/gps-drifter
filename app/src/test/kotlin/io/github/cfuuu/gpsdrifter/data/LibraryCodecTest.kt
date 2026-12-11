package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.Library
import io.github.cfuuu.gpsdrifter.data.library.LibraryCodec
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryCodecTest {
    private val library = Library(
        places = listOf(FavoritePlace(1, "家", GeoPoint(25.033, 121.5654))),
        routes = listOf(SavedRoute(2, "河濱", listOf(GeoPoint(25.0, 121.5), GeoPoint(25.1, 121.6)), PatrolMode.PING_PONG)),
    )

    @Test
    fun roundTrips() = assertEquals(library, LibraryCodec.decode(LibraryCodec.encode(library)))

    @Test
    fun garbageGivesEmptyLibrary() = assertEquals(Library(), LibraryCodec.decode("{{nope"))

    @Test
    fun badEntriesAreSkippedGoodOnesKept() {
        val json = """{"places":[{"id":1,"name":"ok","lat":25.0,"lon":121.0},{"id":2,"name":"bad","lat":99,"lon":0},{"name":"noid"}],
            "routes":[{"id":3,"name":"short","patrol":"LOOP","points":[1,2]},{"id":4,"name":"x","patrol":"NOPE","points":[1,2,3,4]}]}"""
        val decoded = LibraryCodec.decode(json)
        assertEquals(listOf("ok"), decoded.places.map { it.name })
        assertEquals(emptyList<SavedRoute>(), decoded.routes)
    }

    @Test
    fun nextIdIsUniqueAcrossPlacesAndRoutes() = assertEquals(3L, library.nextId())

    @Test
    fun emptyLibraryStartsAtOne() = assertEquals(1L, Library().nextId())
}
