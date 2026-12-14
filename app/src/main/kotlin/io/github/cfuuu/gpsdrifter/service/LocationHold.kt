package io.github.cfuuu.gpsdrifter.service

import android.os.Handler
import io.github.cfuuu.gpsdrifter.simulation.DriftEngine
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.LocationSample

/**
 * 停止模擬後停在最後的模擬點：每 [intervalMs] 送出一次原地微抖動的位置（[push]），
 * 並回報停留的位置（[onFix]）讓冷卻紀錄跟上；失去模擬權限時交給 [onLost]。
 */
internal class LocationHold(
    private val handler: Handler,
    private val intervalMs: Long,
    private val sigmaMeters: Double,
    private val push: (LocationSample) -> Unit,
    private val onFix: (GeoPoint) -> Unit,
    private val onLost: (SecurityException) -> Unit
) {
    private var current: Pair<GeoPoint, DriftEngine>? = null

    /** 停留中的位置；沒在停留時為 null。 */
    val point: GeoPoint? get() = current?.first

    private val tick = object : Runnable {
        override fun run() {
            val (point, drift) = current ?: return
            try {
                push(drift.next(intervalMs / MILLIS_PER_SECOND))
                onFix(point)
                handler.postDelayed(this, intervalMs)
            } catch (e: SecurityException) {
                onLost(e)
            }
        }
    }

    fun start(point: GeoPoint) {
        handler.removeCallbacks(tick)
        current = point to DriftSpec.Stationary(point, sigmaMeters).createEngine()
        handler.post(tick)
    }

    fun cancel() {
        handler.removeCallbacks(tick)
        current = null
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000.0
    }
}
