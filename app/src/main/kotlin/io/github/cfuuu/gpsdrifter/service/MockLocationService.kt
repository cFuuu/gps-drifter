package io.github.cfuuu.gpsdrifter.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Rect
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.health.StepLog
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.track.TrackLog
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.JoystickDrift
import io.github.cfuuu.gpsdrifter.simulation.LeadInDrift
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.simulation.PausableDrift
import io.github.cfuuu.gpsdrifter.simulation.RouteOptions
import io.github.cfuuu.gpsdrifter.simulation.RouteResume
import io.github.cfuuu.gpsdrifter.simulation.StepCounter
import io.github.cfuuu.gpsdrifter.simulation.TimeSpan
import io.github.cfuuu.gpsdrifter.simulation.routeEngine
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val KMH_PER_MPS = 3.6

/** Foreground service that pushes a mock location each second from a drift engine until stopped. */
class MockLocationService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var controller: MockLocationController? = null
    private var engine: PausableDrift? = null
    private var lastTickMs = 0L

    // 停止模擬後停在最後的模擬點持續送出，直到使用者選擇回到真實位置。
    private val hold by lazy {
        LocationHold(
            handler,
            PUSH_INTERVAL_MS,
            HOLD_SIGMA_METERS,
            push = { sample -> controller?.push(sample) },
            onFix = { point -> tracker.recordFix(point, SystemClock.elapsedRealtime()) },
            onLost = { e -> fail(MockLocationStatus.NeedsMockApp, e) }
        )
    }

    // 畫面進度、冷卻時間用的最後位置紀錄，以及種花分析用的軌跡
    private val trackLog by lazy { TrackLog(this) }
    private val tracker by lazy { SessionTracker(CooldownStore(this), trackLog) }
    private val joystick by lazy { JoystickOverlay(this) }

    private val notifications by lazy { ServiceNotifications(this) }

    // 懸浮控制窗：開始時依設定與權限決定要不要顯示。
    private val overlay by lazy { ControlOverlay(this, overlayActions) }
    private var showOverlay = false

    /** 目前設定的速度（km/h）；原地停留時為 null。 */
    private var targetKmh: Double? = null

    /** 執行中的路線（路徑點與巡邏方式），隨狀態一起給畫面；中途換路線時更新。 */
    private var liveRoute: MockLocationStatus.LiveRoute? = null

    /** 最後一次從懸浮窗調的速度，App 回到前景時用來同步速度滑桿。 */
    private var overlaySpeedKmh: Double? = null

    private val overlayActions = object : OverlayActions {
        override fun togglePause() = this@MockLocationService.togglePause()
        override fun continueRoute() {
            engine?.moving?.routeEngine?.continueFromStop()
            notifications.cancelArrival()
        }
        override fun stop() = onStop()
        override fun stepSpeed(faster: Boolean) {
            val current = targetKmh ?: return
            val step = if (current >= FAST_STEP_FROM_KMH) FAST_SPEED_STEP_KMH else SPEED_STEP_KMH
            val next = (current + if (faster) step else -step).coerceIn(MIN_KMH, MAX_KMH)
            if (engine?.setSpeed(next / KMH_PER_MPS) == true) {
                targetKmh = next
                overlaySpeedKmh = next
            }
        }
        override fun recordMushroom() = mushroomCapture.onRecordTapped()
        override fun resolveMushroom(add: Boolean) = mushroomCapture.resolve(add)
    }

    /** 抵達各點與跑完全程的通知。 */
    private val routeNotifier by lazy { RouteNotifier(notifications) }

    /** 靠近蘑菇點的提醒。 */
    private val mushroomNotifier by lazy { MushroomNotifier(this) }

    // 懸浮窗的「記錄蘑菇」：擷取畫面辨識剩餘時間。
    private val mushroomCapture: MushroomCapture by lazy { MushroomCapture(this, ioScope, captureHost) }
    private val captureHost: CaptureHost = object : CaptureHost {
        override fun position(): GeoPoint? = (MockLocationState.status as? MockLocationStatus.Running)?.point
        override fun overlayBounds(): Rect? = overlay.bounds()
        override fun setCapturing(capturing: Boolean): Boolean = promoteForeground(capturing)
        override fun onMushroomsChanged(): Unit = mushroomNotifier.reload(ioScope)
    }

    // 停留中通知上的「回到真實位置」：位置會跳回時先請使用者再按一次確認
    private val stopRequests by lazy {
        StopRequestHandler(this, handler) { text -> notifications.showHolding(text) }
    }

    private var stepSync: StepSync? = null

    // 已寫入的步數時段，手動補登時用來避開重疊
    private val stepLog by lazy { StepLog(this) }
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
                val route = current.moving.routeEngine
                route?.let { routeNotifier.update(it, current.isPaused) }
                mushroomNotifier.update(sample.point, System.currentTimeMillis())
                val status = MockLocationStatus.Running(
                    sample.point,
                    current.isPaused,
                    stepsWritten,
                    progress,
                    waiting = route?.isWaiting == true,
                    returning = route?.isReturning == true,
                    canReturn = route?.canReturn == true,
                    overlaySpeedKmh = overlaySpeedKmh,
                    bearingDegrees = current.movingBearingDegrees,
                    route = liveRoute
                )
                MockLocationState.status = status
                if (showOverlay) {
                    overlay.update(
                        status,
                        targetKmh,
                        AppVisibility.foreground,
                        mushroomNotifier.soonest(System.currentTimeMillis()),
                        mushroomCapture.ui()
                    )
                }
            } catch (e: SecurityException) {
                fail(MockLocationStatus.NeedsMockApp, e)
                return
            }
            if (now - lastFlushMs >= STEP_FLUSH_INTERVAL_MS) {
                flushSteps()
                // 軌跡在背景寫入，和步數同一個節奏。
                trackLog.flushIn(ioScope)
                mushroomNotifier.reload(ioScope)
            }
            handler.postDelayed(this, PUSH_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> onStop()
            // 停留中直接開始新的模擬：收掉停留，沿用同一個 controller，不先解除模擬。
            ACTION_START -> {
                hold.cancel()
                handleStart(intent)
            }
            ACTION_TOGGLE_PAUSE -> togglePause()
            // 模擬中改速度；原地停留的引擎不會移動，PausableDrift 會直接忽略。
            ACTION_SET_SPEED -> intent.getDoubleExtra(EXTRA_SPEED_MPS, 0.0)
                .takeIf { it > 0.0 && it.isFinite() }
                ?.let { mps -> if (engine?.setSpeed(mps) == true) targetKmh = mps * KMH_PER_MPS }
            // 抵達路徑點後停下等待時，從通知或畫面按「繼續」。
            ACTION_CONTINUE -> overlayActions.continueRoute()
            ACTION_CAPTURE_GRANTED -> IntentCompat.getParcelableExtra(intent, EXTRA_CAPTURE_DATA, Intent::class.java)
                ?.let { mushroomCapture.onGranted(intent.getIntExtra(EXTRA_CAPTURE_CODE, 0), it) }
            ACTION_CAPTURE_DENIED -> mushroomCapture.onDenied()
            ACTION_TOGGLE_RETURN -> toggleReturn(engine)
            // 模擬中換路線選項；不再等待時一併收掉抵達通知。
            ACTION_SET_ROUTE_OPTIONS -> if (applyRouteOptions(engine, intent)) notifications.cancelArrival()
            // 暫停中編輯路徑點後換上新路線；舊路線的抵達或完成通知一併收掉。
            ACTION_REPLACE_ROUTE -> replaceRoute(engine, intent) { route ->
                liveRoute = route
                routeNotifier.reset()
                notifications.cancelArrival()
                notifications.showRunning(engine?.isPaused == true)
            }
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
                ServiceNotifications.RUNNING_ID,
                notifications.running(paused = false),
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
        targetKmh = spec.speedKmh()
        overlaySpeedKmh = null
        showOverlay = intent.getBooleanExtra(EXTRA_OVERLAY, false) && overlay.show()
        routeNotifier.reset()
        mushroomNotifier.reset()
        mushroomNotifier.reload(ioScope)
        notifications.cancelArrival()
        val initialProgress = tracker.start(spec)
        lastTickMs = SystemClock.elapsedRealtime()
        liveRoute = (spec as? DriftSpec.Route)?.liveRoute()
        MockLocationState.status = MockLocationStatus.Running(anchor, progress = initialProgress, route = liveRoute)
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
        notifications.showRunning(current.isPaused)
    }

    /**
     * 「停止」：模擬中先結束這次模擬但不解除定位模擬，位置停在最後的模擬點持續送出；
     * 停留中再按才回到真實位置（會跳回時需再確認）。
     */
    private fun onStop() {
        if (hold.point != null) {
            if (stopRequests.onStopRequested()) stopSelf()
            return
        }
        val point = (MockLocationState.status as? MockLocationStatus.Running)?.point
        if (engine == null || point == null) {
            stopSelf()
            return
        }
        handler.removeCallbacks(pushTick)
        flushSteps()
        trackLog.flushIn(ioScope)
        mushroomCapture.stop(keepForeground = true)
        stepCounter = null
        stepSync = null
        countsSteps = false
        engine = null
        liveRoute = null
        targetKmh = null
        overlaySpeedKmh = null
        joystick.hide()
        overlay.hide()
        showOverlay = false
        notifications.cancelArrival()
        stopRequests.cancel()
        MockLocationState.status = MockLocationStatus.Holding(point)
        notifications.showHolding()
        hold.start(point)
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
                stepLog.record(TimeSpan(since.toEpochMilli(), until.toEpochMilli()))
                handler.post { stepsWritten += steps }
            } else {
                Log.w(TAG, "step write skipped or failed ($steps steps lost)")
            }
        }
    }

    /** 開始或結束擷取畫面：前景服務類型加上或拿掉 mediaProjection（擷取前必須先加上）。 */
    @SuppressLint("InlinedApi") // 常數會被內嵌；ServiceCompat 在 API 29 以下忽略類型。
    private fun promoteForeground(capturing: Boolean): Boolean {
        val projection = if (capturing) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
        return try {
            ServiceCompat.startForeground(
                this,
                ServiceNotifications.RUNNING_ID,
                notifications.running(engine?.isPaused == true),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or projection
            )
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "cannot switch foreground type", e)
            false
        } catch (e: IllegalStateException) {
            Log.w(TAG, "cannot switch foreground type", e)
            false
        }
    }

    private fun fail(status: MockLocationStatus, cause: Throwable?) {
        Log.w(TAG, "stopping: $status", cause)
        MockLocationState.status = status
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(pushTick)
        mushroomCapture.stop(keepForeground = false)
        hold.cancel()
        flushSteps()
        // 停止時直接寫入，畫面接著讀取時才看得到最後一段。
        trackLog.flush()
        stopRequests.cancel()
        joystick.hide()
        overlay.hide()
        notifications.cancelArrival()
        tracker.recordStop()
        controller?.stop()
        controller = null
        engine = null
        // Keep an error visible to the UI; only a clean run goes back to Stopped.
        val status = MockLocationState.status
        if (status is MockLocationStatus.Running || status is MockLocationStatus.Holding) {
            MockLocationState.status = MockLocationStatus.Stopped
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MockLocationService"
        private const val PUSH_INTERVAL_MS = 1_000L
        private const val STEP_FLUSH_INTERVAL_MS = 30_000L
        private const val HOLD_SIGMA_METERS = 1.0
        private const val SPEED_STEP_KMH = 1.0
        private const val FAST_SPEED_STEP_KMH = 5.0
        private const val FAST_STEP_FROM_KMH = 20.0
        private const val MIN_KMH = 1.0
        private const val MAX_KMH = 80.0

        internal const val ACTION_START = "io.github.cfuuu.gpsdrifter.action.START"
        internal const val ACTION_STOP = "io.github.cfuuu.gpsdrifter.action.STOP"
        internal const val ACTION_TOGGLE_PAUSE = "io.github.cfuuu.gpsdrifter.action.TOGGLE_PAUSE"
        internal const val ACTION_CONTINUE = "io.github.cfuuu.gpsdrifter.action.CONTINUE"
        private const val ACTION_TOGGLE_RETURN = "io.github.cfuuu.gpsdrifter.action.TOGGLE_RETURN"
        private const val ACTION_SET_SPEED = "io.github.cfuuu.gpsdrifter.action.SET_SPEED"
        private const val ACTION_SET_ROUTE_OPTIONS = "io.github.cfuuu.gpsdrifter.action.SET_ROUTE_OPTIONS"
        private const val EXTRA_SPEED_MPS = "speed_mps"
        private const val EXTRA_STEP_SYNC = "step_sync"
        private const val EXTRA_STRIDE = "stride"
        private const val EXTRA_OVERLAY = "overlay"
        private const val ACTION_REPLACE_ROUTE = "io.github.cfuuu.gpsdrifter.action.REPLACE_ROUTE"
        private const val ACTION_CAPTURE_GRANTED = "io.github.cfuuu.gpsdrifter.action.CAPTURE_GRANTED"
        private const val ACTION_CAPTURE_DENIED = "io.github.cfuuu.gpsdrifter.action.CAPTURE_DENIED"
        private const val EXTRA_CAPTURE_CODE = "capture_code"
        private const val EXTRA_CAPTURE_DATA = "capture_data"
        internal const val EXTRA_LEAD_IN = "lead_in"
        internal const val EXTRA_JOIN_OFFSET = "join_offset"

        /** 使用者允許擷取畫面：把系統給的結果交給執行中的服務。 */
        internal fun captureGranted(context: Context, resultCode: Int, data: Intent) {
            context.startService(
                Intent(context, MockLocationService::class.java)
                    .setAction(ACTION_CAPTURE_GRANTED)
                    .putExtra(EXTRA_CAPTURE_CODE, resultCode)
                    .putExtra(EXTRA_CAPTURE_DATA, data)
            )
        }

        internal fun captureDenied(context: Context) {
            context.startService(Intent(context, MockLocationService::class.java).setAction(ACTION_CAPTURE_DENIED))
        }

        /** Must be called while the app is visible (Android restricts starting foreground services from the background). */
        fun start(
            context: Context,
            spec: DriftSpec,
            stepSync: Boolean = false,
            strideMeters: Double = StepCounter.DEFAULT_STRIDE_METERS,
            overlay: Boolean = false
        ) {
            val intent = DriftSpecIntent.write(
                Intent(context, MockLocationService::class.java).setAction(ACTION_START),
                spec
            ).putExtra(EXTRA_STEP_SYNC, stepSync)
                .putExtra(EXTRA_STRIDE, strideMeters)
                .putExtra(EXTRA_OVERLAY, overlay)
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

        /** 模擬進行中換路線選項（速度浮動、停留、圈數）；沒在模擬時服務不會被啟動。 */
        fun setRouteOptions(context: Context, options: RouteOptions) {
            if (MockLocationState.status !is MockLocationStatus.Running) return
            context.startService(
                DriftSpecIntent.writeOptions(
                    Intent(context, MockLocationService::class.java).setAction(ACTION_SET_ROUTE_OPTIONS),
                    options
                )
            )
        }

        /**
         * 暫停中換上新路線 [spec]：從這一圈的 [joinOffsetMeters] 處接上，已完成的圈數沿用；
         * [leadIn] 是從目前位置到接上點的連接路（不需要時為空）。
         */
        fun replaceRoute(context: Context, spec: DriftSpec.Route, leadIn: List<GeoPoint>, joinOffsetMeters: Double) {
            if (MockLocationState.status !is MockLocationStatus.Running) return
            val intent = DriftSpecIntent.write(
                Intent(context, MockLocationService::class.java).setAction(ACTION_REPLACE_ROUTE),
                spec
            ).putExtra(EXTRA_LEAD_IN, DriftSpecIntent.flatten(leadIn))
                .putExtra(EXTRA_JOIN_OFFSET, joinOffsetMeters)
            context.startService(intent)
        }

        /** 抵達路徑點後停下等待時，繼續往下一點走。 */
        fun continueRoute(context: Context) {
            context.startService(Intent(context, MockLocationService::class.java).setAction(ACTION_CONTINUE))
        }

        /** 路線模擬中沿原路返回起點；返回中再呼叫則取消。 */
        fun toggleReturn(context: Context) {
            if (MockLocationState.status !is MockLocationStatus.Running) return
            context.startService(Intent(context, MockLocationService::class.java).setAction(ACTION_TOGGLE_RETURN))
        }

        /** 停止這次模擬：位置停在最後的模擬點，不跳回真實位置（見 [release]）。 */
        fun stop(context: Context) {
            if (MockLocationState.status !is MockLocationStatus.Running) return
            context.startService(Intent(context, MockLocationService::class.java).setAction(ACTION_STOP))
        }

        /** 完全解除定位模擬，位置回到真實位置。 */
        fun release(context: Context) {
            context.stopService(Intent(context, MockLocationService::class.java))
        }
    }
}

/** 設定的移動速度（km/h）；原地停留不移動，回傳 null。 */
private fun DriftSpec.speedKmh(): Double? = when (this) {
    is DriftSpec.Stationary -> null
    is DriftSpec.Wander -> speedMetersPerSecond * KMH_PER_MPS
    is DriftSpec.Route -> speedMetersPerSecond * KMH_PER_MPS
    is DriftSpec.Joystick -> maxSpeedMetersPerSecond * KMH_PER_MPS
}

/** 原路返回起點，返回中再按則取消；畫面狀態立刻更新，不等下一次推送位置。 */
private fun toggleReturn(engine: PausableDrift?) {
    val route = engine?.moving?.routeEngine ?: return
    route.isReturning = !route.isReturning
    val status = MockLocationState.status
    if (status is MockLocationStatus.Running) {
        MockLocationState.status = status.copy(returning = route.isReturning, canReturn = route.canReturn)
    }
}

/** 把 Intent 裡的新路線選項套到執行中的路線引擎；回傳是否因此結束了「停下等待」。 */
private fun applyRouteOptions(engine: PausableDrift?, intent: Intent): Boolean {
    val route = engine?.moving?.routeEngine
    val options = try {
        DriftSpecIntent.readOptions(intent)
    } catch (e: IllegalArgumentException) {
        Log.w("MockLocationService", "invalid route options", e)
        null
    }
    if (route == null || options == null) return false
    val wasWaiting = route.isWaiting
    route.updateOptions(options)
    return wasWaiting && !route.isWaiting
}

private fun DriftSpec.Route.liveRoute() =
    MockLocationStatus.LiveRoute(options.stops.ifEmpty { waypoints }, mode == PatrolMode.PING_PONG)

/**
 * 把執行中的路線換成 Intent 裡的新路線：沿用已完成的圈數，從指定位置接上，需要時先走連接路。
 * 換好後以新路線的資訊呼叫 [onReplaced]；不是路線模擬或內容不合理時不換。
 */
private fun replaceRoute(engine: PausableDrift?, intent: Intent, onReplaced: (MockLocationStatus.LiveRoute) -> Unit) {
    val spec = DriftSpecIntent.read(intent) as? DriftSpec.Route
    val laps = engine?.moving?.routeEngine?.lapsCompleted
    if (engine == null || spec == null || laps == null) return
    try {
        val resume = RouteResume(laps, intent.getDoubleExtra(MockLocationService.EXTRA_JOIN_OFFSET, 0.0))
        val route = spec.copy(options = spec.options.copy(resume = resume)).createEngine()
        val leadIn = DriftSpecIntent.unflatten(
            intent.getDoubleArrayExtra(MockLocationService.EXTRA_LEAD_IN) ?: DoubleArray(0)
        )
        engine.moving = LeadInDrift(leadIn, route, spec.speedMetersPerSecond)
        onReplaced(spec.liveRoute())
    } catch (e: IllegalArgumentException) {
        Log.w("MockLocationService", "invalid replacement route", e)
    }
}
