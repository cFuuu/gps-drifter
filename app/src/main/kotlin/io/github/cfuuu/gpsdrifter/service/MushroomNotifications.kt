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
import io.github.cfuuu.gpsdrifter.simulation.Respawn

/** 蘑菇點的通知（靠近、重生），用獨立頻道，使用者可以在系統設定中單獨關閉。 */
internal class MushroomNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** 模擬中靠近蘑菇點。 */
    fun showNearby(name: String) = show(NEARBY_ID, context.getString(R.string.mushroom_nearby_title, name), null)

    /** 蘑菇點重生；每個點一則，不互相取代。 */
    fun showRespawned(spot: MushroomSpot) = show(
        RESPAWN_ID_BASE + spot.id.toInt(),
        context.getString(R.string.mushroom_respawn_title, spot.name),
        context.getString(R.string.mushroom_respawn_text)
    )

    private fun show(id: Int, title: String, text: String?) {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.mushroom_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentIntent(open)
            .setAutoCancel(true)
        text?.let(builder::setContentText)
        manager.notify(id, builder.build())
    }

    private companion object {
        const val CHANNEL = "mushroom"
        const val NEARBY_ID = 3
        const val RESPAWN_ID_BASE = 1000
    }
}

/**
 * 重生提醒的排程：用不需要精確鬧鐘權限的 [AlarmManager.setAndAllowWhileIdle]，
 * 系統省電時可能晚幾分鐘。開機後由 [MushroomRespawnReceiver] 重新排定。
 */
object MushroomAlarms {
    /** 依標記時間與目前的重生設定排定（已重生或沒有標記就取消）。 */
    fun schedule(context: Context, spot: MushroomSpot) {
        val cleared = spot.clearedAtMs ?: return cancel(context, spot.id)
        val at = cleared + respawnMs(context)
        if (at <= System.currentTimeMillis()) return cancel(context, spot.id)
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, spot.id))
    }

    /** 依目前的重生設定重新排定所有蘑菇點（開機後、改了重生時間後；會讀檔，請在背景執行緒呼叫）。 */
    fun rescheduleAll(context: Context) = LibraryStore.read(context).mushrooms.forEach { schedule(context, it) }

    fun cancel(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))
    }

    internal fun respawnMs(context: Context): Long = SettingsStore(context).mushroomRespawnMinutes * MILLIS_PER_MINUTE

    private fun pending(context: Context, id: Long) = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        Intent(context, MushroomRespawnReceiver::class.java)
            .setAction(MushroomRespawnReceiver.ACTION_RESPAWN)
            .putExtra(MushroomRespawnReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private const val MILLIS_PER_MINUTE = 60_000L
}

/** 收到重生排程時發通知；開機後重新排定還在倒數的蘑菇點。 */
class MushroomRespawnReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RESPAWN -> onRespawn(context, intent.getLongExtra(EXTRA_ID, -1L))
            Intent.ACTION_BOOT_COMPLETED -> MushroomAlarms.rescheduleAll(context)
        }
    }

    private fun onRespawn(context: Context, id: Long) {
        val spot = LibraryStore.read(context).mushrooms.firstOrNull { it.id == id } ?: return
        val cleared = spot.clearedAtMs ?: return // 已取消標記
        val now = System.currentTimeMillis()
        if (Respawn.remainingMs(cleared, MushroomAlarms.respawnMs(context), now) > 0) {
            // 期間改長了重生時間：還沒到就改排新的時間。
            MushroomAlarms.schedule(context, spot)
        } else {
            MushroomNotifications(context).showRespawned(spot)
        }
    }

    companion object {
        internal const val ACTION_RESPAWN = "io.github.cfuuu.gpsdrifter.action.MUSHROOM_RESPAWN"
        internal const val EXTRA_ID = "id"
    }
}
