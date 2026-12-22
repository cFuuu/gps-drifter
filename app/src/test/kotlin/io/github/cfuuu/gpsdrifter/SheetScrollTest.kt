package io.github.cfuuu.gpsdrifter

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import io.github.cfuuu.gpsdrifter.ui.map.SheetHeights
import io.github.cfuuu.gpsdrifter.ui.map.SheetLevel
import io.github.cfuuu.gpsdrifter.ui.map.SheetScrollConnection
import io.github.cfuuu.gpsdrifter.ui.map.SheetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Test

/** 面板內容的捲動與面板高度的銜接。 */
class SheetScrollTest {
    private val sheet = SheetState(SheetLevel.HALF).apply { updateHeights(SheetHeights(100f, 300f, 500f)) }
    private val connection = SheetScrollConnection(sheet, CoroutineScope(Job()))
    private val user = NestedScrollSource.UserInput

    @Test
    fun swipingUpGrowsTheSheetBeforeScrolling() {
        assertEquals(Offset(0f, -150f), connection.onPreScroll(Offset(0f, -150f), user))
        assertEquals(450f, sheet.heightPx, 0f)
        // 只剩 50 px 可以長高，其餘留給內容捲動。
        assertEquals(Offset(0f, -50f), connection.onPreScroll(Offset(0f, -80f), user))
        assertEquals(500f, sheet.heightPx, 0f)
    }

    @Test
    fun swipingDownScrollsContentFirst() {
        assertEquals(Offset.Zero, connection.onPreScroll(Offset(0f, 60f), user))
        assertEquals(Offset(0f, 60f), connection.onPostScroll(Offset.Zero, Offset(0f, 60f), user))
        assertEquals(240f, sheet.heightPx, 0f)
    }

    @Test
    fun flingDoesNotMoveTheSheet() {
        val fling = NestedScrollSource.SideEffect
        assertEquals(Offset.Zero, connection.onPreScroll(Offset(0f, -60f), fling))
        assertEquals(300f, sheet.heightPx, 0f)
    }
}
