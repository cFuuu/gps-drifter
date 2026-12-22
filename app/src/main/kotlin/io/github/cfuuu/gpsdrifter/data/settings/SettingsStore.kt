package io.github.cfuuu.gpsdrifter.data.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.PlantingArea
import io.github.cfuuu.gpsdrifter.simulation.StepCounter

/** User preferences, backed by SharedPreferences and observable from Compose. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var mapLayer by mutableStateOf(enumPref("map_layer", MapLayer.GOOGLE_ROAD))
        private set
    var driftStrength by mutableStateOf(enumPref("drift_strength", DriftStrength.NORMAL))
        private set
    var routePlanning by mutableStateOf(enumPref("route_planning", RoutePlanning.FOOT))
        private set
    private var planningAutoState by mutableStateOf(prefs.getBoolean("route_planning_auto", true))

    /** 路徑規劃是否跟著交通方式自動切換（預設開）；在設定頁選定固定方式後，點交通方式只改速度。 */
    var routePlanningAuto: Boolean
        get() = planningAutoState
        set(value) {
            planningAutoState = value
            prefs.edit { putBoolean("route_planning_auto", value) }
        }
    var themeMode by mutableStateOf(enumPref("theme_mode", ThemeMode.SYSTEM))
        private set

    /** 上次使用的模式名稱，App 重開後沿用；還沒存過時為 null。 */
    var lastModeName: String?
        get() = prefs.getString("drift_mode", null)
        set(value) = prefs.edit { putString("drift_mode", value) }

    /** Last map view, so the app reopens where the user left off (those tiles are already cached). */
    fun savedCamera(): Pair<io.github.cfuuu.gpsdrifter.simulation.GeoPoint, Double>? {
        if (!prefs.contains("cam_lat")) return null
        return try {
            io.github.cfuuu.gpsdrifter.simulation.GeoPoint(
                prefs.getFloat("cam_lat", 0f).toDouble(),
                prefs.getFloat("cam_lon", 0f).toDouble()
            ) to
                prefs.getFloat("cam_zoom", 16f).toDouble()
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun saveCamera(lat: Double, lon: Double, zoom: Double) {
        prefs.edit {
            putFloat("cam_lat", lat.toFloat())
            putFloat("cam_lon", lon.toFloat())
            putFloat("cam_zoom", zoom.toFloat())
        }
    }

    private var floatingControlsState by mutableStateOf(prefs.getBoolean("floating_controls", true))

    /** 模擬中切到其他 App 時顯示懸浮控制窗（需要「顯示在其他應用程式上層」權限）；預設開啟。 */
    var floatingControls: Boolean
        get() = floatingControlsState
        set(value) {
            floatingControlsState = value
            prefs.edit { putBoolean("floating_controls", value) }
        }

    /** 移動冷卻提醒：預設開啟。 */
    var cooldownEnabled by mutableStateOf(prefs.getBoolean("cooldown", true))
        private set

    private var flowerHeatmapState by mutableStateOf(prefs.getBoolean("flower_heatmap", false))

    /** 地圖顯示近 7 天的種花覆蓋熱區：預設關閉。 */
    var flowerHeatmap: Boolean
        get() = flowerHeatmapState
        set(value) {
            flowerHeatmapState = value
            prefs.edit { putBoolean("flower_heatmap", value) }
        }

    private var squadSizeState by mutableIntStateOf(prefs.getInt("squad_size", PlantingArea.MAX_SQUAD))

    /** 種花分析用的隊伍隻數（1–40），預設 40；超出範圍的值忽略。 */
    var squadSize: Int
        get() = squadSizeState
        set(value) {
            if (value !in 1..PlantingArea.MAX_SQUAD) return
            squadSizeState = value
            prefs.edit { putInt("squad_size", value) }
        }

    private var mushroomRadiusState by mutableIntStateOf(prefs.getInt("mushroom_radius", DEFAULT_MUSHROOM_RADIUS))

    /** 模擬中靠近蘑菇點多近（公尺）發提醒，預設 40；超出範圍的值忽略。 */
    var mushroomRadiusMeters: Int
        get() = mushroomRadiusState
        set(value) {
            if (value !in MUSHROOM_RADIUS_RANGE) return
            mushroomRadiusState = value
            prefs.edit { putInt("mushroom_radius", value) }
        }

    private var mushroomRespawnState by mutableIntStateOf(prefs.getInt("mushroom_respawn", DEFAULT_MUSHROOM_RESPAWN))

    /** 蘑菇打完後幾分鐘重生（社群資料約 5 分鐘），預設 5；超出範圍的值忽略。 */
    var mushroomRespawnMinutes: Int
        get() = mushroomRespawnState
        set(value) {
            if (value !in MUSHROOM_RESPAWN_RANGE) return
            mushroomRespawnState = value
            prefs.edit { putInt("mushroom_respawn", value) }
        }

    private var mushroomScreenshotState by mutableStateOf(prefs.getBoolean("mushroom_screenshot", false))

    /** 模擬中自動辨識新截圖裡的蘑菇剩餘時間（需要讀取相片權限）；預設關閉。 */
    var mushroomScreenshotCapture: Boolean
        get() = mushroomScreenshotState
        set(value) {
            mushroomScreenshotState = value
            prefs.edit { putBoolean("mushroom_screenshot", value) }
        }

    // 舊版存的是分鐘（mushroom_lead），沒有新設定時換算成秒。
    private var mushroomLeadState by mutableIntStateOf(
        prefs.getInt("mushroom_lead_s", -1).takeIf { it >= 0 }
            ?: prefs.getInt("mushroom_lead", -1).takeIf { it >= 0 }?.let { it * SECONDS_PER_MINUTE }
            ?: DEFAULT_MUSHROOM_LEAD_SECONDS
    )

    /** 重生前幾秒提醒，0 為關閉，預設 30 秒；超出範圍的值忽略。 */
    var mushroomLeadSeconds: Int
        get() = mushroomLeadState
        set(value) {
            if (value !in MUSHROOM_LEAD_RANGE) return
            mushroomLeadState = value
            prefs.edit { putInt("mushroom_lead_s", value) }
        }

    var stepSyncEnabled by mutableStateOf(prefs.getBoolean("step_sync", false))
        private set
    var strideMeters by mutableDoubleStateOf(
        prefs.getFloat("stride", StepCounter.DEFAULT_STRIDE_METERS.toFloat()).toDouble()
    )
        private set

    fun updateMapLayer(value: MapLayer) {
        mapLayer = value
        prefs.edit { putString("map_layer", value.name) }
    }
    fun updateDriftStrength(value: DriftStrength) {
        driftStrength = value
        prefs.edit { putString("drift_strength", value.name) }
    }
    fun updateRoutePlanning(value: RoutePlanning) {
        routePlanning = value
        prefs.edit { putString("route_planning", value.name) }
    }
    fun updateThemeMode(value: ThemeMode) {
        themeMode = value
        prefs.edit { putString("theme_mode", value.name) }
    }
    fun updateStepSync(value: Boolean) {
        stepSyncEnabled = value
        prefs.edit { putBoolean("step_sync", value) }
    }
    fun updateCooldownEnabled(value: Boolean) {
        cooldownEnabled = value
        prefs.edit { putBoolean("cooldown", value) }
    }

    /** Ignores values outside a believable stride (0.3 to 1.5 m). */
    fun updateStride(value: Double) {
        if (value !in STRIDE_RANGE) return
        strideMeters = value
        prefs.edit { putFloat("stride", value.toFloat()) }
    }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E =
        prefs.getString(key, null)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    companion object {
        const val DEFAULT_MUSHROOM_RADIUS = 40
        const val DEFAULT_MUSHROOM_RESPAWN = 5
        val MUSHROOM_RADIUS_RANGE = 10..600
        val MUSHROOM_RESPAWN_RANGE = 1..1440

        /** 合理的步幅範圍（公尺）。 */
        val STRIDE_RANGE = 0.3..1.5
        const val DEFAULT_MUSHROOM_LEAD_SECONDS = 30
        val MUSHROOM_LEAD_RANGE = 0..600

        /** 設定頁的快速選項（秒）；0 為關閉。 */
        val MUSHROOM_LEAD_PRESETS = listOf(0, 20, 30, 60)
        private const val SECONDS_PER_MINUTE = 60
    }
}
