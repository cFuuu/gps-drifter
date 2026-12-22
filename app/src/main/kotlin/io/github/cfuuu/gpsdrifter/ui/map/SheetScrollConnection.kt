package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope

/**
 * 讓面板內容的捲動與面板高度接在一起：往上滑先把面板拉高，拉到頂才捲動內容；
 * 往下滑先捲回內容頂端，再把面板拉低。放開手指時吸附到最近的層級。
 */
internal class SheetScrollConnection(private val sheet: SheetState, private val scope: CoroutineScope) :
    NestedScrollConnection {
    private var dragged = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) drag(available.y, source) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f) drag(available.y, source) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!dragged) return Velocity.Zero
        dragged = false
        sheet.settleFrom(available.y, scope)
        return available
    }

    /** 只跟著手指走，慣性捲動不會帶動面板；回傳面板實際用掉的距離。 */
    private fun drag(deltaY: Float, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        val before = sheet.heightPx
        sheet.dragBy(deltaY)
        val used = before - sheet.heightPx
        if (used != 0f) dragged = true
        return Offset(0f, used)
    }
}
