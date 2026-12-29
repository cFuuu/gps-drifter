package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.simulation.RouteLegs
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import kotlin.math.roundToInt

/** 每列固定高度，拖曳時才能直接由位移算出落點。 */
private val ROW_HEIGHT = 48.dp
private val BADGE_SIZE = 28.dp

/** 拖曳中的列進入面板上下緣這段距離就自動捲動，最快每秒捲這麼多。 */
private val SCROLL_EDGE = 56.dp
private val SCROLL_SPEED = 480.dp

/** 拖曳中的列與目前的位移；放開才真的換順序，過程中不會反覆重新規劃道路。 */
private class WaypointDrag(private val rowPx: Float) {
    var from by mutableIntStateOf(NONE)
        private set
    private var offsetPx by mutableFloatStateOf(0f)

    /** 手指從抓起處移動多遠，不含自動捲動補回的位移。 */
    var fingerPx = 0f
        private set

    fun start(index: Int) {
        from = index
        offsetPx = 0f
        fingerPx = 0f
    }

    fun move(deltaPx: Float) {
        fingerPx += deltaPx
        offsetPx += deltaPx
    }

    /** 內容自動捲動了 [deltaPx]，補回位移讓列留在手指下。 */
    fun scrolled(deltaPx: Float) {
        offsetPx += deltaPx
    }

    /** 拖曳中的列的中心，離清單頂端多遠。 */
    val centerPx get() = (from + HALF) * rowPx + offsetPx

    val active get() = from != NONE

    fun target(count: Int) = dropIndex(from, offsetPx, rowPx, count)

    fun stop() {
        from = NONE
        offsetPx = 0f
    }

    /** 第 [index] 列要畫在離原位多遠：拖曳中的列跟著手指，被越過的列讓出一格。 */
    fun shiftOf(index: Int, count: Int): Int {
        if (from == NONE) return 0
        val to = target(count)
        return when (index) {
            from -> offsetPx.roundToInt()
            in (from + 1)..to -> -rowPx.roundToInt()
            in to until from -> rowPx.roundToInt()
            else -> 0
        }
    }

    private companion object {
        const val NONE = -1
        const val HALF = 0.5f
    }
}

/** 從第 [from] 列拖了 [offsetPx] 後放開會落在第幾列。 */
internal fun dropIndex(from: Int, offsetPx: Float, rowPx: Float, count: Int): Int =
    (from + (offsetPx / rowPx).roundToInt()).coerceIn(0, (count - 1).coerceAtLeast(0))

/** 不用拖曳的移動方式。 */
internal enum class WaypointMove(val label: Int) {
    TOP(R.string.waypoint_top),
    UP(R.string.waypoint_up),
    DOWN(R.string.waypoint_down),
    BOTTOM(R.string.waypoint_bottom);

    /** 第 [index] 點移動後的位置；已經在頂或底、不能再移時為 null。 */
    fun target(index: Int, count: Int): Int? = when (this) {
        TOP -> 0
        UP -> index - 1
        DOWN -> index + 1
        BOTTOM -> count - 1
    }.takeIf { it in 0 until count && it != index }
}

/** 路徑點清單：編號、到下一點的距離、刪除，並可按住左側握把拖曳排序，或點一下握把選擇移動方式。[onRemove] 由地圖頁先確認再刪除。 */
@Composable
internal fun WaypointList(vm: DriftViewModel, editable: Boolean, onRemove: (Int) -> Unit) {
    val points = vm.anchors
    if (points.isEmpty()) {
        Text(stringResource(R.string.mode_hint_add_points), style = MaterialTheme.typography.bodySmall)
        return
    }
    val rowPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }
    // 路徑點一有變動就換新的拖曳狀態，舊的位移不會套到新的順序上。
    val drag = remember(points, rowPx) { WaypointDrag(rowPx) }
    val legs = remember(points, vm.roadPath, vm.mode) {
        RouteLegs.distancesToNext(points, vm.roadPath, loop = vm.mode == DriftMode.ROUTE_LOOP)
    }
    var listTop by remember { mutableFloatStateOf(0f) }
    AutoScrollWhileDragging(drag) { listTop }
    Column(modifier = Modifier.onGloballyPositioned { listTop = it.positionInWindow().y }) {
        points.indices.forEach { index ->
            val grab = Modifier.pointerInput(drag, index) {
                detectRowDrag(
                    onStart = { drag.start(index) },
                    onMove = drag::move,
                    onCancel = drag::stop,
                    onEnd = {
                        val to = drag.target(points.size)
                        drag.stop()
                        vm.reorderAnchor(index, to)
                    }
                )
            }
            WaypointRow(
                text = legText(index, points.size, legs[index]),
                number = index + 1,
                modifier = Modifier
                    .zIndex(if (drag.from == index) 1f else 0f)
                    .offset { IntOffset(0, drag.shiftOf(index, points.size)) }
                    .reorderActions(vm, index, editable),
                handle = if (editable && points.size > 1) {
                    { WaypointHandle(vm, index, modifier = grab) }
                } else {
                    null
                },
                onRemove = { onRemove(index) }.takeIf { editable }
            )
        }
    }
}

