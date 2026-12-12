package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.Library
import io.github.cfuuu.gpsdrifter.data.library.LibraryCodec
import io.github.cfuuu.gpsdrifter.data.library.RecentItem
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryCodecTest {
    private val library = Library(
        places = listOf(FavoritePlace(1, "家", GeoPoint(25.033, 121.5654))),
        routes = listOf(
            SavedRoute(2, "河濱", listOf(GeoPoint(25.0, 121.5), GeoPoint(25.1, 121.6)), PatrolMode.PING_PONG)
        )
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

class LibraryRecentsTest {
    private val a = GeoPoint(25.0, 121.5)
    private val b = GeoPoint(25.1, 121.6)

    @Test
    fun recentsRoundTrip() {
        val lib = Library(
            recents = listOf(
                RecentItem(5, 1000L, listOf(a), null),
                RecentItem(4, 900L, listOf(a, b), PatrolMode.LOOP)
            )
        )
        assertEquals(lib, LibraryCodec.decode(LibraryCodec.encode(lib)))
    }

    @Test
    fun oldJsonWithoutRecentsDecodesEmpty() {
        val decoded = LibraryCodec.decode("""{"places":[],"routes":[]}""")
        assertEquals(emptyList<RecentItem>(), decoded.recents)
    }

    @Test
    fun malformedRecentsAreSkipped() {
        val json = """{"recents":[{"id":1,"at":5,"points":[25.0,121.0]},
            {"id":2,"at":5,"points":[]},{"id":3,"at":5,"patrol":"NOPE","points":[1,2,3,4]},
            {"id":4,"at":5,"patrol":"LOOP","points":[1,2]},{"at":5,"points":[1,2]}]}"""
        assertEquals(listOf(1L), LibraryCodec.decode(json).recents.map { it.id })
    }

    @Test
    fun nextIdCountsRecents() {
        assertEquals(10L, Library(recents = listOf(RecentItem(9, 0, listOf(a), null))).nextId())
    }

    @Test
    fun withRecentInsertsAtFront() {
        val lib = Library().withRecent(listOf(a), null, 1L).withRecent(listOf(b), null, 2L)
        assertEquals(listOf(b, a), lib.recents.map { it.waypoints.first() })
    }

    @Test
    fun withRecentDedupesNearbySamePatrol() {
        val near = GeoPoint(a.latitude + 0.000002, a.longitude)
        val lib = Library().withRecent(listOf(a), null, 1L).withRecent(listOf(b), null, 2L)
            .withRecent(listOf(near), null, 3L)
        assertEquals(2, lib.recents.size)
        assertEquals(3L, lib.recents.first().atMs)
    }

    @Test
    fun withRecentKeepsDifferentPatrolOrCount() {
        val lib = Library().withRecent(listOf(a, b), PatrolMode.LOOP, 1L)
            .withRecent(listOf(a, b), PatrolMode.PING_PONG, 2L)
            .withRecent(listOf(a, b, a), PatrolMode.PING_PONG, 3L)
        assertEquals(3, lib.recents.size)
    }

    @Test
    fun withRecentCapsAtThirty() {
        var lib = Library()
        repeat(35) { lib = lib.withRecent(listOf(GeoPoint(10.0 + it * 0.01, 20.0)), null, it.toLong()) }
        assertEquals(30, lib.recents.size)
        assertEquals(34L, lib.recents.first().atMs)
        assertEquals(5L, lib.recents.last().atMs)
    }
}
