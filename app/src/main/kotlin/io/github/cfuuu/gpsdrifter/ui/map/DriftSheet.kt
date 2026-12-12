package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 底部面板的三個停靠高度。 */
enum class SheetLevel { PEEK, HALF, FULL }

/** 收合時的高度：閒置只放圖示、摘要與按鈕；模擬中還要多放幾行狀態。 */
internal val IDLE_PEEK_HEIGHT = 208.dp
internal val RUNNING_PEEK_HEIGHT = 256.dp
private val TOP_RESERVE = 80.dp
private val FLOATING_GAP = 8.dp
private val BODY_GAP = 8.dp
private val HANDLE_WIDTH = 36.dp
private val HANDLE_AREA = 24.dp
private val HANDLE_THICKNESS = 4.dp
private val SHEET_CORNER = 24.dp
private val SHEET_ELEVATION = 12.dp
private const val MAX_HALF_FRACTION = 0.62f
private const val HANDLE_ALPHA = 0.4f
private const val FLING_SECONDS = 0.15f

/** 各層級對應的面板高度（px）。 */
@Stable
data class SheetHeights(val peek: Float, val half: Float, val full: Float) {
    fun of(level: SheetLevel) = when (level) {
        SheetLevel.PEEK -> peek
        SheetLevel.HALF -> half
        SheetLevel.FULL -> full
    }

    /** 離 [height] 最近的層級。 */
    fun nearest(height: Float) = SheetLevel.entries.minBy { abs(of(it) - height) }
}

/** 面板狀態：可拖曳的高度與目前停靠層級；拖曳放開時吸附到最近層級。 */
@Stable
class SheetState(initial: SheetLevel) {
    /** 收合層級的高度，依是否正在模擬由外部設定。 */
    var peekHeight by mutableStateOf(IDLE_PEEK_HEIGHT)

    /** 面板內容（不含固定的標題與按鈕）的實際高度，用來讓展開高度貼合內容。 */
    var bodyContentPx by mutableFloatStateOf(0f)

    var level by mutableStateOf(initial)
        private set
    var heightPx by mutableFloatStateOf(0f)
        private set
    private var heights = SheetHeights(0f, 0f, 0f)
    private var job: Job? = null

    /** 容器尺寸改變時呼叫：重算各層高度並直接貼齊目前層級。 */
    fun updateHeights(newHeights: SheetHeights) {
        if (newHeights == heights) return
        heights = newHeights
        heightPx = newHeights.of(level)
    }

    fun dragBy(deltaPx: Float) {
        job?.cancel()
        heightPx = (heightPx - deltaPx).coerceIn(heights.peek, heights.full)
    }

    /** 動畫移到 [target] 層級。 */
    fun settle(target: SheetLevel, scope: CoroutineScope) {
        level = target
        job?.cancel()
        job = scope.launch { animate(heightPx, heights.of(target)) { value, _ -> heightPx = value } }
    }

    /** 放開手指：依速度（向下為正）推算落點，吸附到最近層級。 */
    fun settleFrom(velocityY: Float, scope: CoroutineScope) {
        settle(heights.nearest(heightPx - velocityY * FLING_SECONDS), scope)
    }

    /** 點一下標題列：切到下一個高度不同的層級，內容放得下時會跳過重複的全開層級。 */
    fun cycle(scope: CoroutineScope) {
        val current = heights.of(level)
        val next = (1..SheetLevel.entries.size)
            .map { SheetLevel.entries[(level.ordinal + it) % SheetLevel.entries.size] }
            .firstOrNull { abs(heights.of(it) - current) > 1f }
        settle(next ?: level, scope)
    }

    companion object {
        val Saver = Saver<SheetState, Int>(
            save = { it.level.ordinal },
            restore = { SheetState(SheetLevel.entries[it]) }
        )
    }
}

@Composable
fun rememberSheetState(initial: SheetLevel): SheetState =
    rememberSaveable(saver = SheetState.Saver) { SheetState(initial) }

/**
 * 蓋在地圖上的三段式面板：[header] 與握把可拖曳或點擊切換層級，[body] 可捲動並佔滿剩餘高度，[footer] 固定在底部
 * （收合時只剩標題與 footer）。[floating] 浮動按鈕固定在面板上緣右側，隨面板移動。
 * 面板以外的區域不攔截觸控，地圖手勢照常運作。
 */
@Composable
fun DriftSheet(
    state: SheetState,
    floating: @Composable () -> Unit,
    header: @Composable () -> Unit,
    footer: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val containerPx = with(density) { maxHeight.toPx() }
        val peek = with(density) { state.peekHeight.toPx() }
        val full = (containerPx - statusTop - with(density) { TOP_RESERVE.toPx() }).coerceAtLeast(peek)
        // 內容放得下就貼合內容的高度，放不下才用上限；內容放得下時沒有再多一個全開層級。
        val fit = peek + state.bodyContentPx + with(density) { BODY_GAP.toPx() }
        val half = fit.coerceAtMost(containerPx * MAX_HALF_FRACTION).coerceIn(peek, full)
        val fullLevel = if (fit <= half) half else full
        state.updateHeights(SheetHeights(peek, half, fullLevel))
        val sheetHeight: Dp = with(density) { state.heightPx.toDp() }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = sheetHeight + FLOATING_GAP, end = FLOATING_GAP)
        ) {
            floating()
        }
        SheetSurface(state, Modifier.align(Alignment.BottomCenter).height(sheetHeight), header, footer, body)
    }
}

@Composable
private fun SheetSurface(
    state: SheetState,
    modifier: Modifier,
    header: @Composable () -> Unit,
    footer: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 收合時只看得到圖示、摘要與按鈕。
    val showBody = state.heightPx > with(density) { state.peekHeight.toPx() } + 1f
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = SHEET_ELEVATION
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(
                modifier = Modifier
                    .draggable(
                        state = rememberDraggableState { state.dragBy(it) },
                        orientation = Orientation.Vertical,
                        onDragStopped = { state.settleFrom(it, scope) }
                    )
                    .clickable { state.cycle(scope) }
            ) {
                DragHandle()
                header()
            }
            // 收合時內容仍然排版（才量得到高度）但完全透明，不會露出一半。
            Column(modifier = Modifier.weight(1f).alpha(if (showBody) 1f else 0f)) { body() }
            footer()
        }
    }
}

@Composable
private fun DragHandle() {
    val description = stringResource(R.string.sheet_handle)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(HANDLE_AREA)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(HANDLE_WIDTH)
                .height(HANDLE_THICKNESS)
                .clip(RoundedCornerShape(HANDLE_THICKNESS))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = HANDLE_ALPHA))
        )
    }
}