/**
 * 上下拖曳一列。開始後這根手指的事件全部吃掉，包含只有橫移或沒移動的：
 * detectVerticalDragGestures 會放過這些事件，外層的捲動容器就中途接手而拉動面板，讓落點跑掉。
 */
private suspend fun PointerInputScope.detectRowDrag(
    onStart: () -> Unit,
    onMove: (Float) -> Unit,
    onCancel: () -> Unit,
    onEnd: () -> Unit
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    var overSlop = 0f
    val first = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
        change.consume()
        overSlop = over
    } ?: return@awaitEachGesture
    onStart()
    onMove(overSlop)
    if (dragUntilUp(first.id, onMove)) onEnd() else onCancel()
}

/** 跟著 [id] 這根手指直到放開；被系統取消時回傳 false。 */
private suspend fun AwaitPointerEventScope.dragUntilUp(id: PointerId, onMove: (Float) -> Unit): Boolean {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == id }
        if (change == null || change.isConsumed) return false
        val delta = change.positionChange().y
        event.changes.forEach { it.consume() }
        if (change.changedToUpIgnoreConsumed()) return true
        onMove(delta)
    }
}

/** 拖到面板上下緣時捲動內容；列要跟著手指，所以捲了多少就把位移補回多少。[listTop] 為清單頂端的視窗座標。 */
@Composable
private fun AutoScrollWhileDragging(drag: WaypointDrag, listTop: () -> Float) {
    val panel = LocalPanelScroll.current ?: return
    val density = LocalDensity.current
    LaunchedEffect(panel, drag, drag.active) {
        if (!drag.active) return@LaunchedEffect
        val (edge, speed) = with(density) { SCROLL_EDGE.toPx() to SCROLL_SPEED.toPx() }
        panel.autoScroll(
            edge,
            speed,
            centerY = { listTop() + drag.centerPx },
            fingerMoved = { drag.fingerPx },
            onScrolled = drag::scrolled
        )
    }
}

@Composable
private fun legText(index: Int, count: Int, meters: Double?): String? = meters?.let {
    stringResource(R.string.leg_to_next, (index + 1) % count + 1, Formatting.distance(it))
}

@Composable
private fun WaypointRow(
    text: String?,
    number: Int,
    modifier: Modifier,
    handle: (@Composable () -> Unit)?,
    onRemove: (() -> Unit)?
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth().height(ROW_HEIGHT).background(scheme.surfaceContainer),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        handle?.invoke()
        Box(
            modifier = Modifier.size(BADGE_SIZE).clip(CircleShape).background(scheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Text("$number", color = scheme.onPrimary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        Text(
            text.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.waypoint_remove, number),
                    tint = scheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 左側握把：按住拖曳排序（手勢由 [modifier] 帶入），點一下開選單直接移到最上面、最下面或移一格。 */
@Composable
private fun WaypointHandle(vm: DriftViewModel, index: Int, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(
        modifier = modifier.size(ROW_HEIGHT).clickable(role = Role.Button) { open = true },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.DragHandle,
            contentDescription = stringResource(R.string.waypoint_drag, index + 1),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            WaypointMove.entries.forEach { move ->
                val to = move.target(index, vm.anchors.size)
                DropdownMenuItem(
                    text = { Text(stringResource(move.label)) },
                    enabled = to != null,
                    onClick = {
                        open = false
                        to?.let { vm.reorderAnchor(index, it) }
                    }
                )
            }
        }
    }
}

/** 不方便拖曳時（例如螢幕閱讀器）改用動作選單排序，選項和握把的選單相同。 */
@Composable
private fun Modifier.reorderActions(vm: DriftViewModel, index: Int, editable: Boolean): Modifier {
    if (!editable) return this
    val actions = WaypointMove.entries.mapNotNull { move ->
        val label = stringResource(move.label)
        move.target(index, vm.anchors.size)?.let { to -> moveAction(label) { vm.reorderAnchor(index, to) } }
    }
    return semantics(mergeDescendants = false) { customActions = actions }
}

private fun moveAction(label: String, move: () -> Unit) = CustomAccessibilityAction(label) {
    move()
    true
}
