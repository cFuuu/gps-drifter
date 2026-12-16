package io.github.cfuuu.gpsdrifter.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.cfuuu.gpsdrifter.MainActivity
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.MushroomEvent
import io.github.cfuuu.gpsdrifter.simulation.MushroomTimeline
import io.github.cfuuu.gpsdrifter.simulation.TimedEvent

/**
 * 蘑菇點的通知（靠近、重生），用獨立頻道，使用者可以在系統設定中單獨關閉。
 * 倒數中的點另用不響鈴的頻道顯示系統倒數，到期時被同一個 id 的「已重生」取代。
 */
internal class MushroomNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** 模擬中靠近蘑菇點。 */
    fun showNearby(name: String) = show(NEARBY_ID, context.getString(R.string.mushroom_nearby_title, name), null)

    /** 蘑菇點重生；每個點一則，不互相取代。 */
    fun showRespawned(spot: MushroomSpot) = show(
        spotId(spot.id),
        context.getString(R.string.mushroom_respawn_title, spot.name),
        context.getString(R.string.mushroom_respawn_text)
    )

    /** 到期前提醒：[event] 是戰鬥結束或重生，還有 [minutes] 分鐘；每個點一則，響鈴。 */
    fun showSoon(spot: MushroomSpot, event: MushroomEvent, minutes: Int) {
        val title = if (event == MushroomEvent.BATTLE_END) {
            R.plurals.mushroom_soon_battle
        } else {
            R.plurals.mushroom_soon_respawn
        }
        show(soonId(spot.id), context.resources.getQuantityString(title, minutes, spot.name, minutes), null)
    }

    /** 倒數中的點：系統倒數到 [next] 的時刻，文字標出目前是戰鬥中還是等待重生。 */
    fun showCountdown(spot: MushroomSpot, next: TimedEvent) {
        manager.createNotificationChannel(
            NotificationChannel(
                TIMER_CHANNEL,
                context.getString(R.string.mushroom_timer_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val text = if (next.event == MushroomEvent.BATTLE_END) {
            R.string.mushroom_countdown_battle
        } else {
            R.string.mushroom_countdown_respawn
        }
        val notification = Notification.Builder(context, TIMER_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(spot.name)
            .setContentText(context.getString(text))
            .setContentIntent(openApp())
            .setWhen(next.atMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        manager.notify(spotId(spot.id), notification)
    }

    /** 移除該點的倒數、已重生與到期前提醒通知。 */
    fun cancelSpot(id: Long) {
        manager.cancel(spotId(id))
        manager.cancel(soonId(id))
    }

    private fun show(id: Int, title: String, text: String?) {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.mushroom_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentIntent(openApp())
            .setAutoCancel(true)
        text?.let(builder::setContentText)
        manager.notify(id, builder.build())
    }

    private fun openApp() = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun spotId(id: Long) = RESPAWN_ID_BASE + id.toInt()
    private fun soonId(id: Long) = SOON_ID_BASE + id.toInt()

    private companion object {
        const val CHANNEL = "mushroom"
        const val TIMER_CHANNEL = "mushroom_timer"
        const val NEARBY_ID = 3
        const val RESPAWN_ID_BASE = 1000
        const val SOON_ID_BASE = 1_000_000
    }
}

/**
 * 蘑菇倒數的排程：每個點只排「下一個事件」（到期前提醒、戰鬥結束、重生）的鬧鐘，
 * 同時把倒數通知更新到下一個到期事件（不含提醒）。
 * 用不需要精確鬧鐘權限的 [AlarmManager.setAndAllowWhileIdle]，系統省電時可能晚幾分鐘。
 * 開機後由 [MushroomRespawnReceiver] 重新排定。
 */
object MushroomAlarms {
    /** 依戰鬥結束時刻與目前的設定排定下一個事件；已重生或沒有標記就只取消鬧鐘。 */
    fun schedule(context: Context, spot: MushroomSpot) {
        val now = System.currentTimeMillis()
        val respawn = respawnMs(context)
        val due = MushroomTimeline.next(spot.clearedAtMs, respawn, now) ?: return cancelAlarm(context, spot.id)
        MushroomNotifications(context).showCountdown(spot, due)
        val next = MushroomTimeline.next(spot.clearedAtMs, respawn, now, leadMs(context)) ?: due
        val alarm = pending(context, spot.id, next.event, spot.clearedAtMs ?: 0L)
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atMs, alarm)
    }

    /** 依目前的重生設定重新排定所有蘑菇點（開機後、改了重生時間後；會讀檔，請在背景執行緒呼叫）。 */
    fun rescheduleAll(context: Context) = LibraryStore.read(context).mushrooms.forEach { schedule(context, it) }

    /** 取消標記或刪除：鬧鐘與倒數通知一起取消。 */
    fun cancel(context: Context, id: Long) {
        cancelAlarm(context, id)
        MushroomNotifications(context).cancelSpot(id)
    }

    private fun cancelAlarm(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))
    }

    internal fun respawnMs(context: Context): Long = SettingsStore(context).mushroomRespawnMinutes * MILLIS_PER_MINUTE

    internal fun leadMs(context: Context): Long = SettingsStore(context).mushroomLeadMinutes * MILLIS_PER_MINUTE

    // 同一個點共用一個 PendingIntent（extras 不影響比對），取消時不必知道事件種類。
    private fun pending(context: Context, id: Long, event: MushroomEvent? = null, battleEndMs: Long = 0L) =
        PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, MushroomRespawnReceiver::class.java)
                .setAction(MushroomRespawnReceiver.ACTION_RESPAWN)
                .putExtra(MushroomRespawnReceiver.EXTRA_ID, id)
                .putExtra(MushroomRespawnReceiver.EXTRA_EVENT, event?.name)
                .putExtra(MushroomRespawnReceiver.EXTRA_BATTLE_END, battleEndMs),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private const val MILLIS_PER_MINUTE = 60_000L
}

