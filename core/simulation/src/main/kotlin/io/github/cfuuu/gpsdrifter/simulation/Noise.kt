package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/** Standard normal sample (Box-Muller). */
internal fun Random.nextGaussian(): Double {
    val u1 = 1.0 - nextDouble() // (0, 1], avoids ln(0)
    val u2 = nextDouble()
    return sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
}

/**
 * Ornstein-Uhlenbeck process: a random value that wanders around [mean] with standard deviation
 * [sigma] and is pulled back with time constant [tauSeconds]. Uses the exact discretisation, so
 * the result does not depend on the step size.
 */
internal class MeanRevertingNoise(
    private val random: Random,
    private var mean: Double,
    private var sigma: Double,
    private var tauSeconds: Double,
) {
    init {
        require(sigma >= 0.0) { "sigma must be >= 0" }
        require(tauSeconds > 0.0) { "tauSeconds must be > 0" }
    }

    var value: Double = mean + sigma * random.nextGaussian()
        private set

    /** 換成新的平均值與標準差（可一併換時間常數）；目前值跟著平移，偏離量依比例縮放，所以不會瞬間跳到別處。 */
    fun retarget(newMean: Double, newSigma: Double, newTauSeconds: Double = tauSeconds) {
        require(newSigma >= 0.0) { "sigma must be >= 0" }
        require(newTauSeconds > 0.0) { "tauSeconds must be > 0" }
        val offset = value - mean
        value = newMean + if (sigma > 0.0) offset * newSigma / sigma else 0.0
        mean = newMean
        sigma = newSigma
        tauSeconds = newTauSeconds
    }

    fun step(dtSeconds: Double): Double {
        val decay = exp(-dtSeconds / tauSeconds)
        value = mean + (value - mean) * decay + sigma * sqrt(1.0 - decay * decay) * random.nextGaussian()
        return value
    }
}

/** Slowly varying reported accuracy, kept inside a believable band. */
internal class AccuracyModel(random: Random) {
    private val noise = MeanRevertingNoise(random, mean = 6.0, sigma = 2.0, tauSeconds = 30.0)

    fun next(dtSeconds: Double): Double = noise.step(dtSeconds).coerceIn(MIN, MAX)

    private companion object {
        const val MIN = 3.0
        const val MAX = 15.0
    }
}

internal fun requirePositiveStep(dtSeconds: Double) {
    require(dtSeconds > 0.0 && dtSeconds.isFinite()) { "dtSeconds must be a positive finite number" }
}
