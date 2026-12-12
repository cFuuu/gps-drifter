package io.github.cfuuu.gpsdrifter.data.library

import io.github.cfuuu.gpsdrifter.simulation.GpxFile
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode

/** 把 GPX 內容併入資料庫：路線預設為 LOOP 巡邏，航點成為喜好地點；空名稱以 fallback 取代。 */
fun Library.withImported(file: GpxFile, routeFallback: String, placeFallback: String): Library {
    var nextId = nextId()
    val newRoutes = file.routes.map {
        SavedRoute(nextId++, it.name.ifBlank { routeFallback }, it.points, PatrolMode.LOOP)
    }
    val newPlaces = file.waypoints.map {
        FavoritePlace(nextId++, it.name.ifBlank { placeFallback }, it.point)
    }
    return copy(places = places + newPlaces, routes = routes + newRoutes)
}

/** 匯入 GPX：一次寫入所有路線與地點。 */
fun LibraryStore.importGpx(gpx: GpxFile, routeFallback: String, placeFallback: String) =
    update { it.withImported(gpx, routeFallback, placeFallback) }
