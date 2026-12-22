package io.github.cfuuu.gpsdrifter.service

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.RouteOptions

sealed interface MockLocationStatus {
    data object Stopped : MockLocationStatus
    data class Running(
        val point: GeoPoint,
        val paused: Boolean = false,
        /** Steps already written to Health Connect during this session. */
        val stepsWritten: Long = 0,
        val progress: Progress = Progress(),
        /** 停在路徑點上等使用者按「繼續」。 */
        val waiting: Boolean = false,
        /** 正在沿原路返回路線起點。 */
        val returning: Boolean = false,
        /** 現在可以按「原路返回」（路線模式、不在起點、不在停留或回程中）。 */
        val canReturn: Boolean = false,
        /** 服務目前的目標速度（km/h），含懸浮窗的調整；App 畫面重建時用來還原速度。原地停留為 null。 */
        val speedKmh: Double? = null,
        /** 目前生效的路線選項（不含停留點），App 畫面重建時用來還原；不是路線模式時為 null。 */
        val routeOptions: RouteOptions? = null,
        /** 目前的行進方向（度），中途換路線時用來判斷要接在去程或回程。 */
        val bearingDegrees: Double = 0.0,
        /** 執行中的路線；不是路線模式時為 null。 */
        val route: LiveRoute? = null
    ) : MockLocationStatus

    /** 執行中路線的路徑點（使用者點選的點，不含沿道路規劃出來的點）與巡邏方式；App 被回收重開後用來還原編輯。 */
    data class LiveRoute(val anchors: List<GeoPoint>, val pingPong: Boolean)

    /** 這次模擬的進度，給畫面顯示用。 */
    data class Progress(
        /** 開始時間（epoch 毫秒）。 */
        val startedAtMs: Long = 0,
        val distanceMeters: Double = 0.0,
        val speedMetersPerSecond: Double = 0.0,
        /** 路線目前的圈數（從 1 起算）；不是路線時為 0。 */
        val lap: Int = 0,
        /** 設定的圈數；0 代表不限。 */
        val maxLaps: Int = 0,
        /** 設定的圈數已跑完，位置停在終點。 */
        val finished: Boolean = false,
        /** 這一圈已走的比例（0–1）；不是路線時為 0。 */
        val lapFraction: Float = 0f,
        /** 這一圈還有多遠（公尺）。 */
        val lapMetersLeft: Double = 0.0,
        /** 估計還要幾秒跑完設定的圈數；無法估計（不限圈數、等待繼續、原路返回）時為 null。 */
        val secondsLeft: Long? = null
    )

    /** 已停止模擬，但位置停留在最後的模擬點持續送出，直到使用者選擇回到真實位置。 */
    data class Holding(val point: GeoPoint) : MockLocationStatus

    /** This app is not selected under Developer options > "Select mock location app". */
    data object NeedsMockApp : MockLocationStatus
    data class Failed(val message: String?) : MockLocationStatus
}

/**
 * Process-wide status shared between the service (writer) and the UI (reader).
 * Always written from the main thread; Compose observes it directly.
 */
/** App 畫面是否在前景；懸浮控制窗在前景時隱藏。由 MainActivity 的 onStart／onStop 更新。 */
object AppVisibility {
    @Volatile
    var foreground = false
}

object MockLocationState {
    var status: MockLocationStatus by mutableStateOf(MockLocationStatus.Stopped)
        internal set
}
