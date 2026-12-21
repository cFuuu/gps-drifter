package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.map.Formatting
import io.github.cfuuu.gpsdrifter.ui.map.ModeIcons

// 收藏頁卡片的類型圖示與第二行文字。

/** 地點的類型圖示。 */
internal val PlaceIcon: ImageVector get() = Icons.Filled.Place

/** 路線依巡邏方式的類型圖示。 */
internal fun PatrolMode.icon(): ImageVector = when (this) {
    PatrolMode.LOOP -> ModeIcons.Loop
    PatrolMode.PING_PONG -> ModeIcons.PingPong
}

/** 地點卡片第二行：有地圖中心時顯示距離，否則顯示座標。 */
@Composable
internal fun placeSubtitle(point: GeoPoint, center: GeoPoint?): String = center?.let {
    stringResource(R.string.place_distance, Formatting.distance(GeoMath.distanceMeters(it, point)))
} ?: formatPoint(point)

/** 路線卡片第二行：「N 個點 · 循環／來回 · 約 X km」；長度是路徑點間的直線距離，沿道路走會比較長。 */
@Composable
internal fun routeSubtitle(route: SavedRoute): String {
    val length = Formatting.distance(GeoMath.patrolLengthMeters(route.waypoints, route.patrol))
    val res = when (route.patrol) {
        PatrolMode.LOOP -> R.string.route_card_loop
        PatrolMode.PING_PONG -> R.string.route_card_ping_pong
    }
    return stringResource(res, route.waypoints.size, length)
}
