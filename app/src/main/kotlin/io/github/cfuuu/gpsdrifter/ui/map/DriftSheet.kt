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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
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

/** 還沒量到標題與底部高度前暫用的收合高度。 */
private val FALLBACK_PEEK_HEIGHT = 208.dp
private val TOP_RESERVE = 80.dp
private val FLOATING_GAP = 8.dp

/** 浮動按鈕上方空間不足時，在這段距離內淡出。 */
private val FLOATING_FADE = 24.dp
private val BODY_GAP = 8.dp
private val HANDLE_WIDTH = 36.dp
private val HANDLE_AREA = 24.dp
private val HANDLE_THICKNESS = 4.dp
private val SHEET_CORNER = 24.dp
private val SHEET_ELEVATION = 12.dp
private const val MAX_HALF_FRACTION = 0.8f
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
    /** 握把的實際高度（px）。 */
    var headerPx by mutableFloatStateOf(0f)

    /** 底部狀態與按鈕的實際高度（px）；收合高度 = 握把 + 底部，內容多一行也不會被切掉。 */
    var footerPx by mutableFloatStateOf(0f)

    /** 面板內容（不含固定的標題與按鈕）的實際高度，用來讓展開高度貼合內容。 */
    var bodyContentPx by mutableFloatStateOf(0f)

    /** 半開只顯示到內容的這個高度（px）；0 代表沒有分段，半開就貼合全部內容。 */
    var halfContentPx by mutableFloatStateOf(0f)

    var level by mutableStateOf(initial)
        private set
    var heightPx by mutableFloatStateOf(0f)
        private set
    private var heights = SheetHeights(0f, 0f, 0f)
    private var job: Job? = null

    /** 收合層級的高度（px）。 */
    private val peekPx get() = heights.peek

    /** 高過收合高度，看得到內容。 */
    val showsBody get() = heightPx > peekPx + 1f

    /** 容器或內容尺寸改變時呼叫：重算各層高度；目前層級的高度變了就中止動畫並直接貼齊，免得動畫拿舊目標覆寫回去。 */
    fun updateHeights(newHeights: SheetHeights) {
        if (newHeights == heights) return
        val targetChanged = newHeights.of(level) != heights.of(level)
        heights = newHeights
        if (targetChanged || job?.isActive != true) {
            job?.cancel()
            heightPx = newHeights.of(level)
        }
    }

    /**
     * 各層高度：展開高度貼合內容，半開最高到 [containerPx] 的 80%，全開最高到 [availablePx]（搜尋列下緣）；
     * 內容放得下時兩者相同，不會多出空白。有設 [halfContentPx] 時半開只到那裡。
     */
    fun heightsFor(peek: Float, containerPx: Float, availablePx: Float, gapPx: Float): SheetHeights {
        val limit = availablePx.coerceAtLeast(peek)
        val fit = peek + bodyContentPx + gapPx
        val halfFit = if (halfContentPx > 0f) peek + halfContentPx + gapPx else fit
        val half = halfFit.coerceAtMost(containerPx * MAX_HALF_FRACTION).coerceIn(peek, limit)
        return SheetHeights(peek, half, fit.coerceIn(half, limit))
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

/** 跟著面板上緣移動、畫在地圖上的元件：[start]、[end] 左右兩側的浮動按鈕，[notice] 其上方的提示（Snackbar）。 */
class SheetOverlay(
    val start: @Composable () -> Unit,
    val end: @Composable () -> Unit,
    val notice: @Composable () -> Unit
)

/**
 * 蓋在地圖上的三段式面板：握把可拖曳或點擊切換層級，[body] 可捲動並佔滿剩餘高度，[footer] 固定在底部
 * （收合時只剩握把與 footer，兩者都可拖曳）。浮動按鈕固定在面板上緣左右兩側，隨面板移動；
 * 面板拉高到上方放不下時淡出隱藏（不可點），以免被頂端的搜尋列蓋住。[notice]（Snackbar）放在浮動按鈕上方，
 * 不跟著隱藏。面板以外的區域不攔截觸控，地圖手勢照常運作。
 */
@Composable
fun DriftSheet(
    state: SheetState,
    overlay: SheetOverlay,
    footer: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val containerPx = with(density) { maxHeight.toPx() }
        val measured = state.headerPx > 0f && state.footerPx > 0f
        val peek = if (measured) state.headerPx + state.footerPx else with(density) { FALLBACK_PEEK_HEIGHT.toPx() }
        val available = containerPx - statusTop - with(density) { TOP_RESERVE.toPx() }
        val gap = with(density) { BODY_GAP.toPx() }
        state.updateHeights(state.heightsFor(peek, containerPx, available, gap))
        val sheetHeight: Dp = with(density) { state.heightPx.toDp() }

        // 面板上緣到搜尋列下緣的空間放不下浮動按鈕時，左右一起淡出；隱藏時不組合，按鈕也就點不到。
        var startPx by remember { mutableFloatStateOf(0f) }
        var endPx by remember { mutableFloatStateOf(0f) }
        val floatingPx = maxOf(startPx, endPx)
        val spaceAbove = containerPx - state.heightPx - statusTop - with(density) { TOP_RESERVE.toPx() }
        val floatingNeeded = floatingPx + with(density) { FLOATING_GAP.toPx() }
        val floatingAlpha = ((spaceAbove - floatingNeeded) / with(density) { FLOATING_FADE.toPx() }).coerceIn(0f, 1f)
        val floatingShown = floatingAlpha > 0f
        if (floatingShown) {
            val floating = Modifier
                .padding(bottom = sheetHeight + FLOATING_GAP, start = FLOATING_GAP, end = FLOATING_GAP)
                .alpha(floatingAlpha)
            Box(Modifier.align(Alignment.BottomStart).then(floating).onSizeChanged { startPx = it.height.toFloat() }) {
                overlay.start()
            }
            Box(Modifier.align(Alignment.BottomEnd).then(floating).onSizeChanged { endPx = it.height.toFloat() }) {
                overlay.end()
            }
        }
        val noticeBottom = sheetHeight + FLOATING_GAP +
            if (floatingShown) with(density) { floatingPx.toDp() } + FLOATING_GAP else 0.dp
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = noticeBottom, start = FLOATING_GAP, end = FLOATING_GAP)
        ) {
            overlay.notice()
        }
        SheetSurface(state, Modifier.align(Alignment.BottomCenter).height(sheetHeight), footer, body)
    }
}

