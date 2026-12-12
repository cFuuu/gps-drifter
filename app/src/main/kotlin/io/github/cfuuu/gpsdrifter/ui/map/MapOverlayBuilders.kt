package io.github.cfuuu.gpsdrifter.ui.map

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

private const val PIN_SIZE_PX = 36
private const val PIN_STROKE_PX = 4

// 顏色用 ARGB 十六進位常數：圓形範圍、路線（沿道路/直線）與標記。
private const val CENTER_FILL = 0x322196F3
private const val CENTER_STROKE = 0xC82196F3.toInt()
private const val CENTER_STROKE_WIDTH = 3f
private const val ROUTE_ROAD = 0xE6388E3C.toInt()
private const val ROUTE_STRAIGHT = 0xA0FF5722.toInt()
private const val ROUTE_WIDTH = 8f
private const val PIN_RED = 0xFFE53935.toInt()
private const val PIN_BLUE = 0xFF4285F4.toInt()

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
            setPoints((path ?: overlays.anchors).map { it.toOsm() })
            outlinePaint.color = if (path != null) ROUTE_ROAD else ROUTE_STRAIGHT
            outlinePaint.strokeWidth = ROUTE_WIDTH
            setOnClickListener { _, _, _ -> false }
        }
    }
}

/** 中心點或路徑點：沒有模擬進行時可以長按拖曳，路徑點可以點一下刪除。 */
internal fun addPins(map: MapView, overlays: MapOverlays, editing: MapEditing) {
    val icon = dot(PIN_RED)
    val center = overlays.center
    if (center != null) {
        map.overlays += pin(map, center, icon).apply {
            if (editing.enabled) onDragEnd { editing.onCenterMoved(it) }
        }
        return
    }
    overlays.anchors.forEachIndexed { index, point ->
        map.overlays += pin(map, point, icon).apply {
            if (editing.enabled) {
                onDragEnd { editing.onAnchorMoved(index, it) }
                setOnMarkerClickListener { _, _ ->
                    editing.onAnchorClick(index)
                    true
                }
            }
        }
    }
}

internal fun addLivePin(map: MapView, point: GeoPoint) {
    map.overlays += pin(map, point, dot(PIN_BLUE))
}

private fun Marker.onDragEnd(onMoved: (GeoPoint) -> Unit) {
    isDraggable = true
    setOnMarkerDragListener(
        object : Marker.OnMarkerDragListener {
            override fun onMarkerDrag(marker: Marker?) = Unit

            override fun onMarkerDragEnd(marker: Marker?) {
                marker?.let { onMoved(it.position.toApp()) }
            }

            override fun onMarkerDragStart(marker: Marker?) = Unit
        }
    )
}

private fun pin(map: MapView, point: GeoPoint, icon: GradientDrawable) = Marker(map).apply {
    position = point.toOsm()
    setInfoWindow(null)
    setOnMarkerClickListener { _, _ -> false } // let taps fall through to the map
    setIcon(icon)
    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
}

private fun dot(fill: Int) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(fill)
    setStroke(PIN_STROKE_PX, Color.WHITE)
    setSize(PIN_SIZE_PX, PIN_SIZE_PX)
}
