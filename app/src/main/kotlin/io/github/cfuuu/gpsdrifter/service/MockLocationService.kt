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
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import io.github.cfuuu.gpsdrifter.MainActivity
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.JoystickDrift
import io.github.cfuuu.gpsdrifter.simulation.PausableDrift
import io.github.cfuuu.gpsdrifter.simulation.StepCounter
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Foreground service that pushes a mock location each second from a drift engine until stopped. */
class MockLocationService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var controller: MockLocationController? = null
    private var engine: PausableDrift? = null
    private var lastTickMs = 0L

    // 畫面進度與冷卻時間用的最後位置紀錄
    private val tracker by lazy { SessionTracker(CooldownStore(this)) }
    private val joystick by lazy { JoystickOverlay(this) }

    // 通知上的「停止」：位置會跳回時先請使用者再按一次確認
    private val stopRequests by lazy {
        StopRequestHandler(this, handler) { text ->
            val paused = engine?.isPaused == true
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(paused, text))
        }
    }

    private var stepSync: StepSync? = null
    private var stepCounter: StepCounter? = null
    private var countsSteps = false
    private var pendingSteps = 0L
    private var pendingMeters = 0.0
    private var pendingSince: Instant = Instant.now()
    private var lastFlushMs = 0L
    private var stepsWritten = 0L

    private val pushTick = object : Runnable {
        override fun run() {
            val current = engine ?: return
            val now = SystemClock.elapsedRealtime()
            val dt = ((now - lastTickMs) / 1000.0).coerceIn(0.05, 10.0)
            lastTickMs = now
            val previous = (MockLocationState.status as? MockLocationStatus.Running)?.point
            try {
                (current.moving as? JoystickDrift)?.setInput(JoystickState.east, JoystickState.north)
                val sample = current.next(dt)
                controller?.push(sample)
                if (previous != null) countSteps(previous, sample.point, current.isPaused)
                val progress = tracker.progress(previous, sample, current)
                tracker.recordFix(sample.point, now)
                MockLocationState.status =
                    MockLocationStatus.Running(sample.point, current.isPaused, stepsWritten, progress)
            } catch (e: SecurityException) {
                fail(MockLocationStatus.NeedsMockApp, e)
                return
            }
            if (now - lastFlushMs >= STEP_FLUSH_INTERVAL_MS) flushSteps()
            handler.postDelayed(this, PUSH_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> if (stopRequests.onStopRequested()) stopSelf()
            ACTION_START -> handleStart(intent)
            ACTION_TOGGLE_PAUSE -> togglePause()
            // 模擬中改速度；原地停留的引擎不會移動，PausableDrift 會直接忽略。
            ACTION_SET_SPEED -> intent.getDoubleExtra(EXTRA_SPEED_MPS, 0.0)
                .takeIf { it > 0.0 && it.isFinite() }
                ?.let { engine?.setSpeed(it) }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("InlinedApi") // Constant is inlined; ServiceCompat ignores the type below API 29.
    private fun handleStart(intent: Intent) {
        stopRequests.cancel()
        val spec = DriftSpecIntent.read(intent)
        val anchor = spec?.let { DriftSpecIntent.anchor(it) }
        // startForegroundService() obliges us to call startForeground() quickly, even when about to fail.
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(paused = false),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } catch (e: Exception) {
            // e.g. SecurityException when the location permission was not granted.
            fail(MockLocationStatus.Failed(e.message), e)
            return
        }
        if (spec == null || anchor == null) {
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
            PausableDrift(spec.createEngine(), holdSigmaMeters = HOLD_SIGMA_METERS)
        } catch (e: IllegalArgumentException) {
            fail(MockLocationStatus.Failed(e.message), e)
            return
        }
        if (spec is DriftSpec.Joystick && !joystick.show()) {
            fail(MockLocationStatus.Failed("overlay permission"), null)
            return
        }
        setupSteps(intent, spec)
        val initialProgress = tracker.start(spec)
        lastTickMs = SystemClock.elapsedRealtime()
        MockLocationState.status = MockLocationStatus.Running(
            anchor,
            progress = initialProgress
        )
        handler.removeCallbacks(pushTick)
        handler.post(pushTick)
    }

    private fun togglePause() {
        val current = engine ?: return
        if (current.isPaused) current.resume() else current.pause()
        val status = MockLocationState.status
        if (status is MockLocationStatus.Running) {
            MockLocationState.status = status.copy(paused = current.isPaused)
        }
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(current.isPaused))
    }

    private fun setupSteps(intent: Intent, spec: DriftSpec) {
        val enabled = intent.getBooleanExtra(EXTRA_STEP_SYNC, false)
        // A stationary spec only jitters in place, which must not be counted as walking.
        countsSteps = enabled && spec !is DriftSpec.Stationary
        stepCounter =
            if (countsSteps) {
                StepCounter(
                    intent.getDoubleExtra(EXTRA_STRIDE, StepCounter.DEFAULT_STRIDE_METERS)
                )
            } else {
                null
            }
        stepSync = if (countsSteps) StepSync(this) else null
        pendingSteps = 0
        pendingMeters = 0.0
        stepsWritten = 0
        pendingSince = Instant.now()
        lastFlushMs = SystemClock.elapsedRealtime()
    }

    private fun countSteps(
        from: io.github.cfuuu.gpsdrifter.simulation.GeoPoint,
        to: io.github.cfuuu.gpsdrifter.simulation.GeoPoint,
        paused: Boolean
    ) {
        val counter = stepCounter ?: return
        if (paused) return
        val meters = GeoMath.distanceMeters(from, to)
        pendingMeters += meters
        pendingSteps += counter.add(meters)
    }

    private fun flushSteps() {
        lastFlushMs = SystemClock.elapsedRealtime()
        val sync = stepSync ?: return
        val steps = pendingSteps
        val meters = pendingMeters
        val since = pendingSince
        val until = Instant.now()
        if (steps <= 0) return
        pendingSteps = 0
        pendingMeters = 0.0
        pendingSince = until
        ioScope.launch {
            if (sync.hasPermission() && sync.write(since, until, steps, meters)) {
                handler.post { stepsWritten += steps }
            } else {
                Log.w(TAG, "step write skipped or failed ($steps steps lost)")
            }
        }
    }

    private fun fail(status: MockLocationStatus, cause: Throwable?) {
        Log.w(TAG, "stopping: $status", cause)
        MockLocationState.status = status
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(pushTick)
        flushSteps()
        stopRequests.cancel()
        joystick.hide()
        tracker.recordStop()
        controller?.stop()
        controller = null
        engine = null
        // Keep an error visible to the UI; only a clean run goes back to Stopped.
        if (MockLocationState.status is MockLocationStatus.Running) {
            MockLocationState.status = MockLocationStatus.Stopped
        }
        super.onDestroy()
    }

    private fun buildNotification(paused: Boolean, warning: String? = null): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun action(requestCode: Int, name: String, label: Int) = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_notification),
            getString(label),
            PendingIntent.getService(
                this,
                requestCode,
                Intent(this, MockLocationService::class.java).setAction(name),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        ).build()
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(
                warning ?: getString(if (paused) R.string.notification_paused else R.string.notification_running)
            )
            .setContentIntent(openApp)
            .setOngoing(true)
            .addAction(action(2, ACTION_TOGGLE_PAUSE, if (paused) R.string.resume else R.string.pause))
            .addAction(action(1, ACTION_STOP, R.string.notification_stop))
            .build()
    }

    companion object {
        private const val TAG = "MockLocationService"
        private const val CHANNEL_ID = "mock_location"
        private const val NOTIFICATION_ID = 1
        private const val PUSH_INTERVAL_MS = 1_000L
        private const val STEP_FLUSH_INTERVAL_MS = 30_000L
        private const val HOLD_SIGMA_METERS = 1.0

        private const val ACTION_START = "io.github.cfuuu.gpsdrifter.action.START"
        private const val ACTION_STOP = "io.github.cfuuu.gpsdrifter.action.STOP"
        private const val ACTION_TOGGLE_PAUSE = "io.github.cfuuu.gpsdrifter.action.TOGGLE_PAUSE"
        private const val ACTION_SET_SPEED = "io.github.cfuuu.gpsdrifter.action.SET_SPEED"
        private const val EXTRA_SPEED_MPS = "speed_mps"
        private const val EXTRA_STEP_SYNC = "step_sync"
        private const val EXTRA_STRIDE = "stride"

        /** Must be called while the app is visible (Android restricts starting foreground services from the background). */
        fun start(
            context: Context,
            spec: DriftSpec,
            stepSync: Boolean = false,
            strideMeters: Double = StepCounter.DEFAULT_STRIDE_METERS
        ) {
            val intent = DriftSpecIntent.write(
                Intent(context, MockLocationService::class.java).setAction(ACTION_START),
                spec
            ).putExtra(EXTRA_STEP_SYNC, stepSync).putExtra(EXTRA_STRIDE, strideMeters)
            context.startForegroundService(intent)
        }

        fun togglePause(context: Context) {
            context.startService(Intent(context, MockLocationService::class.java).setAction(ACTION_TOGGLE_PAUSE))
        }

        /** 模擬進行中改速度（公尺／秒）；沒在模擬時服務不會被啟動。 */
        fun setSpeed(context: Context, metersPerSecond: Double) {
            if (MockLocationState.status !is MockLocationStatus.Running) return
            context.startService(
                Intent(context, MockLocationService::class.java).setAction(ACTION_SET_SPEED)
                    .putExtra(EXTRA_SPEED_MPS, metersPerSecond)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MockLocationService::class.java))
        }
    }
}
