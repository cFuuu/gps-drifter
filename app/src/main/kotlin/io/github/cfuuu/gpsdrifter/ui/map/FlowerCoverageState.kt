package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import io.github.cfuuu.gpsdrifter.data.track.TrackLog
import io.github.cfuuu.gpsdrifter.simulation.CoverageResult
import io.github.cfuuu.gpsdrifter.simulation.PlantingArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 模擬中重新計算覆蓋的間隔，和服務寫入軌跡的節奏相同。 */
private const val COVERAGE_REFRESH_MS = 30_000L

/**
 * 讀取近 7 天軌跡並算出種花覆蓋；[enabled] 為 false 時回傳 null。
 * 模擬中每 30 秒重算一次，停止時（[running] 變 false）再算一次；改 [refreshKey] 可強制重算（例如清除軌跡後）。
 */
@Composable
internal fun rememberFlowerCoverage(
    enabled: Boolean,
    squadSize: Int,
    running: Boolean,
    refreshKey: Int = 0
): CoverageResult? {
    val context = LocalContext.current.applicationContext
    val result by produceState<CoverageResult?>(null, enabled, squadSize, running, refreshKey) {
        if (!enabled) {
            value = null
            return@produceState
        }
        val log = TrackLog(context)
        val area = PlantingArea.forSquad(squadSize)
        do {
            value = withContext(Dispatchers.IO) { log.coverage(System.currentTimeMillis(), area) }
            if (running) delay(COVERAGE_REFRESH_MS)
        } while (running)
    }
    return result
}
