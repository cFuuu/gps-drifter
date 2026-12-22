package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.abs
import kotlin.math.ceil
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
    val stops: List<GeoPoint> = emptyList(),
    /** 抵達停留點時停下，直到呼叫 [RoutePatrolDrift.continueFromStop]；開啟時不看 [dwellSeconds]。 */
    val waitAtStops: Boolean = false,
    /** 從中途接上時的起始位置；只在建立引擎時生效，模擬中 [RoutePatrolDrift.updateOptions] 不會改它。 */
    val resume: RouteResume = RouteResume()
) {
    init {
        require(maxLaps >= 0) { "maxLaps must be >= 0" }
        require(speedVariation in 0.0..MAX_VARIATION) { "speedVariation must be in 0..$MAX_VARIATION" }
        require(dwellSeconds >= 0.0 && dwellSeconds.isFinite()) { "dwellSeconds must be >= 0" }
    }
}

/** 中途換路線時，新路線從哪裡開始：已完成的圈數，以及這一圈裡從起點量起的距離（見 [RouteJoin]）。 */
data class RouteResume(val lapsCompleted: Int = 0, val offsetMeters: Double = 0.0) {
    init {
        require(lapsCompleted >= 0) { "lapsCompleted must be >= 0" }
        require(offsetMeters >= 0.0 && offsetMeters.isFinite()) { "offsetMeters must be >= 0" }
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
    initialOptions: RouteOptions = RouteOptions()
) : DriftEngine,
    SpeedAdjustable {
    // 目前生效的選項；模擬中可由 [updateOptions] 替換（停留點除外）。
    private var options: RouteOptions = initialOptions

    private val path: List<GeoPoint> = patrolPath(waypoints, mode)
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
    private var baseSpeed = speedMetersPerSecond
    private var minSpeed = speedMetersPerSecond * (1 - options.speedVariation)
    private var maxSpeed = speedMetersPerSecond * (1 + options.speedVariation)
    private val speedNoise =
        MeanRevertingNoise(random, speedMetersPerSecond, speedSigma(speedMetersPerSecond), speedTau)

    private fun speedSigma(speed: Double) =
        if (options.speedVariation > 0.0) speed * options.speedVariation / 2 else speed * DEFAULT_SPREAD

    private val speedTau get() = if (options.speedVariation > 0.0) VARIED_TAU else DEFAULT_TAU

    override fun setSpeed(metersPerSecond: Double) {
        requireValidSpeed(metersPerSecond)
        baseSpeed = metersPerSecond
        applySpeedRange()
    }

    /** 依 [baseSpeed] 與目前的浮動比例更新速度範圍；目前速度平滑接續，不會瞬間跳動。 */
    private fun applySpeedRange() {
        minSpeed = baseSpeed * (1 - options.speedVariation)
        maxSpeed = baseSpeed * (1 + options.speedVariation)
        speedNoise.retarget(baseSpeed, speedSigma(baseSpeed), speedTau)
    }
    private val lateral = MeanRevertingNoise(random, 0.0, lateralSigmaMeters, 10.0)
    private val accuracy = AccuracyModel(random)

    // 從中途接上時，已完成的圈數也算進累計距離，圈數與上限的計算就不用另外處理。
    private var traveled = options.resume.lapsCompleted * lapLengthMeters +
        options.resume.offsetMeters.coerceAtMost(lapLengthMeters * (1 - EPS))

    /** 停留點：在一個週期（[lapLengthMeters]）內的位置，以及它是第幾個路徑點（從 0 起算）。 */
    private class Stop(val offset: Double, val index: Int)

    private val stops: List<Stop> = run {
        val along = stopOffsetsInOrder(options.stops.ifEmpty { waypoints }).mapIndexed { i, offset -> Stop(offset, i) }
        when (mode) {
            PatrolMode.LOOP -> along
            PatrolMode.PING_PONG -> along + along.map { Stop(2 * routeLength - it.offset, it.index) }
        }.distinctBy { it.offset % lapLengthMeters }
    }

    /** 抵達停留點時要不要停下（停留秒數或等待繼續）；都沒有時只記錄抵達、不停。 */
    private val holdsAtStops get() = options.waitAtStops || options.dwellSeconds > 0.0
    private var dwellLeft = 0.0
    private var lastPoint: GeoPoint? = null
    private var lastBearing = 0.0

    /** 累計抵達停留點的次數；呼叫端比對它有沒有變來發通知。 */
    var arrivals: Int = 0
        private set

    /** 最近一次抵達的是第幾個路徑點（從 0 起算）；還沒抵達過為 -1。 */
    var lastArrivedIndex: Int = -1
        private set

    /** 停在停留點上等待使用者按「繼續」。 */
    var isWaiting: Boolean = false
        private set

    /** 結束等待，接著往下一點走。 */
    fun continueFromStop() {
        isWaiting = false
    }

    /** 實際生效的圈數上限（0 = 不限）；模擬中調低時不會少於正在跑的這一圈。 */
    var maxLaps: Int = options.maxLaps
        private set

    /** 已完成的圈數。 */
    val lapsCompleted: Int
        get() {
            val laps = (traveled / lapLengthMeters + EPS).toInt()
            return if (maxLaps > 0) laps.coerceAtMost(maxLaps) else laps
        }

    /** 設定了圈數且已跑完。 */
    val isFinished: Boolean
        get() = maxLaps > 0 && traveled >= maxLaps * lapLengthMeters - EPS

    /** 這一圈還有多遠（公尺）；圈數跑完時為 0。 */
    val lapMetersLeft: Double
        get() = if (isFinished) 0.0 else (lapStart + lapLengthMeters - traveled).coerceAtLeast(0.0)

    /**
     * 估計還要幾秒跑完設定的圈數：剩餘距離除以設定速度，加上途中各停留點的停留秒數。
     * 不限圈數、抵達後要等「繼續」或正在原路返回時無法估計，回傳 null。
     */
    val secondsLeft: Double?
        get() {
            if (maxLaps == 0 || options.waitAtStops || isReturning) return null
            if (isFinished) return 0.0
            val end = maxLaps * lapLengthMeters
            val stopsAhead = stops.sumOf { passesBetween(it.offset, lapLengthMeters, traveled, end) }
            return (end - traveled) / baseSpeed + dwellLeft + stopsAhead * options.dwellSeconds
        }

    /**
     * 模擬中換成新的選項；停留點維持開始時的設定。
     * - 速度浮動：立刻套用，目前速度平滑接續
     * - 停留中：剩餘秒數取較小值（改成 0 立刻出發）；等待中關掉「停下等待」就直接繼續
     * - 圈數：比正在跑的這圈少時，跑完這圈就停；已跑完後調高則繼續走
     */
    fun updateOptions(newOptions: RouteOptions) {
        val wasFinished = isFinished
        options = newOptions.copy(stops = options.stops)
        applySpeedRange()
        if (isWaiting && !options.waitAtStops) isWaiting = false
        if (dwellLeft > 0.0 && !options.waitAtStops) dwellLeft = dwellLeft.coerceAtMost(options.dwellSeconds)
        val done = (traveled / lapLengthMeters + EPS).toInt()
        val lapFloor = if (wasFinished) done else done + 1
        maxLaps = if (options.maxLaps > 0) maxOf(options.maxLaps, lapFloor) else 0
    }

    // 原路返回：往回走到這一圈的起點（[returnFloor]）後恢復往前。
    private var returnFloor = 0.0

    /**
     * 正在沿原路返回起點。設為 true：從目前位置掉頭，走回這一圈的起點後照原本的模式繼續
     * （[canReturn] 為 false 時不生效）；設為 false：取消返回，從目前位置改回往前走。
     */
    var isReturning: Boolean = false
        set(value) {
            if (value && !canReturn) return
            if (value) returnFloor = lapStart
            field = value
        }

    /** 現在可以開始原路返回：不在停留或等待中、沒跑完、不在起點上；來回模式只限去程半段。 */
    val canReturn: Boolean
        get() {
            if (isReturning || isHolding) return false
            val intoLap = traveled - lapStart
            return intoLap > EPS && (mode == PatrolMode.LOOP || intoLap <= routeLength + EPS)
        }

    /** 目前這一圈起點的累計距離。 */
    private val lapStart: Double get() = floor(traveled / lapLengthMeters + EPS) * lapLengthMeters

    /** 目前是否停在停留點上。 */
    val isDwelling: Boolean get() = dwellLeft > 0.0

    /** 停在原地：停留秒數還沒到、等待繼續中，或圈數已跑完。 */
    private val isHolding: Boolean get() = dwellLeft > 0.0 || isWaiting || isFinished

    override fun next(dtSeconds: Double): LocationSample {
        requirePositiveStep(dtSeconds)
        val held = lastPoint
        if (held != null && isHolding) {
            dwellLeft = (dwellLeft - dtSeconds).coerceAtLeast(0.0)
            // 停留中：原地輕微晃動，速度為 0。
            val jitterMeters = abs(random.nextGaussian()) * DWELL_JITTER
            val jitter = GeoMath.offset(held, jitterMeters, random.nextDouble(0.0, FULL_CIRCLE))
            return LocationSample(jitter, accuracy.next(dtSeconds), lastBearing, 0.0)
        }

        val raw = speedNoise.step(dtSeconds)
        val speed = if (options.speedVariation > 0.0) raw.coerceIn(minSpeed, maxSpeed) else raw.coerceAtLeast(0.1)
        val returning = isReturning
        traveled = if (returning) {
            // 返回中往回走：途中不停留、不算抵達；到這一圈的起點就結束返回。
            val back = traveled - speed * dtSeconds
            if (back <= returnFloor) isReturning = false
            back.coerceAtLeast(returnFloor)
        } else {
            advanceTo(traveled + speed * dtSeconds)
        }
        return sampleAt(dtSeconds, speed, returning)
    }

    /** 往前走到 [wanted]：不超過設定的圈數；途中經過停留點就記錄抵達，需要停下時停在該點。 */
    private fun advanceTo(wanted: Double): Double {
        var target = if (maxLaps > 0) wanted.coerceAtMost(maxLaps * lapLengthMeters) else wanted
        nextStopAfter(traveled)?.takeIf { it.offset <= target }?.let { stop ->
            arrivals++
            lastArrivedIndex = stop.index
            if (holdsAtStops) {
                target = stop.offset
                isWaiting = options.waitAtStops
                dwellLeft = if (options.waitAtStops) 0.0 else options.dwellSeconds
            }
        }
        return target
    }

    /** 依目前累計距離 [traveled] 算出路線上的位置（含左右晃動）與行進方向；[returning] 時方向反過來。 */
    private fun sampleAt(dtSeconds: Double, speed: Double, returning: Boolean): LocationSample {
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

        val travelBearing = if (reversed != returning) (forwardBearing + 180.0) % 360.0 else forwardBearing
        lastPoint = point
        lastBearing = travelBearing
        return LocationSample(point, accuracy.next(dtSeconds), travelBearing, speed)
    }

    /** [after] 之後（不含）遇到的第一個停留點：offset 換成累計距離；沒有停留點時回傳 null。 */
    private fun nextStopAfter(after: Double): Stop? = stops.map { stop ->
        val k = floor((after - stop.offset) / lapLengthMeters + EPS) + 1
        Stop(stop.offset + k * lapLengthMeters, stop.index)
    }.minByOrNull { it.offset }

    /**
     * 依序把停留點對到路線上的頂點，回傳各自從起點量起的距離。
     * 每一點只往前找（不會早於上一點），並取「第一個夠近」的頂點而非最近的：
     * 沿道路規劃時，去程到點後可能走對向車道折返，回程那條反而離使用者點的位置更近，
     * 取最近的會讓抵達延後到繞完一圈回來才發生。
     */
    private fun stopOffsetsInOrder(points: List<GeoPoint>): List<Double> {
        // 循環模式最後一點就是起點，略過避免重複。
        val vertexCount = if (mode == PatrolMode.LOOP) path.size - 1 else path.size
        val cumulative = DoubleArray(vertexCount)
        for (i in 1 until vertexCount) cumulative[i] = cumulative[i - 1] + segmentLengths[i - 1]
        var from = 0
        return points.map { point ->
            val distances = (from until vertexCount).map { GeoMath.distanceMeters(path[it], point) }
            val closest = distances.minOrNull() ?: return@map cumulative[from]
            from += distances.indexOfFirst { it <= closest + STOP_MATCH_SLACK_METERS }
            cumulative[from]
        }
    }
}

/** 每 [period] 重複一次、位於 [offset] 的停留點，在 [from]、[to] 之間（兩端都不含）會經過幾次。 */
private fun passesBetween(offset: Double, period: Double, from: Double, to: Double): Int {
    val passed = floor((from - offset) / period + EPS).toInt()
    val last = ceil((to - offset) / period - EPS).toInt() - 1
    return (last - passed).coerceAtLeast(0)
}

private const val MAX_VARIATION = 0.9
private const val VARIED_TAU = 40.0
private const val DEFAULT_TAU = 15.0
private const val DEFAULT_SPREAD = 0.15

/** 停留點對應頂點時，比最近的頂點遠多少以內都算「夠近」（雙向分隔道路兩側車道的寬度量級）。 */
private const val STOP_MATCH_SLACK_METERS = 15.0
private const val EPS = 1e-6

/** 終點離起點這麼近就當作已經閉合的環線。 */
private const val CLOSED_LOOP_METERS = 1.0

/** 引擎實際走的路徑。循環：沿道路規劃的路線已經接回起點時就不再補一段，否則用直線接回起點。 */
internal fun patrolPath(waypoints: List<GeoPoint>, mode: PatrolMode): List<GeoPoint> = when {
    mode == PatrolMode.PING_PONG -> waypoints.toList()
    isClosed(waypoints) -> waypoints.toList()
    else -> waypoints + waypoints.first()
}

private fun isClosed(points: List<GeoPoint>) =
    points.size > 2 && GeoMath.distanceMeters(points.first(), points.last()) < CLOSED_LOOP_METERS
private const val DWELL_JITTER = 0.5
private const val FULL_CIRCLE = 360.0
