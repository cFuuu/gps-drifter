package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random

/**
 * Wraps a moving engine so it can be paused: while paused the position holds still (with tiny
 * jitter) where it stopped, and the wrapped engine's own clock does not advance.
 */
class PausableDrift(
    val moving: DriftEngine,
    private val holdSigmaMeters: Double,
    private val random: Random = Random.Default,
) : DriftEngine {
    private var last: LocationSample? = null
    private var hold: DriftEngine? = null

    val isPaused: Boolean get() = hold != null

    fun pause() {
        val at = last ?: return
        hold = StationaryDrift(at.point, holdSigmaMeters, random = random)
    }

    fun resume() {
        hold = null
    }

    /** 內層引擎能改速度就改（暫停中也會記住，繼續時生效）；回傳是否支援。 */
    fun setSpeed(metersPerSecond: Double): Boolean {
        val adjustable = moving as? SpeedAdjustable ?: return false
        adjustable.setSpeed(metersPerSecond)
        return true
    }

    override fun next(dtSeconds: Double): LocationSample {
        val sample = (hold ?: moving).next(dtSeconds)
        if (hold == null) last = sample
        return sample
    }
}
