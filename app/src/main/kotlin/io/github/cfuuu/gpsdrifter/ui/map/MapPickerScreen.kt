package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.data.net.PlaceResult
import io.github.cfuuu.gpsdrifter.data.net.PlaceSearch
import io.github.cfuuu.gpsdrifter.data.net.RoutePlanner
import io.github.cfuuu.gpsdrifter.data.net.RoutingProfile
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.home.DriftMode
import kotlinx.coroutines.launch

private val TAIPEI = GeoPoint(25.0330, 121.5654)

/**
 * Full-screen map for choosing the center point (stay / wander) or waypoints (route).
 * With [readOnly] (simulation running) it only shows the live position.
 */
@Composable
fun MapPickerScreen(
    mode: DriftMode,
    initialCenter: GeoPoint?,
    initialWaypoints: List<GeoPoint>,
    radiusMeters: Double?,
    readOnly: Boolean,
    onConfirm: (center: GeoPoint?, waypoints: List<GeoPoint>) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isRoute = mode == DriftMode.ROUTE

    var layer by rememberSaveable { mutableStateOf(MapLayer.GOOGLE_ROAD) }
    var profile by rememberSaveable { mutableStateOf(RoutingProfile.FOOT) }
    var centerFlat by rememberSaveable { mutableStateOf(initialCenter?.let { doubleArrayOf(it.latitude, it.longitude) }) }
    var anchorsFlat by rememberSaveable { mutableStateOf(flatten(if (isRoute) initialWaypoints else emptyList())) }
    var pathFlat by rememberSaveable { mutableStateOf<DoubleArray?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceResult>?>(null) }
    var planning by remember { mutableStateOf(false) }
    var planMessage by remember { mutableStateOf<String?>(null) }
    var jump by remember { mutableStateOf<CameraJump?>(null) }
    var jumpVersion by remember { mutableIntStateOf(0) }

    val center = centerFlat?.let { GeoPoint(it[0], it[1]) }
    val anchors = unflatten(anchorsFlat)
    val path = pathFlat?.let(::unflatten)
    val live = (MockLocationState.status as? MockLocationStatus.Running)?.point
    val canConfirm = !readOnly && if (isRoute) (path ?: anchors).size >= 2 else center != null

    fun jumpTo(point: GeoPoint) {
        jumpVersion++
        jump = CameraJump(point, jumpVersion)
    }

    fun place(point: GeoPoint) {
        if (readOnly) return
        if (isRoute) {
            anchorsFlat = flatten(anchors + point)
            pathFlat = null
            planMessage = null
        } else {
            centerFlat = doubleArrayOf(point.latitude, point.longitude)
        }
    }

    val planFailed = stringResource(R.string.map_plan_failed)
    val planDone = stringResource(R.string.map_plan_done)

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.map_search_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { scope.launch { results = PlaceSearch.search(query) } }) {
                    Text(stringResource(R.string.map_search))
                }
            }
            results?.let { found ->
                if (found.isEmpty()) {
                    Text(stringResource(R.string.map_no_results), color = MaterialTheme.colorScheme.error)
                } else {
                    Column(modifier = Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                        found.forEach { r ->
                            TextButton(
                                onClick = {
                                    jumpTo(r.point)
                                    place(r.point)
                                    results = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(r.name, maxLines = 2) }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                for ((l, label) in listOf(
                    MapLayer.GOOGLE_ROAD to R.string.layer_google_road,
                    MapLayer.GOOGLE_HYBRID to R.string.layer_google_hybrid,
                    MapLayer.GOOGLE_SATELLITE to R.string.layer_google_satellite,
                    MapLayer.OPEN_STREET_MAP to R.string.layer_osm,
                )) {
                    FilterChip(selected = layer == l, onClick = { layer = l }, label = { Text(stringResource(label)) })
                }
            }
        }

        OsmMap(
            layer = layer,
            center = if (isRoute) null else center,
            radiusMeters = if (mode == DriftMode.WANDER) radiusMeters else null,
            anchors = anchors,
            path = path,
            livePoint = live,
            initialCamera = live ?: center ?: anchors.firstOrNull() ?: TAIPEI,
            jump = jump,
            onTap = ::place,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )

        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!readOnly) {
                Text(stringResource(if (isRoute) R.string.map_hint_route else R.string.map_hint_center))
            }
            if (isRoute && !readOnly) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((p, label) in listOf(
                        RoutingProfile.FOOT to R.string.profile_foot,
                        RoutingProfile.BIKE to R.string.profile_bike,
                        RoutingProfile.CAR to R.string.profile_car,
                    )) {
                        FilterChip(selected = profile == p, onClick = { profile = p; pathFlat = null }, label = { Text(stringResource(label)) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = anchors.isNotEmpty(),
                        onClick = { anchorsFlat = flatten(anchors.dropLast(1)); pathFlat = null; planMessage = null },
                    ) { Text(stringResource(R.string.map_undo)) }
                    OutlinedButton(
                        enabled = anchors.isNotEmpty(),
                        onClick = { anchorsFlat = flatten(emptyList()); pathFlat = null; planMessage = null },
                    ) { Text(stringResource(R.string.map_clear)) }
                    OutlinedButton(
                        enabled = anchors.size >= 2 && !planning,
                        onClick = {
                            planning = true
                            planMessage = null
                            scope.launch {
                                val planned = RoutePlanner.plan(anchors, profile)
                                pathFlat = planned?.let(::flatten)
                                planMessage = if (planned == null) planFailed else String.format(planDone, planned.size)
                                planning = false
                            }
                        },
                    ) { Text(stringResource(if (planning) R.string.map_planning else R.string.map_plan_road)) }
                }
                planMessage?.let { Text(it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.map_back)) }
                if (!readOnly) {
                    Button(
                        enabled = canConfirm,
                        onClick = { onConfirm(center, path ?: anchors) },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.map_confirm)) }
                }
            }
        }
    }
}

private fun flatten(points: List<GeoPoint>) = DoubleArray(points.size * 2) {
    if (it % 2 == 0) points[it / 2].latitude else points[it / 2].longitude
}

private fun unflatten(flat: DoubleArray) = List(flat.size / 2) { GeoPoint(flat[it * 2], flat[it * 2 + 1]) }
