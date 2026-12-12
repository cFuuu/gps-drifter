package io.github.cfuuu.gpsdrifter.service

/**
 * 通知與磁貼的「兩段式停止」判斷：需要確認時，第一次請求只進入確認狀態，
 * 在 [windowMs] 內再請求一次才真的停止。純邏輯，時間由 [clock] 注入以便測試。
 */
class StopConfirmGate(private val clock: () -> Long, private val windowMs: Long = DEFAULT_WINDOW_MS) {
    private var armedAt: Long? = null

    /** 確認狀態是否仍在時限內。 */
    fun isArmed(): Boolean = armedAt?.let { clock() - it < windowMs } == true

    /** 收到一次停止請求；回傳 true 代表現在就要停止，false 代表改成等待確認。 */
    fun request(needsConfirm: Boolean): Boolean {
        val confirmed = !needsConfirm || isArmed()
        armedAt = if (confirmed) null else clock()
        return confirmed
    }

    /** 取消確認狀態（例如服務結束或重新開始模擬）。 */
    fun disarm() {
        armedAt = null
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 10_000L
    }
}
