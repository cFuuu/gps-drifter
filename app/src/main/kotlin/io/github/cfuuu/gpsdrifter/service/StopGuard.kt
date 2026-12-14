package io.github.cfuuu.gpsdrifter.service

import android.content.Context
import android.os.SystemClock
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore

/** 通知與磁貼共用的停止保護：與 App 內相同的規則，決定從停留狀態回到真實位置時是否要先提醒位置會跳回。 */
internal object StopGuard {
    /** 整個行程共用一個確認狀態，通知與磁貼先後按也能互相接續。 */
    val gate = StopConfirmGate(SystemClock::elapsedRealtime)

    /** 目前回到真實位置會造成的跳回距離（公尺）與建議冷卻秒數；不需要提醒（或已關閉冷卻提醒）時為 null。 */
    fun pendingJump(context: Context): Pair<Double, Long>? {
        val enabled = SettingsStore(context).cooldownEnabled
        val point = when (val status = MockLocationState.status) {
            is MockLocationStatus.Running -> status.point
            is MockLocationStatus.Holding -> status.point
            else -> null
        }
        return if (enabled && point != null) CooldownStore(context).stopJump(point) else null
    }
}
