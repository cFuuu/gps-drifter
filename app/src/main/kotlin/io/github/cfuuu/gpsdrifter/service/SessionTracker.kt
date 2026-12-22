package io.github.cfuuu.gpsdrifter.service

import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.track.TrackLog
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.LocationSample
import io.github.cfuuu.gpsdrifter.simulation.PausableDrift
import io.github.cfuuu.gpsdrifter.simulation.routeEngine
import kotlin.math.roundToLong

/** 一次模擬的進度統計（距離、圈數）、冷卻時間用的最後位置紀錄，以及種花分析用的軌跡。 */
internal class SessionTracker(private val cooldown: CooldownStore, private val track: TrackLog) {
    private var startedAtMs = 0L
    private var distanceMeters = 0.0
    private var maxLaps = 0
    private var countsDistance = false
    private var pushedAny = false
    private var lastSimPoint: GeoPoint? = null
    private var lastFixSaveMs = 0L

    /** 開始新的一次模擬。 */
    fun start(spec: DriftSpec): MockLocationStatus.Progress {
        startedAtMs = System.currentTimeMillis()
        distanceMeters = 0.0
        maxLaps = (spec as? DriftSpec.Route)?.options?.maxLaps ?: 0
        countsDistance = spec !is DriftSpec.Stationary
        pushedAny = false
        return MockLocationStatus.Progress(startedAtMs = startedAtMs, maxLaps = maxLaps)
    }

    /** 累計走過的距離，並整理出畫面要顯示的進度。 */
    fun progress(previous: GeoPoint?, sample: LocationSample, current: PausableDrift): MockLocationStatus.Progress {
        val moving = !current.isPaused && sample.speedMetersPerSecond > 0.0
        if (previous != null && moving && countsDistance) {
            distanceMeters += GeoMath.distanceMeters(previous, sample.point)
            track.record(sample.point, System.currentTimeMillis())
        }
        val route = current.moving.routeEngine
        // 圈數上限可能在模擬中被調整，以引擎目前生效的值為準。
        route?.let { maxLaps = it.maxLaps }
        val lap = when {
            route == null -> 0
            maxLaps > 0 -> (route.lapsCompleted + 1).coerceAtMost(maxLaps)
            else -> route.lapsCompleted + 1
        }
        return MockLocationStatus.Progress(
            startedAtMs = startedAtMs,
            distanceMeters = distanceMeters,
            speedMetersPerSecond = if (current.isPaused) 0.0 else sample.speedMetersPerSecond,
            lap = lap,
            maxLaps = maxLaps,
            finished = route?.isFinished == true,
            lapFraction = route?.let { (1 - it.lapMetersLeft / it.lapLengthMeters).toFloat() } ?: 0f,
            lapMetersLeft = route?.lapMetersLeft ?: 0.0,
            secondsLeft = route?.secondsLeft?.roundToLong()
        )
    }

    /** 每隔幾秒把最後推送的位置寫入冷卻紀錄，App 被關掉後也不會遺失。 */
    fun recordFix(point: GeoPoint, elapsedNowMs: Long) {
        pushedAny = true
        lastSimPoint = point
        if (elapsedNowMs - lastFixSaveMs >= FIX_SAVE_INTERVAL_MS) {
            lastFixSaveMs = elapsedNowMs
            cooldown.saveLastFix(point, System.currentTimeMillis())
        }
    }

    /** 停止後裝置會回報真實位置，所以最後位置改成開始前量到的真實位置；沒有紀錄就維持最後的模擬位置。 */
    fun recordStop() {
        if (!pushedAny) return
        val back = cooldown.realOrigin() ?: lastSimPoint ?: return
        cooldown.saveLastFix(back, System.currentTimeMillis())
    }

    private companion object {
        const val FIX_SAVE_INTERVAL_MS = 5_000L
    }
}
