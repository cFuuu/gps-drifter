package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.ImportedSpot
import io.github.cfuuu.gpsdrifter.data.library.Library
import io.github.cfuuu.gpsdrifter.data.library.LibraryCodec
import io.github.cfuuu.gpsdrifter.data.library.MushroomCsv
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.library.withMushrooms
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MushroomsTest {
    @Test
    fun parsesNamedAndBareLines() {
        val text = """
            name,lat,lon
            # 註解
            公園,25.03300,121.56500
            25.1, 121.6

            "車站" ，25.2,121.7
            not a point
        """.trimIndent()
        val spots = MushroomCsv.parse(text)
        assertEquals(
            listOf(
                ImportedSpot("公園", GeoPoint(25.033, 121.565)),
                ImportedSpot("", GeoPoint(25.1, 121.6)),
                ImportedSpot("車站", GeoPoint(25.2, 121.7))
            ),
            spots
        )
    }

    @Test
    fun ignoresLeadingByteOrderMark() {
        assertEquals(listOf(ImportedSpot("A", GeoPoint(1.0, 2.0))), MushroomCsv.parse("\uFEFFA,1.0,2.0"))
    }

    @Test
    fun skipsOutOfRangeCoordinates() {
        assertTrue(MushroomCsv.parse("壞點,95.0,121.0").isEmpty())
    }

    @Test
    fun importFillsBlankNamesAndUsesFreshIds() {
        val base = Library(places = listOf(FavoritePlace(5, "家", GeoPoint(0.0, 0.0))))
        val result = base.withMushrooms(
            listOf(ImportedSpot("", GeoPoint(1.0, 1.0)), ImportedSpot("A", GeoPoint(2.0, 2.0)))
        ) { "蘑菇 $it" }
        assertEquals(listOf("蘑菇 1", "A"), result.mushrooms.map { it.name })
        assertEquals(listOf(6L, 7L), result.mushrooms.map { it.id })
    }

    @Test
    fun codecRoundTripsMushrooms() {
        val library = Library(
            mushrooms = listOf(
                MushroomSpot(1, "A", GeoPoint(25.0, 121.0)),
                MushroomSpot(2, "B", GeoPoint(-33.5, -70.6), clearedAtMs = 1_700_000_000_000L)
            )
        )
        assertEquals(library, LibraryCodec.decode(LibraryCodec.encode(library)))
    }

    @Test
    fun oldJsonWithoutMushroomsDecodesToEmpty() {
        assertEquals(emptyList<MushroomSpot>(), LibraryCodec.decode("""{"places":[]}""").mushrooms)
    }
}