@Composable
private fun SheetSurface(
    state: SheetState,
    modifier: Modifier,
    footer: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    // 收合時幾乎只有底部那一列，所以握把與底部都可以拖曳。
    val drag = Modifier.draggable(
        state = rememberDraggableState { state.dragBy(it) },
        orientation = Orientation.Vertical,
        onDragStopped = { state.settleFrom(it, scope) }
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = SHEET_ELEVATION
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            // 量測時不受面板目前高度限制（unbounded），才量得到完整高度，不會因面板太矮而越量越小。
            Column(
                modifier = Modifier
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .onSizeChanged { state.headerPx = it.height.toFloat() }
                    .then(drag)
                    .clickable { state.cycle(scope) }
            ) {
                DragHandle()
            }
            // 收合時內容仍然排版（才量得到高度）但完全透明，不會露出一半。
            val scrolling = remember(state, scope) { SheetScrollConnection(state, scope) }
            val visibility = if (state.showsBody) 1f else 0f
            Column(modifier = Modifier.weight(1f).nestedScroll(scrolling).alpha(visibility)) { body() }
            Box(
                modifier = Modifier
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .onSizeChanged { state.footerPx = it.height.toFloat() }
                    .then(drag)
            ) { footer() }
        }
    }
}

/** 面板頂端的握把；[modifier] 可掛上拖曳與點擊。 */
@Composable
internal fun DragHandle(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.sheet_handle)
    Box(
        modifier = modifier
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
