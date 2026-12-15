package io.github.cfuuu.gpsdrifter.ui.map

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.simulation.FlowerCell
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import java.io.File
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint as OsmPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay

/** A request to move the camera; [version] makes repeated jumps to the same point still fire. */
data class CameraJump(val target: GeoPoint, val version: Int)

/** 地圖底圖：圖層與是否使用深色濾鏡。 */
data class MapStyle(val layer: MapLayer, val dark: Boolean)

/** 地圖上要畫的東西：中心點與半徑、路徑點、路線、目前的模擬位置，種花熱區（null 為不顯示），以及蘑菇點與提醒半徑。 */
data class MapOverlays(
    val center: GeoPoint?,
    val radiusMeters: Double?,
    val anchors: List<GeoPoint>,
    val path: List<GeoPoint>?,
    val livePoint: GeoPoint?,
    val closedRoute: Boolean,
    val coverage: Map<FlowerCell, Int>? = null,
    val mushrooms: List<MushroomMarker> = emptyList(),
    val mushroomRadiusMeters: Double = 0.0
)

/** 地圖上的蘑菇點；[ready] 為 false 代表還在重生倒數。 */
data class MushroomMarker(val point: GeoPoint, val ready: Boolean)

/** 鏡頭：起始位置、跳轉要求、是否跟著模擬位置，以及鏡頭改變時的通知。 */
class MapCamera(
    val initialCenter: GeoPoint,
    val initialZoom: Double,
    val jump: CameraJump?,
    val follow: Boolean,
    val onChanged: (GeoPoint, Double) -> Unit
)

/** 地圖上怎麼設點：不能編輯（例如模擬進行中）、只能長按，或單擊與長按都可以（路線模式）。 */
enum class EditInput { NONE, LONG_PRESS, TAP }

/** 使用者在地圖上的編輯動作；[input] 為 [EditInput.NONE] 時一律忽略。 */
class MapEditing(
    val input: EditInput,
    val onLongPress: (GeoPoint) -> Unit,
    val onInsert: (Int, GeoPoint) -> Unit,
    val onCenterMoved: (GeoPoint) -> Unit,
    val onAnchorMoved: (Int, GeoPoint) -> Unit,
    val onAnchorClick: (Int) -> Unit
) {
    val enabled get() = input != EditInput.NONE
}

/**
 * Dark road map: invert the lightness, then rotate hue by 180 degrees so greens and blues keep their
 * colour family (a plain invert turns parks magenta). Same as CSS invert(1) hue-rotate(180deg).
 */
