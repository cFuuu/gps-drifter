package io.github.cfuuu.gpsdrifter.service

/** 懸浮控制窗的閒置淡出：一段時間沒碰到就變淡；需要使用者注意的狀態不淡出。 */
internal object OverlayDimming {
    /** 沒碰到多久後淡出。 */
    const val IDLE_MS = 3_000L

    /** 淡出後整個視窗的不透明度。 */
    const val DIMMED_ALPHA = 0.5f

    const val FULL_ALPHA = 1f

    /**
     * 目前應有的不透明度：距離上次碰觸超過 [IDLE_MS]，且不是暫停、等待或停止確認中，就淡出。
     */
    fun alpha(nowMs: Long, lastTouchMs: Long, paused: Boolean, waiting: Boolean, stopArmed: Boolean): Float {
        val needsAttention = paused || waiting || stopArmed
        val idle = nowMs - lastTouchMs >= IDLE_MS
        return if (idle && !needsAttention) DIMMED_ALPHA else FULL_ALPHA
    }
}
