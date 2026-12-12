package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.abs
import kotlin.math.floor
import kotlin.random.Random

/** How a [RoutePatrolDrift] behaves at the end of its route. */
enum class PatrolMode {
    /** Treat the route as a closed ring: last waypoint connects back to the first. */
    LOOP,

    /** Walk to the end, then turn around and walk back, repeatedly. */
    PING_PONG
}

/** 路線的額外選項。 */
data class RouteOptions(
    /** 跑完幾圈後結束（來回一趟算一圈）；0 代表不限次數。 */
    val maxLaps: Int = 0,
    /** 速度浮動比例，例如 0.3 代表在設定速度的 ±30% 之間變化；0 代表使用預設的小幅變化。 */
    val speedVariation: Double = 0.0,
    /** 每個停留點停留的秒數；0 代表不停留。 */
    val dwellSeconds: Double = 0.0,
    /** 停留點；空的就用路線本身的路徑點（沿道路規劃時應傳入使用者點選的點）。 */
    val stops: List<GeoPoint> = emptyList()
) {
    init {
        require(maxLaps >= 0) { "maxLaps must be >= 0" }
        require(speedVariation in 0.0..MAX_VARIATION) { "speedVariation must be in 0..$MAX_VARIATION" }
        require(dwellSeconds >= 0.0 && dwellSeconds.isFinite()) { "dwellSeconds must be >= 0" }
    }
}

/**
 * Walks along [waypoints] at roughly [speedMetersPerSecond], with a little sideways wobble
 * ([lateralSigmaMeters]) so the track is not a perfectly straight line.
 */
