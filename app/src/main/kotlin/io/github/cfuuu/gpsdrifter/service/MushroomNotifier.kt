package io.github.cfuuu.gpsdrifter.service

import android.content.Context
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.MushroomEvent
import io.github.cfuuu.gpsdrifter.simulation.MushroomTimeline
import io.github.cfuuu.gpsdrifter.simulation.ProximityGate
import io.github.cfuuu.gpsdrifter.simulation.Respawn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 模擬中靠近蘑菇點時發提醒；還在重生倒數中的點不提醒。
 * 蘑菇點與設定可能在畫面上被修改，由服務定期呼叫 [reload] 重新讀取。
 * [update] 與 [reset] 在主執行緒呼叫，[reload] 讀完檔後也回到主執行緒更新。
 */
internal class MushroomNotifier(private val context: Context) {
    private val notifications = MushroomNotifications(context)
    private var gate = ProximityGate(SettingsStore.DEFAULT_MUSHROOM_RADIUS.toDouble())
    private var spots: List<MushroomSpot> = emptyList()
    private var respawnMs = 0L

    /** 開始新的一次模擬時歸零。 */
    fun reset() = gate.reset()

    /** 在背景讀取蘑菇點清單與設定；半徑改變時重建判斷（可能再提醒一次已在範圍內的點）。 */
    fun reload(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            val latest = LibraryStore.read(context).mushrooms
            val radius = SettingsStore(context).mushroomRadiusMeters.toDouble()
            val respawn = MushroomAlarms.respawnMs(context)
            withContext(Dispatchers.Main) {
                spots = latest
                respawnMs = respawn
                if (gate.enterMeters != radius) gate = ProximityGate(radius)
            }
        }
    }

    /** 每次推送位置後呼叫。 */
    fun update(position: GeoPoint, nowMs: Long) {
        if (spots.isEmpty()) return
        val ready = spots.filter { spot ->
            spot.clearedAtMs?.let { Respawn.remainingMs(it, respawnMs, nowMs) == 0L } ?: true
        }
        val entered = gate.update(position, ready.associate { it.id to it.point })
        // 同時進入多個點時只提醒最近的一個，避免一次跳出好幾則。
        val nearest = entered.firstOrNull()?.let { id -> ready.firstOrNull { it.id == id } } ?: return
        notifications.showNearby(nearest.name)
    }

    /** 最快重生的倒數中蘑菇點，給懸浮窗顯示；沒有倒數中的點為 null。剩餘時間一律算到重生。 */
    fun soonest(nowMs: Long): MushroomCountdown? = spots
        .mapNotNull { spot ->
            // next 不為 null 時 clearedAtMs 一定有值。
            val end = spot.clearedAtMs ?: 0L
            MushroomTimeline.next(spot.clearedAtMs, respawnMs, nowMs)
                ?.let { MushroomCountdown(spot.name, it.event, end + respawnMs - nowMs) }
        }
        .minByOrNull { it.remainingMs }
}

/** 懸浮窗上的蘑菇倒數：[event] 是下一個事件（戰鬥結束或重生），離重生還有 [remainingMs]。 */
internal data class MushroomCountdown(val name: String, val event: MushroomEvent, val remainingMs: Long)
