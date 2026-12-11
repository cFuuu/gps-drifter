package io.github.cfuuu.gpsdrifter.ui.map

import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import org.osmdroid.events.MapListener
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint as OsmPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

/** A request to move the camera; [version] makes repeated jumps to the same point still fire. */
data class CameraJump(val target: GeoPoint, val version: Int)

/**
 * Dark road map: invert the lightness, then rotate hue by 180 degrees so greens and blues keep their
 * colour family (a plain invert turns parks magenta). Same as CSS invert(1) hue-rotate(180deg).
 */
private val DARK_MAP_FILTER = ColorMatrixColorFilter(
    ColorMatrix(
        floatArrayOf(
            0.574f, -1.430f, -0.144f, 0f, 255f,
            -0.426f, -0.430f, -0.144f, 0f, 255f,
            -0.426f, -1.430f, 0.856f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

private fun GeoPoint.toOsm() = OsmPoint(latitude, longitude)

/** osmdroid map with the app's overlays: center pin, radius circle, route, waypoint pins and live position. */
@Composable
fun OsmMap(
    layer: MapLayer,
    dark: Boolean,
    center: GeoPoint?,
    radiusMeters: Double?,
    anchors: List<GeoPoint>,
    path: List<GeoPoint>?,
    livePoint: GeoPoint?,
    initialCamera: GeoPoint,
    initialZoom: Double,
    onCameraChanged: (GeoPoint, Double) -> Unit,
    jump: CameraJump?,
    onTap: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnCamera by rememberUpdatedState(onCameraChanged)
    val handledJump = remember { intArrayOf(-1) }

    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            // Keep tiles in the app cache so no storage permission is needed.
            // filesDir, not cacheDir: the system may empty cacheDir, and re-downloading tiles is the slow part.
            osmdroidBasePath = File(context.filesDir, "osmdroid")
            osmdroidTileCache = File(context.filesDir, "osmdroid/tiles")
            // Load faster: more parallel downloads, a bigger disk cache, and keep tiles for a month because
            // the tile servers send no useful cache headers.
            tileDownloadThreads = 8
            tileFileSystemThreads = 8
            tileDownloadMaxQueueSize = 80
            cacheMapTileOvershoot = 2 // also load a ring of tiles around the screen, so panning shows map instead of blanks
            tileFileSystemMaxQueueSize = 80
            tileFileSystemCacheMaxBytes = 400L * 1024 * 1024
            tileFileSystemCacheTrimBytes = 300L * 1024 * 1024
            expirationOverrideDuration = 30L * 24 * 60 * 60 * 1000
        }
        MapView(context).apply {
            setMultiTouchControls(true)
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 20.0
            controller.setZoom(initialZoom)
            controller.setCenter(initialCamera.toOsm())
            var lastSaved = 0L
            addMapListener(
                object : MapListener {
                    private fun maybeSave(): Boolean {
                        val now = System.nanoTime()
                        if (now - lastSaved > 700_000_000L) {
                            lastSaved = now
                            val c = mapCenter
                            currentOnCamera(GeoPoint(c.latitude.coerceIn(-90.0, 90.0), c.longitude.coerceIn(-180.0, 180.0)), zoomLevelDouble)
                        }
                        return false
                    }

                    override fun onScroll(event: ScrollEvent?) = maybeSave()

                    override fun onZoom(event: ZoomEvent?) = maybeSave()
                },
            )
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
    DisposableEffect(mapView) {
        onDispose {
            val c = mapView.mapCenter
            currentOnCamera(GeoPoint(c.latitude.coerceIn(-90.0, 90.0), c.longitude.coerceIn(-180.0, 180.0)), mapView.zoomLevelDouble)
            mapView.onDetach()
        }
    }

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
            // Dark theme: invert the road maps. Satellite imagery would look wrong inverted, so it stays as is.
            map.overlayManager.tilesOverlay.setColorFilter(
                if (dark && layer != MapLayer.GOOGLE_SATELLITE && layer != MapLayer.GOOGLE_HYBRID) DARK_MAP_FILTER else null,
            )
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
            pins.forEach { map.overlays += pin(map, it, dot(Color.rgb(229, 57, 53))) }
            livePoint?.let { map.overlays += pin(map, it, dot(Color.rgb(66, 133, 244))) }

            if (jump != null && jump.version != handledJump[0]) {
                handledJump[0] = jump.version
                map.controller.animateTo(jump.target.toOsm(), 17.0, 600L)
            }
            map.invalidate()
        },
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
    setStroke(4, Color.WHITE)
    setSize(36, 36)
}

private fun wrapLongitude(lon: Double): Double = ((lon + 540.0) % 360.0) - 180.0
