package io.github.cfuuu.gpsdrifter.service

import android.content.Context
import android.os.Handler
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.map.Formatting

/**
 * 處理通知上的「停止」：需要提醒時先請 [showText] 換成確認文字，時限到了再換回一般文字（傳入 null）。
 */
internal class StopRequestHandler(
    private val context: Context,
    private val handler: Handler,
    private val showText: (String?) -> Unit
) {
    private val restore = Runnable { showText(null) }

    /** 回傳 true 代表服務現在就該停止。 */
    fun onStopRequested(): Boolean {
        val jump = StopGuard.pendingJump(context)
        val stopNow = StopGuard.gate.request(jump != null)
        handler.removeCallbacks(restore)
        if (!stopNow && jump != null) {
            val seconds = StopConfirmGate.DEFAULT_WINDOW_MS / MILLIS_PER_SECOND
            val distance = Formatting.distance(jump.first)
            showText(context.getString(R.string.stop_confirm_notification, distance, seconds.toString()))
            handler.postDelayed(restore, StopConfirmGate.DEFAULT_WINDOW_MS)
        }
        return stopNow
    }

    /** 服務結束或重新開始時清掉確認狀態。 */
    fun cancel() {
        handler.removeCallbacks(restore)
        StopGuard.gate.disarm()
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
