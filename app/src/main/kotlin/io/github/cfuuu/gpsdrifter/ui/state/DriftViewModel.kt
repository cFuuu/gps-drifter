package io.github.cfuuu.gpsdrifter.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.cfuuu.gpsdrifter.data.net.CoordinateParser
import io.github.cfuuu.gpsdrifter.data.net.PlaceResult
import io.github.cfuuu.gpsdrifter.data.net.PlaceSearch
import io.github.cfuuu.gpsdrifter.data.net.RoutePlanner
import io.github.cfuuu.gpsdrifter.data.net.RoutingProfile
import io.github.cfuuu.gpsdrifter.data.net.ShortLinkResolver
import io.github.cfuuu.gpsdrifter.data.search.SearchHistoryState
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.simulation.RouteOptions
import io.github.cfuuu.gpsdrifter.ui.map.CameraJump
import io.github.cfuuu.gpsdrifter.ui.map.SpeedPresets
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the user is setting up on the map. Survives rotation; the running state lives in the service. */
class DriftViewModel : ViewModel() {
    private var modeState by mutableStateOf(DriftMode.AROUND)

    /** 循環和來回的道路路線不同（循環要接回起點），在兩者間切換時作廢已規劃的道路，由自動規劃重算。 */
    var mode: DriftMode
        get() = modeState
        set(value) {
            if (value == modeState) return
            modeState = value
            discardRoad()
        }
    private var modeRestored = false

    /**
     * App 開啟時沿用上次的模式。只在第一次呼叫時生效，畫面重建（例如旋轉）不會蓋掉使用者之後的選擇；
     * 沒存過或名稱無法辨識時維持預設。
     */
    fun restoreLastMode(savedName: String?) {
        if (modeRestored) return
        modeRestored = true
        DriftMode.entries.firstOrNull { it.name == savedName }?.let { mode = it }
    }

    var center by mutableStateOf<GeoPoint?>(null)
    var radiusMeters by mutableDoubleStateOf(50.0)

    // 速度與路線選項：外部指定（使用者操作）會遞增編輯次數，模擬中由畫面送給服務；
    // 從服務同步回來（[syncFromService]）不算編輯，所以 App 畫面重建時不會把預設值送出去。
    // 預設：腳踏車速度、跑 1 圈、速度浮動 ±10%、每個路徑點停留 5 秒。
    private var speedState by mutableDoubleStateOf(SpeedPresets.BIKE)
    private var lapsState by mutableIntStateOf(DEFAULT_LAPS)
    private var variationState by mutableIntStateOf(DEFAULT_VARIATION_PERCENT)
    private var dwellState by mutableIntStateOf(DEFAULT_DWELL_SECONDS)
    private var waitState by mutableStateOf(false)

    /** 使用者改速度的次數；模擬中有變動就把 [speedKmh] 送給服務。 */
    var speedEdits by mutableIntStateOf(0)
        private set

    /** 使用者改路線選項的次數；模擬中有變動就把 [routeOptions] 送給服務。 */
    var optionEdits by mutableIntStateOf(0)
        private set

    var speedKmh: Double
        get() = speedState
        set(value) {
            if (value == speedState) return
            speedState = value
            speedEdits++
        }

    // 路線進階選項：圈數 0 代表不限、速度浮動與停留秒數 0 代表關閉。
    var routeLaps: Int
        get() = lapsState
        set(value) {
            if (value == lapsState) return
            lapsState = value
            optionEdits++
        }
    var speedVariationPercent: Int
        get() = variationState
        set(value) {
            if (value == variationState) return
            variationState = value
            optionEdits++
        }
    var dwellSeconds: Int
        get() = dwellState
        set(value) {
            if (value == dwellState) return
            dwellState = value
            optionEdits++
        }

    /** 抵達路徑點時停下等「繼續」；關閉時依 [dwellSeconds] 停留後自動繼續。 */
    var waitAtStops: Boolean
        get() = waitState
        set(value) {
            if (value == waitState) return
            waitState = value
            optionEdits++
        }

    /**
     * 模擬中以服務目前生效的設定為準：App 畫面重建後、或在懸浮窗調過速度時，把速度與路線選項換成服務的值。
     * 不算使用者編輯，不會再送回服務。null 代表服務沒有這項設定，維持畫面上的值。
     */
    fun syncFromService(speedKmh: Double?, options: RouteOptions?) {
        speedKmh?.let { speedState = it }
        options?.let {
            lapsState = it.maxLaps
            variationState = (it.speedVariation * PERCENT).roundToInt()
            dwellState = it.dwellSeconds.roundToInt()
            waitState = it.waitAtStops
        }
    }

