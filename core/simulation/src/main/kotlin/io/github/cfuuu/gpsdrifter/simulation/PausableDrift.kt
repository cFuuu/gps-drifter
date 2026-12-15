package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random

/**
 * Wraps a moving engine so it can be paused: while paused the position holds still (with tiny
 * jitter) where it stopped, and the wrapped engine's own clock does not advance.
 */
class PausableDrift(
    /** 內層的移動引擎；中途換路線時可換掉，暫停狀態與停住的位置保留。 */
    var moving: DriftEngine,
    private val holdSigmaMeters: Double,
    private val random: Random = Random.Default
) : DriftEngine {
    private var last: LocationSample? = null
    private var hold: DriftEngine? = null

    val isPaused: Boolean get() = hold != null

    /** 最後移動時的行進方向（暫停中是停下前的方向，不受原地晃動影響）；還沒動過為 0。 */
    val movingBearingDegrees: Double get() = last?.bearingDegrees ?: 0.0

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
