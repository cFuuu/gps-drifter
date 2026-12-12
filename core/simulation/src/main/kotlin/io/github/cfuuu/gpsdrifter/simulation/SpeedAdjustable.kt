package io.github.cfuuu.gpsdrifter.simulation

/** 模擬進行中可以改速度的引擎。 */
interface SpeedAdjustable {
    /** 改成新的速度（公尺／秒，必須大於 0）；搖桿模式代表推到底時的最高速度。 */
    fun setSpeed(metersPerSecond: Double)
}

internal fun requireValidSpeed(metersPerSecond: Double) {
    require(metersPerSecond > 0.0 && metersPerSecond.isFinite()) { "speed must be a positive finite number" }
}
