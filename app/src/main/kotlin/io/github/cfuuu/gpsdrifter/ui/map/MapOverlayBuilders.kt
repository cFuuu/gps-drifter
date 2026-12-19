package io.github.cfuuu.gpsdrifter.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.drawable.Drawable
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.simulation.FlowerCell
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.RouteLegs
import io.github.cfuuu.gpsdrifter.ui.state.SegmentPicker
import io.github.cfuuu.gpsdrifter.ui.state.Vec2
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

// 顏色用 ARGB 十六進位常數：圓形範圍、路線（沿道路/直線）與標記。
private const val CENTER_FILL = 0x322196F3
private const val CENTER_STROKE = 0xC82196F3.toInt()
private const val CENTER_STROKE_WIDTH = 3f
private const val ROUTE_ROAD = 0xE6388E3C.toInt()
private const val ROUTE_STRAIGHT = 0xA0FF5722.toInt()
private const val ROUTE_WIDTH = 8f

// 種花熱區：種過 1 次、2 次、3 次以上（粉紅色，越多次越不透明）。
private const val COVERAGE_ONCE = 0x50EC407A
private const val COVERAGE_TWICE = 0x8CEC407A.toInt()
private const val COVERAGE_MANY = 0xC8EC407A.toInt()
private val COVERAGE_COLORS = intArrayOf(COVERAGE_ONCE, COVERAGE_TWICE, COVERAGE_MANY)
private const val COVERAGE_MIN_ZOOM = 16.0

// 蘑菇點：可打（橘）、重生倒數中（灰）。
private const val MUSHROOM_READY_FILL = 0x40FF9800
private const val MUSHROOM_READY_STROKE = 0xD0FF9800.toInt()
private const val MUSHROOM_WAIT_FILL = 0x309E9E9E
private const val MUSHROOM_WAIT_STROKE = 0xA09E9E9E.toInt()

internal fun applyStyle(map: MapView, style: MapStyle) {
    if (map.tag != style.layer) {
        map.setTileSource(style.layer.tileSource())
        map.tag = style.layer
        // Google tiles are already 512 px; OSM only has 256 px tiles, which need scaling to stay legible.
        map.isTilesScaledToDpi = style.layer == MapLayer.OPEN_STREET_MAP
    }
    // Dark theme: invert the road maps. Satellite imagery would look wrong inverted, so it stays as is.
    val satellite = style.layer == MapLayer.GOOGLE_SATELLITE || style.layer == MapLayer.GOOGLE_HYBRID
    map.overlayManager.tilesOverlay.setColorFilter(if (style.dark && !satellite) DARK_MAP_FILTER else null)
}

/** 種花覆蓋熱區：一個 overlay 只畫畫面內的格子；種過越多次顏色越深。 */
internal fun addCoverage(map: MapView, visits: Map<FlowerCell, Int>) {
    if (visits.isNotEmpty()) map.overlays += CoverageOverlay(visits)
}

private class CoverageOverlay(private val visits: Map<FlowerCell, Int>) : Overlay() {
    private val paint = Paint().apply { style = Paint.Style.FILL }
    private val sw = Point()
    private val ne = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        // 格子約 5m，縮太小時一格不到一個像素，乾脆不畫。
        if (shadow || mapView.zoomLevelDouble < COVERAGE_MIN_ZOOM) return
        val box = mapView.boundingBox
        val projection = mapView.projection
        for ((cell, count) in visits) {
            val south = cell.southWest
            val north = cell.northEast
            val outside =
                north.latitude < box.latSouth ||
                    south.latitude > box.latNorth ||
                    north.longitude < box.lonWest ||
                    south.longitude > box.lonEast
            if (outside) continue
            projection.toPixels(south.toOsm(), sw)
            projection.toPixels(north.toOsm(), ne)
            paint.color = COVERAGE_COLORS[(count - 1).coerceIn(0, COVERAGE_COLORS.lastIndex)]
            canvas.drawRect(
                minOf(sw.x, ne.x).toFloat(),
                minOf(sw.y, ne.y).toFloat(),
                maxOf(sw.x, ne.x).toFloat(),
                maxOf(sw.y, ne.y).toFloat(),
                paint
            )
        }
    }
}

/** 蘑菇點：畫出提醒半徑的圓，中央放蘑菇圖示（和中心點的藍點區分）；可打的是橘色，重生倒數中是灰色。 */
internal fun addMushrooms(map: MapView, overlays: MapOverlays) {
    if (overlays.mushrooms.isEmpty()) return
    val readyIcon = mushroomIcon(map.resources, ready = true)
    val waitIcon = mushroomIcon(map.resources, ready = false)
    overlays.mushrooms.forEach { marker ->
        map.overlays += Polygon(map).apply {
            points = Polygon.pointsAsCircle(marker.point.toOsm(), overlays.mushroomRadiusMeters)
            fillPaint.color = if (marker.ready) MUSHROOM_READY_FILL else MUSHROOM_WAIT_FILL
            outlinePaint.color = if (marker.ready) MUSHROOM_READY_STROKE else MUSHROOM_WAIT_STROKE
            outlinePaint.strokeWidth = CENTER_STROKE_WIDTH
            setOnClickListener { _, _, _ -> false }
        }
        map.overlays += pin(map, marker.point, if (marker.ready) readyIcon else waitIcon)
    }
}

