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
    fun realLayoutWithHoursAndArrow() {
        // 依實機畫面版面自製：狀態列、名稱膠囊（結尾有 >）、體力、剩餘時間與工作力同一列。
        val lines = listOf(
            "22:28",
            "測試公園 >",
            "2,355,058",
            "13043",
            "剩下5 小時 0 分 56 秒",
            "大家的合計工作力",
            "一般 電蘑菇"
        )
        val screen = MushroomScreenParser.parse(lines)!!
        assertEquals(((5 * 60 + 0) * 60 + 56) * 1000L, screen.remainingMs)
        assertEquals("測試公園", screen.place)
        assertEquals("一般 電蘑菇", screen.kind)
    }

    @Test
    fun skipsStatusBarNoise() {
        // 依實機辨識結果的版面自製：狀態列被讀成夾雜字母的雜訊，名稱前後還有其他零碎文字。
        val lines = listOf(
            "N l! 84",
            "o0:262E。",
            "絲地",
            "測試公園>",
            "Greens",
            "O140,77",
            "大家的合計工作力,",
            "剩下17分40秒",
            "一般奇異蘑菇"
        )
        val screen = MushroomScreenParser.parse(lines)!!
        assertEquals((17 * 60 + 40) * 1000L, screen.remainingMs)
        assertEquals("測試公園", screen.place)
    }

    @Test
    fun noArrowFallsBackPastStatusBar() {
        val screen = MushroomScreenParser.parse(listOf("N l! 84", "00:25 9黑w", "測試公園", "剩下3分"))!!
        assertEquals("測試公園", screen.place)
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
    fun placeNamesTolerateMisreadCharacters() {
        // 實機上看到的讀錯型態：換掉一個字、多讀一個字（地名為自製）。
        val spots = mapOf(1L to "河濱綠地", 2L to "車站前廣場", 3L to "公園")
        assertEquals(1L, PlaceNames.match("河濱緣地", spots))
        assertEquals(1L, PlaceNames.match("河濱綠址地", spots))
        // 錯太多或名稱太短都不猜。
        assertNull(PlaceNames.match("河岸緣址地", spots))
        assertNull(PlaceNames.match("花園", spots))
    }

    @Test
    fun placeNamesRefuseTies() {
        val spots = mapOf(1L to "河濱綠地", 2L to "河濱緣地")
        assertNull(PlaceNames.match("河濱錄地", spots))
        assertEquals(2L, PlaceNames.match("河濱緣地", spots))
    }
}
