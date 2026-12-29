package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect

private const val NANOS_PER_SECOND = 1e9f

/** 控制面板內容的捲動狀態與可見範圍（視窗座標）；清單拖曳到邊緣時用來自動捲動。 */
internal class PanelScroll(val state: ScrollState) {
    var viewport = Rect.Zero

    /**
     * 持續執行到被取消：[centerY] 回報拖曳中項目的中心，[fingerMoved] 回報手指從抓起處移動多遠（往下為正）；
     * 靠近可見範圍上下緣、而且手指是往那一邊移動時逐格捲動，實際捲動的距離交給 [onScrolled]（內容往上捲為正）。
     */
    suspend fun autoScroll(
        edgePx: Float,
        maxPxPerSecond: Float,
        centerY: () -> Float,
        fingerMoved: () -> Float,
        onScrolled: (Float) -> Unit
    ) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val ratio = autoScrollSpeed(centerY(), viewport.top, viewport.bottom, edgePx)
            val speed = towardsFinger(ratio, fingerMoved()) * maxPxPerSecond
            if (speed != 0f) onScrolled(state.scrollBy(speed * (now - last) / NANOS_PER_SECOND))
            last = now
        }
    }
}

/** 自動捲動的方向與快慢（-1..1，往下為正）：進入上下緣 [edge] 的範圍才開始，越靠近邊緣越快。 */
internal fun autoScrollSpeed(center: Float, top: Float, bottom: Float, edge: Float): Float = when {
    bottom - top <= 2 * edge -> 0f
    center < top + edge -> -((top + edge - center) / edge).coerceAtMost(1f)
    center > bottom - edge -> ((center - (bottom - edge)) / edge).coerceAtMost(1f)
    else -> 0f
}

/** 捲動方向和手指移動的方向相同才捲，在邊緣附近抓起、沒往邊緣移時不會自己捲走。 */
internal fun towardsFinger(speed: Float, fingerMoved: Float): Float = if (speed * fingerMoved > 0f) speed else 0f

/** 由控制面板提供；不在可捲動的面板裡時為 null，拖曳就不自動捲動。 */
internal val LocalPanelScroll = staticCompositionLocalOf<PanelScroll?> { null }