internal fun addShapes(map: MapView, overlays: MapOverlays) {
    val center = overlays.center
    val radius = overlays.radiusMeters
    if (center != null && radius != null) {
        map.overlays += Polygon(map).apply {
            points = Polygon.pointsAsCircle(center.toOsm(), radius)
            fillPaint.color = CENTER_FILL
            outlinePaint.color = CENTER_STROKE
            outlinePaint.strokeWidth = CENTER_STROKE_WIDTH
            setOnClickListener { _, _, _ -> false }
        }
    }
    val path = overlays.path
    if (path != null || overlays.anchors.size >= 2) {
        map.overlays += Polyline(map).apply {
            // 循環模式畫出回到起點的那一段（沿道路規劃的循環路線本身已接回起點）。
            val points = path ?: overlays.anchors
            val drawn = if (overlays.closedRoute && points.last() != points.first()) points + points.first() else points
            setPoints(drawn.map { it.toOsm() })
            outlinePaint.color = if (path != null) ROUTE_ROAD else ROUTE_STRAIGHT
            outlinePaint.strokeWidth = ROUTE_WIDTH
            setOnClickListener { _, _, _ -> false }
        }
    }
}

/** 中心點或路徑點：沒有模擬進行或路線暫停時可以長按拖曳，路徑點可以點一下刪除。 */
internal fun addPins(map: MapView, overlays: MapOverlays, editing: MapEditing, drag: PinDrag) {
    val center = overlays.center
    if (center != null) {
        map.overlays += pin(map, center, centerDotIcon(map.resources)).apply {
            if (editing.enabled) onDragEnd(drag) { editing.onCenterMoved(it) }
        }
        return
    }
    // 第 2 點起在標記旁寫與上一點的距離（沿道路規劃時量道路長度）。
    val legs = RouteLegs.distancesFromPrevious(overlays.anchors, overlays.path)
    overlays.anchors.forEachIndexed { index, point ->
        val icon = numberedPinIcon(map.resources, index + 1, legs[index]?.let(Formatting::distance))
        map.overlays += pin(map, point, icon.drawable, Marker.ANCHOR_BOTTOM).apply {
            setAnchor(icon.anchorU, Marker.ANCHOR_BOTTOM)
            if (editing.enabled) {
                onDragEnd(drag) { editing.onAnchorMoved(index, it) }
                setOnMarkerClickListener { _, _ ->
                    editing.onAnchorClick(index)
                    true
                }
            }
        }
    }
}

internal fun addLivePin(map: MapView, point: GeoPoint) {
    map.overlays += pin(map, point, liveDotIcon(map.resources))
}

/** 是否正在拖曳標記；拖曳中重建標記會讓 osmdroid 失去拖曳中的那一個。 */
internal class PinDrag {
    var active = false
}

private fun Marker.onDragEnd(drag: PinDrag, onMoved: (GeoPoint) -> Unit) {
    isDraggable = true
    setOnMarkerDragListener(
        object : Marker.OnMarkerDragListener {
            override fun onMarkerDrag(marker: Marker?) = Unit

            override fun onMarkerDragEnd(marker: Marker?) {
                drag.active = false
                marker?.let { onMoved(it.position.toApp()) }
            }

            override fun onMarkerDragStart(marker: Marker?) {
                drag.active = true
            }
        }
    )
}

private fun pin(map: MapView, point: GeoPoint, icon: Drawable, anchorV: Float = Marker.ANCHOR_CENTER) =
    Marker(map).apply {
        position = point.toOsm()
        setInfoWindow(null)
        setOnMarkerClickListener { _, _ -> false } // let taps fall through to the map
        setIcon(icon)
        setAnchor(Marker.ANCHOR_CENTER, anchorV)
    }

/** 長按離路線多近（dp）才算「插在線上」。 */
private const val INSERT_HIT_DP = 40f

/**
 * 長按落點若靠近路線（INSERT_HIT_DP 內，以目前投影的螢幕像素計算），回傳應插入 anchors 的索引；否則 null。
 * 有道路路徑時，先找最近的路徑線段，再對回它所屬的航點間隔。
 */
internal fun MapView.pickInsertIndex(point: GeoPoint, overlays: MapOverlays): Int? {
    val anchors = overlays.anchors
    if (overlays.center != null || anchors.size < 2) return null
    val proj = projection
    fun toPixel(p: GeoPoint): Vec2 {
        val px = proj.toPixels(p.toOsm(), null)
        return Vec2(px.x.toDouble(), px.y.toDouble())
    }
    val maxDistance = (INSERT_HIT_DP * resources.displayMetrics.density).toDouble()
    val tap = toPixel(point)
    val path = overlays.path
    return if (path != null) {
        val pathPx = path.map(::toPixel)
        SegmentPicker.nearestSegment(pathPx, false, tap, maxDistance)?.let {
            SegmentPicker.anchorGapForPathSegment(pathPx, anchors.map(::toPixel), it) + 1
        }
    } else {
        SegmentPicker.nearestSegment(anchors.map(::toPixel), overlays.closedRoute, tap, maxDistance)?.plus(1)
    }
}
