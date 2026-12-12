package io.github.cfuuu.gpsdrifter.widget

import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.simulation.Cooldown
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.check

/** 桌面小工具「傳送」前的冷卻判斷，純邏輯以便測試。 */
internal object TeleportPlan {
    /** 從最後位置 [fix] 傳送到 [target] 還要冷卻幾秒；關閉冷卻提醒或沒有紀錄時為 0。 */
    fun remainingSeconds(cooldownEnabled: Boolean, fix: CooldownStore.Fix?, target: GeoPoint, nowMillis: Long): Long {
        if (!cooldownEnabled || fix == null) return 0L
        return Cooldown.check(fix.point, fix.atMillis, target, nowMillis).remainingSeconds
    }
}
