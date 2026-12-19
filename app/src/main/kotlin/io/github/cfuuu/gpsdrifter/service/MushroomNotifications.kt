package io.github.cfuuu.gpsdrifter.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.cfuuu.gpsdrifter.MainActivity
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.MushroomEvent
import io.github.cfuuu.gpsdrifter.simulation.MushroomTimeline

/**
 * 蘑菇點的通知（靠近、重生），用獨立頻道，使用者可以在系統設定中單獨關閉。
 * 倒數中的點另用不響鈴的頻道顯示系統倒數，到期時被同一個 id 的「已重生」取代。
 */
internal class MushroomNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** 模擬中靠近蘑菇點。 */
    fun showNearby(name: String) = show(NEARBY_ID, context.getString(R.string.mushroom_nearby_title, name), null)

    /** 蘑菇點重生；每個點一則，不互相取代。同一個點的「即將重生」提醒已過時，一併收掉。 */
    fun showRespawned(spot: MushroomSpot) {
        manager.cancel(soonId(spot.id))
        show(
            spotId(spot.id),
            context.getString(R.string.mushroom_respawn_title, spot.name),
            context.getString(R.string.mushroom_respawn_text)
        )
    }

    /**
     * 重生前提醒：還有 [seconds] 秒重生；每個點一則，響鈴。
     * 到重生時刻由系統自動移除，App 被系統結束、沒收到重生事件時也不會殘留。
     */
    fun showSoon(spot: MushroomSpot, seconds: Long) = show(
        soonId(spot.id),
        context.getString(R.string.mushroom_soon_respawn, spot.name, leadText(context, seconds)),
        null,
        timeoutMs = seconds * MILLIS_PER_SECOND
    )

    /** 倒數中的點：系統一律倒數到重生時刻 [respawnAtMs]，文字依下一個事件 [event] 標出戰鬥中或等待重生。 */
    fun showCountdown(spot: MushroomSpot, event: MushroomEvent, respawnAtMs: Long) {
        manager.createNotificationChannel(
            NotificationChannel(
                TIMER_CHANNEL,
                context.getString(R.string.mushroom_timer_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val text = if (event == MushroomEvent.BATTLE_END) {
            R.string.mushroom_countdown_battle
        } else {
            R.string.mushroom_countdown_respawn
        }
        val notification = Notification.Builder(context, TIMER_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(spot.name)
            .setContentText(context.getString(text))
            .setContentIntent(openApp())
            .setWhen(respawnAtMs)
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

    /** [timeoutMs] 大於 0 時，通知顯示這麼久後由系統自動移除。 */
    private fun show(id: Int, title: String, text: String?, timeoutMs: Long = 0L) {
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
        if (timeoutMs > 0L) builder.setTimeoutAfter(timeoutMs)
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
        const val MILLIS_PER_SECOND = 1_000L
    }
}

/**
 * 蘑菇倒數的排程：每個點只排「下一個事件」（戰鬥結束、重生前提醒、重生）的鬧鐘，
 * 同時把倒數通知更新到下一個到期事件（不含提醒）。
 * 有「鬧鐘與提醒」權限時用精確鬧鐘，提醒準時到秒；沒有時用 [AlarmManager.setAndAllowWhileIdle]，
 * 系統省電時可能晚幾分鐘。
 * 開機後由 [MushroomRespawnReceiver] 重新排定。
 */
object MushroomAlarms {
    /** 依戰鬥結束時刻與目前的設定排定下一個事件；已重生或沒有標記就只取消鬧鐘。 */
    fun schedule(context: Context, spot: MushroomSpot) {
        val now = System.currentTimeMillis()
        val respawn = respawnMs(context)
        val due = MushroomTimeline.next(spot.clearedAtMs, respawn, now) ?: return cancelAlarm(context, spot.id)
        MushroomNotifications(context).showCountdown(spot, due.event, (spot.clearedAtMs ?: 0L) + respawn)
        val next = MushroomTimeline.next(spot.clearedAtMs, respawn, now, leadMs(context)) ?: due
        val alarm = pending(context, spot.id, next.event, spot.clearedAtMs ?: 0L)
        val manager = context.getSystemService(AlarmManager::class.java)
        if (canExact(context)) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atMs, alarm)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atMs, alarm)
        }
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

    internal fun leadMs(context: Context): Long = SettingsStore(context).mushroomLeadSeconds * MILLIS_PER_SECOND

    /** 能不能排精確鬧鐘（Android 12 以下不需要權限）。 */
    fun canExact(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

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
    private const val MILLIS_PER_SECOND = 1_000L
}

/** 收到倒數事件時更新通知或發重生通知；開機後重新排定還在倒數的蘑菇點。 */
class MushroomRespawnReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RESPAWN -> onEvent(context, intent)
            // 開機後，或使用者剛開啟／關閉精確鬧鐘權限：重新排定。
            Intent.ACTION_BOOT_COMPLETED, ACTION_EXACT_ALARM_CHANGED -> MushroomAlarms.rescheduleAll(context)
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

    // 重生前提醒：標記沒改過、還沒重生才發（鬧鐘可能因省電延後）。
    private fun remindIfDue(context: Context, intent: Intent, spot: MushroomSpot, battleEnd: Long, now: Long) {
        val event = intent.getStringExtra(EXTRA_EVENT)?.let { name ->
            MushroomEvent.entries.firstOrNull { it.name == name }
        }
        if (event == null || intent.getLongExtra(EXTRA_BATTLE_END, 0L) != battleEnd) return
        MushroomTimeline.reminderSeconds(event, battleEnd, MushroomAlarms.respawnMs(context), now)?.let { seconds ->
            MushroomNotifications(context).showSoon(spot, seconds)
        }
    }

    companion object {
        internal const val ACTION_RESPAWN = "io.github.cfuuu.gpsdrifter.action.MUSHROOM_RESPAWN"
        internal const val EXTRA_ID = "id"
        internal const val EXTRA_EVENT = "event"
        internal const val EXTRA_BATTLE_END = "battle_end"

        // AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED（API 31），寫成字串免得低版本 lint 警告。
        private const val ACTION_EXACT_ALARM_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}

/** 提前量的顯示文字：未滿 1 分鐘「N 秒」，否則「M 分」或「M 分 S 秒」。 */
internal fun leadText(context: Context, seconds: Long): String {
    val minutes = seconds / SECONDS_PER_MINUTE
    val rest = seconds % SECONDS_PER_MINUTE
    return when {
        minutes == 0L -> context.getString(R.string.duration_seconds, rest)
        rest == 0L -> context.getString(R.string.duration_minutes, minutes)
        else -> context.getString(R.string.duration_minutes_seconds, minutes, rest)
    }
}

private const val SECONDS_PER_MINUTE = 60L
