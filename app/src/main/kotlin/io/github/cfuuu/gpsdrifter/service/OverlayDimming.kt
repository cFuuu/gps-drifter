package io.github.cfuuu.gpsdrifter.service

/**
 * 懸浮控制窗的閒置淡出：收合的膠囊一段時間沒碰到就變淡；
 * 展開時（使用者正要看資訊）與需要注意的狀態不淡出。
 */
internal object OverlayDimming {
    /** 沒碰到多久後淡出。 */
    const val IDLE_MS = 3_000L

    /** 淡出後整個視窗的不透明度。 */
    const val DIMMED_ALPHA = 0.7f

    const val FULL_ALPHA = 1f

    /** 展開中、暫停、等待或停止確認中都維持不透明。 */
    fun keepOpaque(expanded: Boolean, paused: Boolean, waiting: Boolean, stopArmed: Boolean): Boolean =
        expanded || paused || waiting || stopArmed

    /** 目前應有的不透明度：距離上次碰觸超過 [IDLE_MS] 且不需維持不透明時淡出。 */
    fun alpha(nowMs: Long, lastTouchMs: Long, keepOpaque: Boolean): Float {
        val idle = nowMs - lastTouchMs >= IDLE_MS
        return if (idle && !keepOpaque) DIMMED_ALPHA else FULL_ALPHA
    }
}