/** 收到倒數事件時更新通知或發重生通知；開機後重新排定還在倒數的蘑菇點。 */
class MushroomRespawnReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RESPAWN -> onEvent(context, intent)
            Intent.ACTION_BOOT_COMPLETED -> MushroomAlarms.rescheduleAll(context)
        }
    }

    private fun onEvent(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val spot = LibraryStore.read(context).mushrooms.firstOrNull { it.id == id } ?: return
        val battleEnd = spot.clearedAtMs ?: return // 已取消標記
        val now = System.currentTimeMillis()
        val respawn = MushroomAlarms.respawnMs(context)
        if (MushroomTimeline.next(battleEnd, respawn, now) == null) {
            MushroomNotifications(context).showRespawned(spot)
        } else {
            remindIfDue(context, intent, spot, battleEnd, now)
            // 更新倒數並排下一個事件（戰鬥剛結束、提醒過了，或期間改長了重生時間）。
            MushroomAlarms.schedule(context, spot)
        }
    }

    // 到期前提醒：標記沒改過、到期事件還沒過才發（鬧鐘可能因省電延後）。
    private fun remindIfDue(context: Context, intent: Intent, spot: MushroomSpot, battleEnd: Long, now: Long) {
        val event = intent.getStringExtra(EXTRA_EVENT)?.let { name ->
            MushroomEvent.entries.firstOrNull { it.name == name }
        }
        if (event == null || intent.getLongExtra(EXTRA_BATTLE_END, 0L) != battleEnd) return
        MushroomTimeline.reminderMinutes(event, battleEnd, MushroomAlarms.respawnMs(context), now)?.let { minutes ->
            MushroomNotifications(context).showSoon(spot, MushroomTimeline.dueOf(event), minutes)
        }
    }

    companion object {
        internal const val ACTION_RESPAWN = "io.github.cfuuu.gpsdrifter.action.MUSHROOM_RESPAWN"
        internal const val EXTRA_ID = "id"
        internal const val EXTRA_EVENT = "event"
        internal const val EXTRA_BATTLE_END = "battle_end"
    }
}
