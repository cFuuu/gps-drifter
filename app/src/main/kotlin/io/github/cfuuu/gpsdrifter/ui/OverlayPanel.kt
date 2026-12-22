package io.github.cfuuu.gpsdrifter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.ui.map.DragHandle
import io.github.cfuuu.gpsdrifter.ui.map.SheetHeights
import io.github.cfuuu.gpsdrifter.ui.map.SheetLevel
import io.github.cfuuu.gpsdrifter.ui.map.SheetScrollConnection
import io.github.cfuuu.gpsdrifter.ui.map.SheetState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** 近全開時面板上緣與狀態列之間留的地圖。 */
private val FULL_TOP_GAP = 8.dp
private val PANEL_CORNER = 24.dp
private val PANEL_ELEVATION = 12.dp
private const val HALF_FRACTION = 0.5f

/**
 * 蓋在地圖上的分頁面板（比照 Google Maps 的個人中心）：停在近全開（[SheetLevel.FULL]）或半開
 * （[SheetLevel.HALF]），收到底（[SheetLevel.PEEK]，高度 0）就呼叫 [onClosed]。
 * 一出現就停在 [state] 的層級（比照 Google Maps，切換分頁不播動畫）；拖到底或對 [state] 呼叫 settle(PEEK) 時關閉。
 * 握把可拖曳、點一下在半開與近全開間切換；內容的捲動與面板高度接在一起（先拉高面板再捲動）。
 * [content] 拿到的 Modifier 掛上去即可拖曳面板（例如分頁列）。[bottomInset] 是面板下方已被底部列佔用的高度，
 * 鍵盤只有超過這段才需要讓位；鍵盤一開就升到近全開。
 */
@Composable
internal fun OverlayPanel(
    state: SheetState,
    bottomInset: Dp,
    onClosed: () -> Unit,
    content: @Composable ColumnScope.(dragArea: Modifier) -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(state) {
        snapshotFlow { state.level == SheetLevel.PEEK && state.heightPx < 1f }.first { it }
        closed()
    }
    val imeOverlapPx = (WindowInsets.ime.getBottom(density) - with(density) { bottomInset.toPx() }).coerceAtLeast(0f)
    val keyboardShown = imeOverlapPx > 0f
    LaunchedEffect(keyboardShown) {
        if (keyboardShown && state.level != SheetLevel.PEEK) state.settle(SheetLevel.FULL, scope)
    }

    val statusTop = WindowInsets.statusBars.getTop(density)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val containerPx = constraints.maxHeight.toFloat()
        val full = (containerPx - statusTop - with(density) { FULL_TOP_GAP.toPx() }).coerceAtLeast(0f)
        val levels = SheetHeights(0f, (containerPx * HALF_FRACTION).coerceAtMost(full), full)
        state.updateHeights(levels)
        val dragState = rememberDraggableState { state.dragBy(it) }
        // 同一個 Modifier 物件傳給內容，內容才不會因為參數變了而重組。
        val drag = remember(dragState, scope) {
            Modifier.draggable(dragState, Orientation.Vertical, onDragStopped = { state.settleFrom(it, scope) })
        }
        // 停住時排版高度就是該層級；拖曳或動畫中排版固定為近全開，只用位移跟著走，內容不必每幀重新量測與重組。
        val settled by remember(state, levels) {
            derivedStateOf { abs(state.heightPx - levels.of(state.level)) < 1f }
        }
        val layoutPx = if (settled) levels.of(state.level) else full
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(with(density) { layoutPx.toDp() })
                .offset { IntOffset(0, (layoutPx - state.heightPx).roundToInt().coerceAtLeast(0)) },
            shape = RoundedCornerShape(topStart = PANEL_CORNER, topEnd = PANEL_CORNER),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = PANEL_ELEVATION
        ) {
            Column {
                DragHandle(
                    Modifier.then(drag).clickable {
                        state.settle(if (state.level == SheetLevel.FULL) SheetLevel.HALF else SheetLevel.FULL, scope)
                    }
                )
                val scrolling = remember(state, scope) { SheetScrollConnection(state, scope) }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .nestedScroll(scrolling)
                        .padding(bottom = with(density) { imeOverlapPx.toDp() })
                ) { content(drag) }
            }
        }
    }
}
