package io.github.cfuuu.gpsdrifter.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import io.github.cfuuu.gpsdrifter.MainActivity
import io.github.cfuuu.gpsdrifter.R
import android.os.SystemClock
import io.github.cfuuu.gpsdrifter.simulation.DriftEngine
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint

/** Foreground service that keeps pushing a mock location each second from a drift engine until stopped. */
class MockLocationService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var controller: MockLocationController? = null
    private var engine: DriftEngine? = null
    private var lastTickMs = 0L

    private val pushTick = object : Runnable {
        override fun run() {
            val current = engine ?: return
            val now = SystemClock.elapsedRealtime()
            val dt = ((now - lastTickMs) / 1000.0).coerceIn(0.05, 10.0)
            lastTickMs = now
            try {
                val sample = current.next(dt)
                controller?.push(sample)
                MockLocationState.status = MockLocationStatus.Running(sample.point)
            } catch (e: SecurityException) {
                fail(MockLocationStatus.NeedsMockApp, e)
                return
            }
            handler.postDelayed(this, PUSH_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopSelf()
            ACTION_START -> handleStart(intent)
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("InlinedApi") // Constant is inlined; ServiceCompat ignores the type below API 29.
    private fun handleStart(intent: Intent) {
        val spec = DriftSpecIntent.read(intent)
        val point = spec?.let { DriftSpecIntent.anchor(it) }
        // startForegroundService() obliges us to call startForeground() quickly, even when about to fail.
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(point),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: Exception) {
            // e.g. SecurityException when the location permission was not granted.
            fail(MockLocationStatus.Failed(e.message), e)
            return
        }
        if (spec == null || point == null) {
            fail(MockLocationStatus.Failed("invalid drift settings"), null)
            return
        }

        if (controller == null) {
            val newController = MockLocationController(this)
            try {
                newController.start()
            } catch (e: SecurityException) {
                fail(MockLocationStatus.NeedsMockApp, e)
                return
            } catch (e: Exception) {
                fail(MockLocationStatus.Failed(e.message), e)
                return
            }
            controller = newController
        }
        engine = try {
            spec.createEngine()
        } catch (e: IllegalArgumentException) {
            fail(MockLocationStatus.Failed(e.message), e)
            return
        }
        lastTickMs = SystemClock.elapsedRealtime()
        MockLocationState.status = MockLocationStatus.Running(point)
        handler.removeCallbacks(pushTick)
        handler.post(pushTick)
    }

    private fun fail(status: MockLocationStatus, cause: Throwable?) {
        Log.w(TAG, "stopping: $status", cause)
        MockLocationState.status = status
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(pushTick)
        controller?.stop()
        controller = null
        engine = null
        // Keep an error visible to the UI; only a clean run goes back to Stopped.
        if (MockLocationState.status is MockLocationStatus.Running) {
            MockLocationState.status = MockLocationStatus.Stopped
        }
        super.onDestroy()
    }

    private fun buildNotification(point: GeoPoint?): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW),
        )
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, MockLocationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = point?.let { getString(R.string.notification_text, it.latitude, it.longitude) }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_notification),
                    getString(R.string.notification_stop),
                    stop,
                ).build(),
            )
            .build()
    }

    companion object {
        private const val TAG = "MockLocationService"
        private const val CHANNEL_ID = "mock_location"
        private const val NOTIFICATION_ID = 1
        private const val PUSH_INTERVAL_MS = 1_000L

        private const val ACTION_START = "io.github.cfuuu.gpsdrifter.action.START"
        private const val ACTION_STOP = "io.github.cfuuu.gpsdrifter.action.STOP"

        /** Must be called while the app is visible (Android restricts starting foreground services from the background). */
        fun start(context: Context, spec: DriftSpec) {
            val intent = DriftSpecIntent.write(
                Intent(context, MockLocationService::class.java).setAction(ACTION_START),
                spec,
            )
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MockLocationService::class.java))
        }
    }
}