    /** 冷卻結束後自動開始（App 需保持開啟）。 */
    var autoStartAfterCooldown by mutableStateOf(false)

    /** 地圖鏡頭跟著模擬位置移動。 */
    var followLive by mutableStateOf(false)

    var anchors by mutableStateOf<List<GeoPoint>>(emptyList())
        private set
    var roadPath by mutableStateOf<List<GeoPoint>?>(null)
        private set

    var query by mutableStateOf("")
    var results by mutableStateOf<List<PlaceResult>?>(null)

    /** 搜尋紀錄與搜尋框的焦點狀態（有焦點、空白且沒結果時顯示紀錄）。 */
    val history = SearchHistoryState()
    var searchFocused by mutableStateOf(false)
    var planning by mutableStateOf(false)
        private set
    var planFailed by mutableStateOf(false)
        private set
    var jump by mutableStateOf<CameraJump?>(null)
        private set

    private var jumpVersion = 0

    fun onMapTap(point: GeoPoint) {
        if (mode.isRoute) {
            anchors = anchors + point
            roadPath = null
            planFailed = false
        } else {
            center = point
        }
    }

    /**
     * 按「目前位置」得到真實位置後要不要設點。固定周邊／搖桿：設為中心點。
     * 路線模式：還沒有路徑點才設為第 1 點，已有點就不動。
     * [startPlaced] 表示同一次按下時已經用較舊的位置放了起點，這次用較新的定位修正它，不再多加一點。
     * 回傳這次是否放了（或修正了）路線起點。
     */
    fun placeMyLocation(point: GeoPoint, startPlaced: Boolean): Boolean = when {
        !mode.isRoute -> {
            center = point
            false
        }
        startPlaced && anchors.isNotEmpty() -> {
            moveAnchor(0, point)
            true
        }
        anchors.isEmpty() -> {
            onMapTap(point)
            true
        }
        else -> false
    }

    fun undoPoint() {
        anchors = anchors.dropLast(1)
        roadPath = null
    }

    /** 清除全部路徑點，回傳清除前的路線供復原；本來就沒有點時回傳 null。 */
    fun clearPoints(): ClearedRoute? {
        if (anchors.isEmpty()) return null
        val cleared = ClearedRoute(mode, anchors, roadPath)
        anchors = emptyList()
        roadPath = null
        planFailed = false
        return cleared
    }

    /**
     * 復原 [clearPoints] 清掉的路線。清除後已經加了新點就不覆蓋。
     * 期間換過模式時已規劃的道路不適用（循環與來回不同），只放回路徑點，交給自動規劃重算。
     */
    fun restorePoints(cleared: ClearedRoute) {
        if (anchors.isNotEmpty()) return
        anchors = cleared.anchors
        roadPath = cleared.roadPath.takeIf { mode == cleared.mode }
        planFailed = false
    }

    /** Forget a planned road, e.g. because the planning style in Settings changed. */
    fun discardRoad() {
        roadPath = null
        planFailed = false
    }

    fun loadRoute(points: List<GeoPoint>, pingPong: Boolean) {
        mode = if (pingPong) DriftMode.ROUTE_PING_PONG else DriftMode.ROUTE_LOOP
        anchors = points
        roadPath = null
        jumpTo(points.first())
    }

    /** 換回執行中的路線（還原暫停中的編輯，或 App 重開後取回）；不移動鏡頭，道路由自動規劃重算。 */
    fun restoreRoute(points: List<GeoPoint>, pingPong: Boolean) {
        mode = if (pingPong) DriftMode.ROUTE_PING_PONG else DriftMode.ROUTE_LOOP
        anchors = points
        discardRoad()
    }

    fun loadPlace(point: GeoPoint) {
        mode = DriftMode.AROUND
        center = point
        jumpTo(point)
    }

    fun jumpTo(point: GeoPoint) {
        jumpVersion++
        jump = CameraJump(point, jumpVersion)
    }

    fun search() {
        val text = query.trim()
        if (text.isEmpty()) return
        history.record(text)
        val point = CoordinateParser.parse(text)
        when {
            // 貼上座標或 Google 地圖長網址時直接跳過去，不用連網搜尋。
            point != null -> pickSearchResult(PlaceResult("${point.latitude}, ${point.longitude}", point))
            ShortLinkResolver.isShortLink(text) -> viewModelScope.launch { openShortLink(text) }
            else -> viewModelScope.launch { results = PlaceSearch.search(text) }
        }
    }

