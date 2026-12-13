package io.github.cfuuu.gpsdrifter.ui.map

import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.simulation.Respawn

private const val MILLIS_PER_MINUTE = 60_000L

/** 蘑菇點的地圖標記；倒數狀態以畫面重組當下的時間計算（模擬中每秒更新）。 */
internal fun mushroomMarkers(library: LibraryStore, respawnMinutes: Int): List<MushroomMarker> {
    val now = System.currentTimeMillis()
    val respawnMs = respawnMinutes * MILLIS_PER_MINUTE
    return library.library.mushrooms.map { spot ->
        MushroomMarker(spot.point, spot.clearedAtMs?.let { Respawn.remainingMs(it, respawnMs, now) == 0L } ?: true)
    }
}
