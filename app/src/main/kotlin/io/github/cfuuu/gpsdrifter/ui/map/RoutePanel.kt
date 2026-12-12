package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.RoutePlanning
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

private const val KMH_TO_MPS = 3.6

private fun RoutePlanning.defaultSpeedKmh(): Double? = when (this) {
    RoutePlanning.FOOT -> SpeedPresets.WALK
    RoutePlanning.BIKE -> SpeedPresets.BIKE
    RoutePlanning.CAR -> SpeedPresets.DRIVE
    RoutePlanning.STRAIGHT -> null
}

/** 路線模式的面板：路徑點、規劃方式、全長與一圈時間，以及進階選項。 */
@Composable
internal fun RouteSection(vm: DriftViewModel, settings: SettingsStore, editable: Boolean) {
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (vm.anchors.isNotEmpty()) {
            Text(
                stringResource(R.string.points_count, (vm.roadPath ?: vm.anchors).size),
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (vm.anchors.size >= 2) {
            Text(stringResource(R.string.hint_route_insert), style = MaterialTheme.typography.bodySmall)
        }
        PlanningChips(vm, settings, editable)
        RouteButtons(vm, settings, editable, optionsOpen) { optionsOpen = !optionsOpen }
        if (vm.planFailed) {
            Text(stringResource(R.string.route_plan_failed), color = MaterialTheme.colorScheme.error)
        }
        RouteSummary(vm)
        RouteOptionsSection(vm, editable, optionsOpen)
    }
}

/** 交通方式：切換時一併帶入該方式的預設速度。 */
@Composable
private fun PlanningChips(vm: DriftViewModel, settings: SettingsStore, editable: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        for ((value, icon, label) in listOf(
            Triple(RoutePlanning.FOOT, Icons.AutoMirrored.Filled.DirectionsWalk, R.string.plan_foot),
            Triple(RoutePlanning.BIKE, Icons.AutoMirrored.Filled.DirectionsBike, R.string.plan_bike),
            Triple(RoutePlanning.CAR, Icons.Filled.DirectionsCar, R.string.plan_car),
            Triple(RoutePlanning.STRAIGHT, Icons.Filled.Timeline, R.string.plan_straight)
        )) {
            IconChoiceChip(
                choice = IconChoice(icon, stringResource(label)),
                selected = settings.routePlanning == value,
                enabled = editable,
                modifier = Modifier.weight(1f),
                onClick = {
                    settings.updateRoutePlanning(value)
                    value.defaultSpeedKmh()?.let { vm.speedKmh = it }
                }
            )
        }
    }
}

@Composable
private fun RouteButtons(
    vm: DriftViewModel,
    settings: SettingsStore,
    editable: Boolean,
    optionsOpen: Boolean,
    onToggleOptions: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val hasPoints = editable && vm.anchors.isNotEmpty()
        HintedIconButton(stringResource(R.string.route_undo), Icons.AutoMirrored.Filled.Undo, hasPoints, vm::undoPoint)
        HintedIconButton(stringResource(R.string.route_clear), Icons.Filled.DeleteSweep, hasPoints, vm::clearPoints)
        val profile = settings.routePlanning.profile
        if (profile != null && (vm.planFailed || vm.planning)) {
            OutlinedButton(enabled = editable && !vm.planning, onClick = { vm.planRoad(profile) }) {
                Text(stringResource(if (vm.planning) R.string.route_planning else R.string.route_plan_retry))
            }
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onToggleOptions) {
            Text(stringResource(R.string.route_options))
            Icon(
                if (optionsOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null
            )
        }
    }
}

/** 一圈的長度與以目前速度走完要多久。 */
@Composable
private fun RouteSummary(vm: DriftViewModel) {
    val meters = vm.lapLengthMeters()
    if (meters <= 0.0 || vm.speedKmh <= 0.0) return
    val seconds = (meters / (vm.speedKmh / KMH_TO_MPS)).toLong()
    Text(
        stringResource(R.string.route_summary, Formatting.distance(meters), Formatting.duration(seconds)),
        style = MaterialTheme.typography.bodySmall
    )
}

// 各選項的可選值（圈數 0 = 不限、浮動 0 = 固定、停留 0 = 不停留）。
@Suppress("MagicNumber")
private val LAP_CHOICES = listOf(0, 1, 3, 5, 10)

@Suppress("MagicNumber")
private val VARIATION_CHOICES = listOf(0, 10, 20, 30)

@Suppress("MagicNumber")
private val DWELL_CHOICES = listOf(0, 5, 10, 30, 60)

/** 進階選項：循環次數、速度浮動範圍、每個路徑點的停留時間。 */
@Composable
private fun RouteOptionsSection(vm: DriftViewModel, editable: Boolean, open: Boolean) {
    if (!open) return
    val unlimited = stringResource(R.string.option_unlimited)
    val fixed = stringResource(R.string.option_fixed)
    val none = stringResource(R.string.option_none)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceRow(
            R.string.option_laps,
            LAP_CHOICES.map { (if (it == 0) unlimited else "$it") to it },
            vm.routeLaps,
            editable
        ) { vm.routeLaps = it }
        ChoiceRow(
            R.string.option_variation,
            VARIATION_CHOICES.map { (if (it == 0) fixed else "±$it%") to it },
            vm.speedVariationPercent,
            editable
        ) { vm.speedVariationPercent = it }
        ChoiceRow(
            R.string.option_dwell,
            DWELL_CHOICES.map { (if (it == 0) none else stringResource(R.string.option_seconds, it)) to it },
            vm.dwellSeconds,
            editable
        ) { vm.dwellSeconds = it }
    }
}

@Composable
private fun ChoiceRow(
    title: Int,
    options: List<Pair<String, Int>>,
    selected: Int,
    enabled: Boolean,
    onPick: (Int) -> Unit
) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            options.forEach { (label, value) ->
                FilterChip(
                    selected = selected == value,
                    enabled = enabled,
                    onClick = { onPick(value) },
                    label = { Text(label) }
                )
            }
        }
    }
}