class RoutePatrolDrift(
    waypoints: List<GeoPoint>,
    private val mode: PatrolMode = PatrolMode.LOOP,
    speedMetersPerSecond: Double = 1.4,
    lateralSigmaMeters: Double = 1.5,
    private val random: Random = Random.Default,
    private val options: RouteOptions = RouteOptions()
) : DriftEngine,
    SpeedAdjustable {
    private val path: List<GeoPoint> = when (mode) {
        PatrolMode.LOOP -> waypoints + waypoints.first()
        PatrolMode.PING_PONG -> waypoints.toList()
    }
    private val segmentLengths: DoubleArray
    private val routeLength: Double

    init {
        require(waypoints.size >= 2) { "need at least 2 waypoints" }
        require(speedMetersPerSecond > 0.0) { "speedMetersPerSecond must be positive" }
        require(lateralSigmaMeters >= 0.0) { "lateralSigmaMeters must be >= 0" }
        segmentLengths = DoubleArray(path.size - 1) { GeoMath.distanceMeters(path[it], path[it + 1]) }
        routeLength = segmentLengths.sum()
        require(routeLength > 0.0) { "route has zero length" }
    }

    /** 一圈的長度：循環是整條環線，來回是去加回。 */
    val lapLengthMeters: Double = if (mode == PatrolMode.LOOP) routeLength else 2 * routeLength

    // 速度浮動：有設定範圍時，用較慢、較大的變化，並限制在範圍內。
    private var minSpeed = speedMetersPerSecond * (1 - options.speedVariation)
    private var maxSpeed = speedMetersPerSecond * (1 + options.speedVariation)
    private val speedNoise = if (options.speedVariation > 0.0) {
        MeanRevertingNoise(random, speedMetersPerSecond, speedSigma(speedMetersPerSecond), VARIED_TAU)
    } else {
        MeanRevertingNoise(random, speedMetersPerSecond, speedSigma(speedMetersPerSecond), 15.0)
    }

    private fun speedSigma(speed: Double) =
        if (options.speedVariation > 0.0) speed * options.speedVariation / 2 else speed * DEFAULT_SPREAD

    override fun setSpeed(metersPerSecond: Double) {
        requireValidSpeed(metersPerSecond)
        minSpeed = metersPerSecond * (1 - options.speedVariation)
        maxSpeed = metersPerSecond * (1 + options.speedVariation)
        speedNoise.retarget(metersPerSecond, speedSigma(metersPerSecond))
    }
    private val lateral = MeanRevertingNoise(random, 0.0, lateralSigmaMeters, 10.0)
    private val accuracy = AccuracyModel(random)
    private var traveled = 0.0

    /** 停留點在一個週期（[lapLengthMeters]）內的位置。 */
    private val stopOffsets: List<Double> = if (options.dwellSeconds <= 0.0) {
        emptyList()
    } else {
        val along = options.stops.ifEmpty { waypoints }.map(::distanceAlong)
        when (mode) {
            PatrolMode.LOOP -> along
            PatrolMode.PING_PONG -> along + along.map { 2 * routeLength - it }
        }.distinct()
    }
    private var dwellLeft = 0.0
    private var lastPoint: GeoPoint? = null
    private var lastBearing = 0.0

    /** 已完成的圈數。 */
    val lapsCompleted: Int
        get() {
            val laps = (traveled / lapLengthMeters + EPS).toInt()
            return if (options.maxLaps > 0) laps.coerceAtMost(options.maxLaps) else laps
        }

    /** 設定了圈數且已跑完。 */
    val isFinished: Boolean
        get() = options.maxLaps > 0 && traveled >= options.maxLaps * lapLengthMeters - EPS

    /** 目前是否停在停留點上。 */
    val isDwelling: Boolean get() = dwellLeft > 0.0

    override fun next(dtSeconds: Double): LocationSample {
        requirePositiveStep(dtSeconds)
        val held = lastPoint
        if (held != null && (dwellLeft > 0.0 || isFinished)) {
            dwellLeft = (dwellLeft - dtSeconds).coerceAtLeast(0.0)
            // 停留中：原地輕微晃動，速度為 0。
            val jitterMeters = abs(random.nextGaussian()) * DWELL_JITTER
            val jitter = GeoMath.offset(held, jitterMeters, random.nextDouble(0.0, FULL_CIRCLE))
            return LocationSample(jitter, accuracy.next(dtSeconds), lastBearing, 0.0)
        }

        val raw = speedNoise.step(dtSeconds)
        val speed = if (options.speedVariation > 0.0) raw.coerceIn(minSpeed, maxSpeed) else raw.coerceAtLeast(0.1)
        var target = traveled + speed * dtSeconds
        if (options.maxLaps > 0) target = target.coerceAtMost(options.maxLaps * lapLengthMeters)
        nextStopAfter(traveled)?.takeIf { it <= target }?.let { stop ->
            target = stop
            dwellLeft = options.dwellSeconds
        }
        traveled = target

        val reversed: Boolean
        val s: Double
        when (mode) {
            PatrolMode.LOOP -> {
                reversed = false
                s = traveled % routeLength
            }
            PatrolMode.PING_PONG -> {
                val u = traveled % (2 * routeLength)
                reversed = u > routeLength
                s = if (reversed) 2 * routeLength - u else u
            }
        }

        var index = 0
        var remaining = s
        while (index < segmentLengths.size - 1 && remaining > segmentLengths[index]) {
            remaining -= segmentLengths[index]
            index++
        }
        val from = path[index]
        val to = path[index + 1]
        val forwardBearing = GeoMath.bearingDegrees(from, to)
        val onRoute = GeoMath.offset(from, remaining.coerceAtMost(segmentLengths[index]), forwardBearing)

        val wobble = lateral.step(dtSeconds)
        val side = (forwardBearing + 90.0) % 360.0
        val point = if (wobble >=
            0
        ) {
            GeoMath.offset(onRoute, wobble, side)
        } else {
            GeoMath.offset(onRoute, -wobble, (side + 180.0) % 360.0)
        }

        val travelBearing = if (reversed) (forwardBearing + 180.0) % 360.0 else forwardBearing
        lastPoint = point
        lastBearing = travelBearing
        return LocationSample(point, accuracy.next(dtSeconds), travelBearing, speed)
    }

    /** [after] 之後（不含）遇到的第一個停留點的累計距離；沒有停留點時回傳 null。 */
    private fun nextStopAfter(after: Double): Double? = stopOffsets.minOfOrNull { offset ->
        val k = floor((after - offset) / lapLengthMeters + EPS) + 1
        offset + k * lapLengthMeters
    }

    /** [point] 投影到路線上最近的路徑點，回傳從起點量起的距離。 */
    private fun distanceAlong(point: GeoPoint): Double {
        var best = 0.0
        var bestDistance = Double.MAX_VALUE
        var cumulative = 0.0
        // 循環模式最後一點就是起點，略過避免重複。
        val last = if (mode == PatrolMode.LOOP) path.size - 2 else path.size - 1
        for (i in 0..last) {
            val d = GeoMath.distanceMeters(path[i], point)
            if (d < bestDistance) {
                bestDistance = d
                best = cumulative
            }
            if (i < segmentLengths.size) cumulative += segmentLengths[i]
        }
        return best
    }
}

private const val MAX_VARIATION = 0.9
private const val VARIED_TAU = 40.0
private const val DEFAULT_SPREAD = 0.15
private const val EPS = 1e-6
private const val DWELL_JITTER = 0.5
private const val FULL_CIRCLE = 360.0
