package io.github.cfuuu.gpsdrifter.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import io.github.cfuuu.gpsdrifter.MainActivity
import io.github.cfuuu.gpsdrifter.R

/**
 * 模擬服務的通知：常駐的執行中通知（暫停、停止），以及抵達路徑點的提醒。
 * 抵達提醒用獨立、較高重要性的頻道，使用者可以在系統設定中單獨關閉或改成靜音。
 */
internal class ServiceNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun running(paused: Boolean, warning: String? = null): Notification {
        manager.createNotificationChannel(
            NotificationChannel(
                RUNNING_CHANNEL,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val state = if (paused) R.string.notification_paused else R.string.notification_running
        val pauseLabel = if (paused) R.string.resume else R.string.pause
        return Notification.Builder(context, RUNNING_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(warning ?: context.getString(state))
            .setContentIntent(openApp())
            .setOngoing(true)
            .addAction(action(REQUEST_PAUSE, MockLocationService.ACTION_TOGGLE_PAUSE, pauseLabel))
            .addAction(action(REQUEST_STOP, MockLocationService.ACTION_STOP, R.string.notification_stop))
            .build()
    }

    fun showRunning(paused: Boolean, warning: String? = null) {
        manager.notify(RUNNING_ID, running(paused, warning))
    }

    /** 停止模擬後停在最後位置：常駐通知改成停留中，只留「回到真實位置」；[warning] 為跳回前的確認文字。 */
    fun showHolding(warning: String? = null) {
        val notification = Notification.Builder(context, RUNNING_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(warning ?: context.getString(R.string.notification_holding))
            .setContentIntent(openApp())
            .setOngoing(true)
            .addAction(action(REQUEST_STOP, MockLocationService.ACTION_STOP, R.string.notification_release))
            .build()
        manager.notify(RUNNING_ID, notification)
    }

    /** 抵達第 [number] 個路徑點（從 1 起算）；[waiting] 時附「繼續」按鈕。 */
    fun showArrival(number: Int, waiting: Boolean) {
        createArrivalChannel()
        val text = context.getString(if (waiting) R.string.arrival_waiting else R.string.arrival_passing)
        val builder = Notification.Builder(context, ARRIVAL_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.arrival_title, number))
            .setContentText(text)
            .setContentIntent(openApp())
            .setAutoCancel(true)
        if (waiting) builder.addAction(action(REQUEST_CONTINUE, MockLocationService.ACTION_CONTINUE, R.string.resume))
        manager.notify(ARRIVAL_ID, builder.build())
    }

    /**
     * 依設定跑完 [laps] 圈：發「旅程完成」通知（取代同位置的抵達通知），附「停止模擬」；
     * 常駐通知也改成已完成。位置停在終點，直到使用者停止模擬。
     */
    fun showFinished(laps: Int) {
        createArrivalChannel()
        val text = context.getString(R.string.run_finished, laps)
        val notification = Notification.Builder(context, ARRIVAL_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.finished_title))
            .setContentText(context.getString(R.string.finished_text, laps))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .addAction(action(REQUEST_FINISHED_STOP, MockLocationService.ACTION_STOP, R.string.notification_stop))
            .build()
        manager.notify(ARRIVAL_ID, notification)
        showRunning(paused = false, warning = text)
    }

    fun cancelArrival() {
        manager.cancel(ARRIVAL_ID)
    }

    // 抵達與完成共用的提醒頻道（較高重要性，可在系統設定中單獨關閉）。
    private fun createArrivalChannel() {
        manager.createNotificationChannel(
            NotificationChannel(
                ARRIVAL_CHANNEL,
                context.getString(R.string.arrival_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
    }

    private fun openApp() = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun action(requestCode: Int, name: String, label: Int) = Notification.Action.Builder(
        Icon.createWithResource(context, R.drawable.ic_notification),
        context.getString(label),
        PendingIntent.getService(
            context,
            requestCode,
            Intent(context, MockLocationService::class.java).setAction(name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    ).build()

    companion object {
        const val RUNNING_ID = 1
        private const val ARRIVAL_ID = 2
        private const val RUNNING_CHANNEL = "mock_location"
        private const val ARRIVAL_CHANNEL = "route_arrival"
        private const val REQUEST_STOP = 1
        private const val REQUEST_PAUSE = 2
        private const val REQUEST_CONTINUE = 3
        private const val REQUEST_FINISHED_STOP = 4
    }
}
