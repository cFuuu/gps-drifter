package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibrarySort
import io.github.cfuuu.gpsdrifter.data.library.MushroomSort
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.library.PlaceSort
import io.github.cfuuu.gpsdrifter.data.library.RecentItem
import io.github.cfuuu.gpsdrifter.data.library.RecentSort
import io.github.cfuuu.gpsdrifter.data.library.RespawnClock
import io.github.cfuuu.gpsdrifter.data.library.RouteSort
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySortTest {
    private val center = GeoPoint(25.0, 121.5)
    private val near = GeoMath.offset(center, 100.0, 0.0)
    private val far = GeoMath.offset(center, 900.0, 0.0)

    private val places = listOf(
        FavoritePlace(1, "b", far),
        FavoritePlace(2, "a", near),
        FavoritePlace(3, "c", center)
    )

    @Test
    fun placeSorts() {
        assertEquals(listOf(3L, 2L, 1L), LibrarySort.places(places, PlaceSort.NEWEST, null).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), LibrarySort.places(places, PlaceSort.OLDEST, null).map { it.id })
        assertEquals(listOf("a", "b", "c"), LibrarySort.places(places, PlaceSort.NAME, null).map { it.name })
        assertEquals(listOf(3L, 2L, 1L), LibrarySort.places(places, PlaceSort.DISTANCE, center).map { it.id })
        // 沒有地圖中心時退回新增順序。
        assertEquals(listOf(3L, 2L, 1L), LibrarySort.places(places, PlaceSort.DISTANCE, null).map { it.id })
    }

    @Test
    fun routeSortsByPoints() {
        val routes = listOf(
            SavedRoute(1, "x", listOf(center, near), PatrolMode.LOOP),
            SavedRoute(2, "y", listOf(center, near, far), PatrolMode.LOOP)
        )
        assertEquals(listOf(2L, 1L), LibrarySort.routes(routes, RouteSort.POINTS).map { it.id })
        assertEquals(listOf(1L, 2L), LibrarySort.routes(routes, RouteSort.OLDEST).map { it.id })
    }

    @Test
    fun recentSortsByTime() {
        val recents = listOf(RecentItem(1, 300, listOf(center), null), RecentItem(2, 100, listOf(center), null))
        assertEquals(listOf(1L, 2L), LibrarySort.recents(recents, RecentSort.NEWEST).map { it.id })
        assertEquals(listOf(2L, 1L), LibrarySort.recents(recents, RecentSort.OLDEST).map { it.id })
    }

    @Test
    fun mushroomsReadyFirstThenShortestCountdown() {
        val now = 1_000_000L
        val respawn = RespawnClock(respawnMs = 300_000L, nowMs = now)
        val spots = listOf(
            MushroomSpot(1, "late", center, clearedAtMs = now - 10_000L),
            MushroomSpot(2, "soon", center, clearedAtMs = now - 250_000L),
            MushroomSpot(3, "zready", center),
            MushroomSpot(4, "aready", center, clearedAtMs = now - 400_000L)
        )
        assertEquals(
            listOf(4L, 3L, 2L, 1L),
            LibrarySort.mushrooms(spots, MushroomSort.READY, null, respawn).map { it.id }
        )
    }
}