internal val DARK_MAP_FILTER = ColorMatrixColorFilter(
    ColorMatrix(
        floatArrayOf(
            0.574f, -1.430f, -0.144f, 0f, 255f,
            -0.426f, -0.430f, -0.144f, 0f, 255f,
            -0.426f, -1.430f, 0.856f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private const val CAMERA_SAVE_INTERVAL_NS = 700_000_000L
private const val JUMP_ZOOM = 17.0
private const val JUMP_DURATION_MS = 600L
private const val MIN_ZOOM = 3.0
private const val MAX_ZOOM = 20.0
private const val TILE_THREADS = 8
private const val TILE_QUEUE = 80
private const val TILE_OVERSHOOT = 2
private const val TILE_CACHE_MB = 400L
private const val TILE_TRIM_MB = 300L
private const val TILE_KEEP_DAYS = 30L
private const val BYTES_PER_MB = 1024L * 1024
private const val MS_PER_DAY = 24L * 60 * 60 * 1000
private const val LAT_LIMIT = 90.0
private const val LON_LIMIT = 180.0
private const val LON_WRAP = 360.0

internal fun GeoPoint.toOsm() = OsmPoint(latitude, longitude)

internal fun OsmPoint.toApp() = GeoPoint(latitude.coerceIn(-LAT_LIMIT, LAT_LIMIT), wrapLongitude(longitude))

private fun wrapLongitude(lon: Double): Double = ((lon + LON_LIMIT + LON_WRAP) % LON_WRAP) - LON_LIMIT

/** osmdroid map with the app's overlays: center pin, radius circle, route, waypoint pins and live position. */
@Composable
fun OsmMap(
    style: MapStyle,
    overlays: MapOverlays,
    camera: MapCamera,
    editing: MapEditing,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentEditing by rememberUpdatedState(editing)
    val currentOnCamera by rememberUpdatedState(camera.onChanged)
    val currentOverlays by rememberUpdatedState(overlays)

    val holder = remember {
        MapHolder(
            createMapView(context, camera, { currentEditing }, { currentOverlays }) { c, z -> currentOnCamera(c, z) }
        )
    }
    DisposableEffect(holder) {
        onDispose {
            currentOnCamera(holder.view.centerPoint(), holder.view.zoomLevelDouble)
            holder.view.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { holder.view as View },
        update = { refresh(holder, style, overlays, camera, editing) }
    )
}

private fun MapView.centerPoint(): GeoPoint {
    val c = mapCenter
    return GeoPoint(c.latitude.coerceIn(-LAT_LIMIT, LAT_LIMIT), c.longitude.coerceIn(-LON_LIMIT, LON_LIMIT))
}

private fun configureOsmdroid(context: Context) {
    Configuration.getInstance().apply {
        userAgentValue = context.packageName
        // Keep tiles in the app cache so no storage permission is needed.
        // filesDir, not cacheDir: the system may empty cacheDir, and re-downloading tiles is the slow part.
        osmdroidBasePath = File(context.filesDir, "osmdroid")
        osmdroidTileCache = File(context.filesDir, "osmdroid/tiles")
        // Load faster: more parallel downloads, a bigger disk cache, and keep tiles for a month because
        // the tile servers send no useful cache headers.
        tileDownloadThreads = TILE_THREADS.toShort()
        tileFileSystemThreads = TILE_THREADS.toShort()
        tileDownloadMaxQueueSize = TILE_QUEUE.toShort()
        // also load a ring of tiles around the screen, so panning shows map instead of blanks
        cacheMapTileOvershoot = TILE_OVERSHOOT.toShort()
        tileFileSystemMaxQueueSize = TILE_QUEUE.toShort()
        tileFileSystemCacheMaxBytes = TILE_CACHE_MB * BYTES_PER_MB
        tileFileSystemCacheTrimBytes = TILE_TRIM_MB * BYTES_PER_MB
        expirationOverrideDuration = TILE_KEEP_DAYS * MS_PER_DAY
    }
}

private fun createMapView(
    context: Context,
    camera: MapCamera,
    editing: () -> MapEditing,
    overlays: () -> MapOverlays,
    onCamera: (GeoPoint, Double) -> Unit
): MapView {
    configureOsmdroid(context)
    return MapView(context).apply {
        setMultiTouchControls(true)
        isHorizontalMapRepetitionEnabled = false
        isVerticalMapRepetitionEnabled = false
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        minZoomLevel = MIN_ZOOM
        maxZoomLevel = MAX_ZOOM
        controller.setZoom(camera.initialZoom)
        controller.setCenter(camera.initialCenter.toOsm())
        var lastSaved = 0L
        addMapListener(
            object : MapListener {
                private fun maybeSave(): Boolean {
                    val now = System.nanoTime()
                    if (now - lastSaved > CAMERA_SAVE_INTERVAL_NS) {
                        lastSaved = now
                        onCamera(centerPoint(), zoomLevelDouble)
                    }
                    return false
                }

                override fun onScroll(event: ScrollEvent?) = maybeSave()

                override fun onZoom(event: ZoomEvent?) = maybeSave()
            }
        )
        this.overlays.add(longPressOverlay(this, editing, overlays))
    }
}

/**
 * 長按一律可設點；[EditInput.TAP]（路線模式）時單擊也能加點。
 * 落在路線附近時插入兩點之間，否則加在尾端。點在編號標記上的單擊由標記自己處理，不會進到這裡。
 */
private fun longPressOverlay(map: MapView, editing: () -> MapEditing, overlays: () -> MapOverlays) = MapEventsOverlay(
    object : MapEventsReceiver {
        override fun singleTapConfirmedHelper(p: OsmPoint): Boolean = editing().input == EditInput.TAP && addPoint(p)

        override fun longPressHelper(p: OsmPoint): Boolean = addPoint(p)

        private fun addPoint(p: OsmPoint): Boolean {
            val current = editing()
            if (!current.enabled) return false
            val point = p.toApp()
            val index = map.pickInsertIndex(point, overlays())
            if (index == null) current.onLongPress(point) else current.onInsert(index, point)
            return true
        }
    }
)

/** 地圖元件與它最近處理過的鏡頭跳轉編號（同一個跳轉只執行一次）。 */
private class MapHolder(val view: MapView) {
    var handledJump = -1
    val drag = PinDrag()
}

/** 依目前的狀態重畫圖層與標記，並處理鏡頭跳轉與跟隨。 */
private fun refresh(holder: MapHolder, style: MapStyle, overlays: MapOverlays, camera: MapCamera, editing: MapEditing) {
    // 暫停中狀態每秒更新；拖曳標記時先不重畫，放開後會因路徑點改變再重畫。
    if (holder.drag.active) return
    val map = holder.view
    applyStyle(map, style)
    map.overlays.removeAll { it !is MapEventsOverlay }
    overlays.coverage?.let { addCoverage(map, it) }
    addMushrooms(map, overlays)
    addShapes(map, overlays)
    addPins(map, overlays, editing, holder.drag)
    overlays.livePoint?.let { addLivePin(map, it) }

    val jump = camera.jump
    if (jump != null && jump.version != holder.handledJump) {
        holder.handledJump = jump.version
        map.controller.animateTo(jump.target.toOsm(), JUMP_ZOOM, JUMP_DURATION_MS)
    } else if (camera.follow && overlays.livePoint != null) {
        map.controller.setCenter(overlays.livePoint.toOsm())
    }
    map.invalidate()
}
