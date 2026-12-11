package io.github.cfuuu.gpsdrifter.ui.map

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import java.io.File
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint as OsmPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

/** A request to move the camera; [version] makes repeated jumps to the same point still fire. */
data class CameraJump(val target: GeoPoint, val version: Int)

private fun GeoPoint.toOsm() = OsmPoint(latitude, longitude)

/** osmdroid map with the app's overlays: center pin, radius circle, route, waypoint pins and live position. */
@Composable
fun OsmMap(
    layer: MapLayer,
    center: GeoPoint?,
    radiusMeters: Double?,
    anchors: List<GeoPoint>,
    path: List<GeoPoint>?,
    livePoint: GeoPoint?,
    initialCamera: GeoPoint,
    jump: CameraJump?,
    onTap: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentOnTap by rememberUpdatedState(onTap)
    val handledJump = remember { intArrayOf(-1) }

    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            // Keep tiles in the app cache so no storage permission is needed.
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
            // Load faster: more parallel downloads, a bigger disk cache, and keep tiles for a week because
            // the tile servers send no useful cache headers.
            tileDownloadThreads = 8
            tileFileSystemThreads = 8
            tileDownloadMaxQueueSize = 80
            tileFileSystemMaxQueueSize = 80
            tileFileSystemCacheMaxBytes = 600L * 1024 * 1024
            tileFileSystemCacheTrimBytes = 450L * 1024 * 1024
            expirationOverrideDuration = 7L * 24 * 60 * 60 * 1000
        }
        MapView(context).apply {
            setMultiTouchControls(true)
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 20.0
            controller.setZoom(16.0)
            controller.setCenter(initialCamera.toOsm())
            overlays.add(
                MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: OsmPoint): Boolean {
                            currentOnTap(GeoPoint(p.latitude.coerceIn(-90.0, 90.0), wrapLongitude(p.longitude)))
                            return true
                        }

                        override fun longPressHelper(p: OsmPoint): Boolean = false
                    },
                ),
            )
        }
    }
    DisposableEffect(mapView) { onDispose { mapView.onDetach() } }

    AndroidView(
        modifier = modifier,
        factory = { mapView as View },
        update = { view ->
            val map = view as MapView
            if (map.tag != layer) {
                map.setTileSource(layer.tileSource())
                map.tag = layer
                // Google tiles are already 512 px; OSM only has 256 px tiles, which need scaling to stay legible.
                map.isTilesScaledToDpi = layer == MapLayer.OPEN_STREET_MAP
            }
            map.overlays.removeAll { it !is MapEventsOverlay }

            if (center != null && radiusMeters != null) {
                map.overlays += Polygon(map).apply {
                    points = Polygon.pointsAsCircle(center.toOsm(), radiusMeters)
                    fillPaint.color = Color.argb(50, 33, 150, 243)
                    outlinePaint.color = Color.argb(200, 33, 150, 243)
                    outlinePaint.strokeWidth = 3f
                    setOnClickListener { _, _, _ -> false }
                }
            }
            if (path != null || anchors.size >= 2) {
                map.overlays += Polyline(map).apply {
                    setPoints((path ?: anchors).map { it.toOsm() })
                    outlinePaint.color = if (path != null) Color.argb(230, 56, 142, 60) else Color.argb(160, 255, 87, 34)
                    outlinePaint.strokeWidth = 8f
                    setOnClickListener { _, _, _ -> false }
                }
            }
            val pins = if (center != null) listOf(center) else anchors
            pins.forEach { map.overlays += pin(map, it, null) }
            livePoint?.let { map.overlays += pin(map, it, liveDot()) }

            if (jump != null && jump.version != handledJump[0]) {
                handledJump[0] = jump.version
                map.controller.animateTo(jump.target.toOsm(), 17.0, 600L)
            }
            map.invalidate()
        },
    )
}

private fun pin(map: MapView, point: GeoPoint, icon: GradientDrawable?) = Marker(map).apply {
    position = point.toOsm()
    setInfoWindow(null)
    setOnMarkerClickListener { _, _ -> false } // let taps fall through to the map
    if (icon != null) {
        setIcon(icon)
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
    } else {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
    }
}

private fun liveDot() = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(Color.rgb(66, 133, 244))
    setStroke(4, Color.WHITE)
    setSize(36, 36)
}

private fun wrapLongitude(lon: Double): Double = ((lon + 540.0) % 360.0) - 180.0