    /** 展開短網址後解析座標並跳過去；失敗時顯示「沒有結果」。 */
    private suspend fun openShortLink(url: String) {
        val point = ShortLinkResolver.resolve(url)?.let(CoordinateParser::parse)
        if (point == null) {
            results = emptyList()
        } else {
            pickSearchResult(PlaceResult("${point.latitude}, ${point.longitude}", point))
        }
    }

    fun clearSearch() {
        query = ""
        results = null
    }

    fun pickSearchResult(result: PlaceResult) {
        results = null
        onMapTap(result.point)
        jumpTo(result.point)
    }

    // 進行中的道路規劃與它的條件；條件相同就不重送，不同就取消舊的改規劃最新的。
    private var planJob: Job? = null
    private var planKey: Triple<List<GeoPoint>, DriftMode, RoutingProfile>? = null

    /**
     * Looks up a road route through the points; a loop also plans the way back to the first point.
     * 已在規劃同樣的點就不重送；點或方式變了則取消進行中的規劃，避免舊結果被丟棄後再也沒有人重新規劃。
     */
    fun planRoad(profile: RoutingProfile) {
        val points = anchors
        val plannedMode = mode
        if (points.size < 2) return
        val key = Triple(points, plannedMode, profile)
        if (planning && key == planKey) return
        planJob?.cancel()
        planKey = key
        planning = true
        planFailed = false
        planJob = viewModelScope.launch {
            val stops = if (plannedMode == DriftMode.ROUTE_LOOP) points + points.first() else points
            val planned = RoutePlanner.plan(stops, profile)
            // Ignore the answer if the user edited the points or switched loop/ping-pong while it was loading.
            if (points == anchors && plannedMode == mode) {
                roadPath = planned
                planFailed = planned == null
            }
            planning = false
        }
    }

    fun routeOptions() = RouteOptions(
        maxLaps = routeLaps,
        speedVariation = speedVariationPercent / PERCENT,
        dwellSeconds = dwellSeconds.toDouble(),
        waitAtStops = waitAtStops
    )

    fun buildSpec(strength: DriftStrength, roadRequired: Boolean) = SpecBuilder.withRouteOptions(
        SpecBuilder.requireRoad(
            SpecBuilder.build(mode, center, radiusMeters, anchors, roadPath, speedKmh, strength),
            roadRequired,
            roadPath
        ),
        routeOptions(),
        anchors
    )

    /** 把地圖上的中心點拖到新位置。 */
    fun moveCenter(point: GeoPoint) {
        center = point
    }

    fun moveAnchor(index: Int, point: GeoPoint) {
        if (index !in anchors.indices) return
        anchors = anchors.toMutableList().also { it[index] = point }
        discardRoad()
    }

    /** 把新航點插在 [index]（夾在前後兩個航點之間）；道路路徑作廢，會由自動規劃重算。 */
    fun insertAnchor(index: Int, point: GeoPoint) {
        anchors = anchors.toMutableList().also { it.add(index.coerceIn(0, anchors.size), point) }
        discardRoad()
    }

    /** 把第 [from] 個路徑點移到第 [to] 個的位置；道路路徑作廢，會由自動規劃重算。 */
    fun reorderAnchor(from: Int, to: Int) {
        if (from == to || from !in anchors.indices || to !in anchors.indices) return
        anchors = anchors.toMutableList().also { it.add(to, it.removeAt(from)) }
        discardRoad()
    }

    fun removeAnchor(index: Int) {
        if (index !in anchors.indices) return
        anchors = anchors.filterIndexed { i, _ -> i != index }
        discardRoad()
    }

    /** 路線一圈的長度（公尺）：循環含回到起點的那一段，來回則是去程加回程。 */
    fun lapLengthMeters(): Double {
        val points = roadPath ?: anchors
        return when (mode) {
            DriftMode.ROUTE_LOOP -> GeoMath.patrolLengthMeters(points, PatrolMode.LOOP)
            DriftMode.ROUTE_PING_PONG -> GeoMath.patrolLengthMeters(points, PatrolMode.PING_PONG)
            DriftMode.AROUND, DriftMode.JOYSTICK -> 0.0
        }
    }

    private companion object {
        const val PERCENT = 100.0
        const val DEFAULT_LAPS = 1
        const val DEFAULT_VARIATION_PERCENT = 10
        const val DEFAULT_DWELL_SECONDS = 5
    }
}

/** [DriftViewModel.clearPoints] 清除前的路線：當時的模式、路徑點與已規劃的道路。 */
class ClearedRoute(val mode: DriftMode, val anchors: List<GeoPoint>, val roadPath: List<GeoPoint>?)
