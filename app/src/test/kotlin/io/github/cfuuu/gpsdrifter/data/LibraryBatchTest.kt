package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.Library
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.library.RecentItem
import io.github.cfuuu.gpsdrifter.data.library.withPlacesFromMushrooms
import io.github.cfuuu.gpsdrifter.data.library.withPromotedRecents
import io.github.cfuuu.gpsdrifter.data.library.withRestored
import io.github.cfuuu.gpsdrifter.data.library.withoutIds
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryBatchTest {
    private val p = GeoPoint(25.0, 121.5)
    private val q = GeoPoint(25.1, 121.6)

    @Test
    fun removeAndRestoreKeepsOriginalOrder() {
        val items = listOf(10L, 11L, 12L, 13L, 14L)
        val (kept, removed) = items.withoutIds(setOf(10L, 12L, 14L)) { it }
        assertEquals(listOf(11L, 13L), kept)
        assertEquals(items, kept.withRestored(removed))
    }

    @Test
    fun restoreInAnyOrderOfRemovedList() {
        val items = listOf(1L, 2L, 3L, 4L)
        val (kept, removed) = items.withoutIds(setOf(2L, 3L)) { it }
        assertEquals(items, kept.withRestored(removed.reversed()))
    }

    @Test
    fun promotedRecentsBecomePlacesOrRoutes() {
        val single = RecentItem(1, 100, listOf(p), null)
        val loop = RecentItem(2, 200, listOf(p, q), PatrolMode.LOOP)
        val result = Library(recents = listOf(single, loop)).withPromotedRecents(listOf(single, loop)) { "n${it.id}" }
        assertEquals(listOf(FavoritePlace(3, "n1", p)), result.places)
        assertEquals(listOf("n2"), result.routes.map { it.name })
        assertEquals(listOf(p, q), result.routes.single().waypoints)
        assertEquals(PatrolMode.LOOP, result.routes.single().patrol)
        // 最近使用本身保留。
        assertEquals(2, result.recents.size)
    }

    @Test
    fun mushroomsCopiedAsPlaces() {
        val spot = MushroomSpot(5, "菇", q, clearedAtMs = 1L)
        val result = Library(mushrooms = listOf(spot)).withPlacesFromMushrooms(listOf(spot))
        assertEquals(listOf(FavoritePlace(6, "菇", q)), result.places)
        assertEquals(listOf(spot), result.mushrooms)
    }
}
