package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random

/**
 * 由搖桿即時控制的移動：[setInput] 給方向與力道，速度會平順地加速或減速，
 * 放開搖桿就逐漸停下並原地微晃，位置不會瞬間跳動。
 */
class JoystickDrift(start: GeoPoint, private var maxSpeed: Double, random: Random = Random.Default) :
    DriftEngine,
    SpeedAdjustable {
    init {
        require(maxSpeed > 0.0 && maxSpeed.isFinite()) {
            "maxSpeed must be positive"
        }
    }

    /** 改的是推到底時的最高速度；目前速度會以固定加速度靠過去。 */
    @Synchronized
    override fun setSpeed(metersPerSecond: Double) {
        requireValidSpeed(metersPerSecond)
        maxSpeed = metersPerSecond
    }

    private val wobbleEast = MeanRevertingNoise(random, 0.0, WOBBLE_SIGMA_METERS, WOBBLE_TAU_SECONDS)
    private val wobbleNorth = MeanRevertingNoise(random, 0.0, WOBBLE_SIGMA_METERS, WOBBLE_TAU_SECONDS)
    private val accuracy = AccuracyModel(random)

    private var base = start
    private var inputEast = 0.0
    private var inputNorth = 0.0
    private var velocityEast = 0.0
    private var velocityNorth = 0.0
    private var bearing = 0.0

    /** 搖桿偏移量：[east] 向東、[north] 向北，各自在 -1..1；合力超過 1 時縮回 1。 */
    @Synchronized
    fun setInput(east: Double, north: Double) {
        val safeEast = if (east.isFinite()) east else 0.0
        val safeNorth = if (north.isFinite()) north else 0.0
        val length = hypot(safeEast, safeNorth)
        val scale = if (length > 1.0) 1.0 / length else 1.0
        inputEast = safeEast * scale
        inputNorth = safeNorth * scale
    }

    @Synchronized
    override fun next(dtSeconds: Double): LocationSample {
        requirePositiveStep(dtSeconds)
        approachTargetVelocity(dtSeconds)
        val speed = hypot(velocityEast, velocityNorth)
        if (speed > MIN_BEARING_SPEED) {
            bearing = (Math.toDegrees(atan2(velocityEast, velocityNorth)) + FULL_CIRCLE) % FULL_CIRCLE
            base = GeoMath.offset(base, speed * dtSeconds, bearing)
        }
        val east = wobbleEast.step(dtSeconds)
        val north = wobbleNorth.step(dtSeconds)
        val shown = GeoMath.offset(GeoMath.offset(base, east, EAST), north, NORTH)
        return LocationSample(shown, accuracy.next(dtSeconds), bearing, speed)
    }

    /** 速度以固定加速度靠近搖桿要求的速度，所以起步與煞車都是漸進的。 */
    private fun approachTargetVelocity(dtSeconds: Double) {
        val targetEast = inputEast * maxSpeed
        val targetNorth = inputNorth * maxSpeed
        val diffEast = targetEast - velocityEast
        val diffNorth = targetNorth - velocityNorth
        val gap = hypot(diffEast, diffNorth)
        val maxChange = ACCELERATION * dtSeconds
        if (gap <= maxChange) {
            velocityEast = targetEast
            velocityNorth = targetNorth
        } else {
            velocityEast += diffEast / gap * maxChange
            velocityNorth += diffNorth / gap * maxChange
        }
    }
}

private const val ACCELERATION = 3.0
private const val MIN_BEARING_SPEED = 0.2
private const val WOBBLE_SIGMA_METERS = 1.0
private const val WOBBLE_TAU_SECONDS = 8.0
private const val FULL_CIRCLE = 360.0
private const val EAST = 90.0
private const val NORTH = 0.0
