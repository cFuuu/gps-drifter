package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MushroomScreenTest {
    // 自製的詳細頁文字（不是真實截圖），由上到下。
    private val detail = listOf(
        "14:05",
        "85%",
        "測試公園",
        "12,345",
        "剩下 3分4秒",
        "一般 紅色蘑菇",
        "參加",
        "前往這裡"
    )

    @Test
    fun readsDetailPage() {
        val screen = MushroomScreenParser.parse(detail)!!
        assertEquals((3 * 60 + 4) * 1000L, screen.remainingMs)
        assertEquals("測試公園", screen.place)
        assertEquals("一般 紅色蘑菇", screen.kind)
        assertTrue(screen.hasJoin)
    }

    @Test
    fun remainingSplitAcrossLines() {
        val screen = MushroomScreenParser.parse(listOf("測試公園", "剩下", "1小時2分", "參加"))!!
        assertEquals((62 * 60) * 1000L, screen.remainingMs)
    }

    @Test
    fun keywordsSplitBySpaces() {
        val screen = MushroomScreenParser.parse(listOf("測試公園", "剩 下 3 分 4 秒", "參 加"))!!
        assertEquals((3 * 60 + 4) * 1000L, screen.remainingMs)
        assertEquals("測試公園", screen.place)
        assertTrue(screen.hasJoin)
    }

    @Test
    fun noRemainingMeansNotDetailPage() {
        assertNull(MushroomScreenParser.parse(listOf("蘑菇: 1/3", "測試公園", "12,345")))
        assertNull(MushroomScreenParser.parse(listOf("剩下", "看不懂")))
    }

    @Test
    fun missingJoinAndPlace() {
        val screen = MushroomScreenParser.parse(listOf("14:05", "剩下 45秒"))!!
        assertNull(screen.place)
        assertFalse(screen.hasJoin)
    }

    @Test
    fun placeNamesIgnoreSpacesAndWidth() {
        assertEquals("abc公園1", PlaceNames.normalize(" ＡＢＣ 公園 １ "))
        val spots = mapOf(1L to "測試公園", 2L to "車站前廣場", 3L to "公園")
        assertEquals(1L, PlaceNames.match("測試 公園", spots))
        // 沒有完全相同：只接受唯一一個互相包含的。
        assertEquals(2L, PlaceNames.match("車站前廣場A", spots))
        assertNull(PlaceNames.match("另一個公園", spots))
        assertNull(PlaceNames.match("  ", spots))
    }

    @Test
    fun gateBlocksSameSpotWithinWindow() {
        val gate = RecordGate(windowMs = 60_000L)
        assertTrue(gate.allow("測試公園", 100_000L, 0L))
        assertFalse(gate.allow("測試 公園", 100_500L, 1_500L))
        assertTrue(gate.allow("車站前廣場", 200_000L, 3_000L))
        assertTrue(gate.allow("車站前廣場", 200_000L, 64_000L))
        // 沒有名稱：看戰鬥結束時刻是否接近。
        assertTrue(gate.allow(null, 500_000L, 70_000L))
        assertFalse(gate.allow(null, 502_000L, 71_500L))
        assertTrue(gate.allow(null, 900_000L, 73_000L))
    }
}
