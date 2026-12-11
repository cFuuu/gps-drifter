package io.github.cfuuu.gpsdrifter.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.cfuuu.gpsdrifter.data.net.PlaceResult
import io.github.cfuuu.gpsdrifter.data.net.PlaceSearch
import io.github.cfuuu.gpsdrifter.data.net.RoutePlanner
import io.github.cfuuu.gpsdrifter.data.net.RoutingProfile
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.map.CameraJump
import kotlinx.coroutines.launch

/** What the user is setting up on the map. Survives rotation; the running state lives in the service. */
class DriftViewModel : ViewModel() {
    var mode by mutableStateOf(DriftMode.STATIONARY)
    var transport by mutableStateOf(RoutingProfile.FOOT)
        private set
    var center by mutableStateOf<GeoPoint?>(null)
    var radiusMeters by mutableDoubleStateOf(30.0)
    var speed by mutableDoubleStateOf(RoutingProfile.FOOT.defaultSpeedMetersPerSecond)
    var patrol by mutableStateOf(PatrolMode.LOOP)

    var anchors by mutableStateOf<List<GeoPoint>>(emptyList())
        private set
    var roadPath by mutableStateOf<List<GeoPoint>?>(null)
        private set

    var query by mutableStateOf("")
    var results by mutableStateOf<List<PlaceResult>?>(null)
    var planning by mutableStateOf(false)
        private set
    var planFailed by mutableStateOf(false)
        private set
    var jump by mutableStateOf<CameraJump?>(null)
        private set

    private var jumpVersion = 0

    /** Changing transport also resets the speed to that transport's usual pace and invalidates planned roads. */
    fun selectTransport(value: RoutingProfile) {
        transport = value
        speed = value.defaultSpeedMetersPerSecond
        roadPath = null
    }

    fun onMapTap(point: GeoPoint) {
        when (mode) {
            DriftMode.ROUTE -> {
                anchors = anchors + point
                roadPath = null
                planFailed = false
            }
            else -> center = point
        }
    }

    fun undoPoint() {
        anchors = anchors.dropLast(1)
        roadPath = null
    }

    fun clearPoints() {
        anchors = emptyList()
        roadPath = null
        planFailed = false
    }

    fun loadRoute(points: List<GeoPoint>, patrolMode: PatrolMode) {
        mode = DriftMode.ROUTE
        anchors = points
        roadPath = null
        patrol = patrolMode
        jumpTo(points.first())
    }

    fun loadPlace(point: GeoPoint) {
        if (mode == DriftMode.ROUTE) mode = DriftMode.STATIONARY
        center = point
        jumpTo(point)
    }

    fun jumpTo(point: GeoPoint) {
        jumpVersion++
        jump = CameraJump(point, jumpVersion)
    }

    fun search() {
        val text = query
        viewModelScope.launch { results = PlaceSearch.search(text) }
    }

    fun pickSearchResult(result: PlaceResult) {
        results = null
        if (mode == DriftMode.ROUTE) {
            onMapTap(result.point)
        } else {
            center = result.point
        }
        jumpTo(result.point)
    }

    fun planRoad() {
        val points = anchors
        if (points.size < 2 || planning) return
        planning = true
        planFailed = false
        viewModelScope.launch {
            val planned = RoutePlanner.plan(points, transport)
            // Ignore the answer if the user edited the points while it was loading.
            if (points == anchors) {
                roadPath = planned
                planFailed = planned == null
            }
            planning = false
        }
    }

    fun buildSpec(strength: DriftStrength) =
        SpecBuilder.build(mode, center, radiusMeters, anchors, roadPath, speed, patrol, strength)
}
