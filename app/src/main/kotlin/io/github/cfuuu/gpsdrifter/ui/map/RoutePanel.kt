package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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

/** 路線模式的面板：路徑點、直線或沿道路、全長與一圈時間，以及進階選項。 */
@Composable
internal fun RouteSection(vm: DriftViewModel, settings: SettingsStore, editable: Boolean) {
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (vm.anchors.isNotEmpty()) {
            Text(stringResource(R.string.points_count, vm.anchors.size), style = MaterialTheme.typography.bodySmall)
        }
        PlanStatus(vm, settings.routePlanning)
        if (vm.anchors.size >= 2) {
            Text(stringResource(R.string.hint_route_insert), style = MaterialTheme.typography.bodySmall)
        }
        RouteButtons(vm, settings, editable, optionsOpen) { optionsOpen = !optionsOpen }
        if (vm.planFailed) {
            Text(stringResource(R.string.route_plan_failed), color = MaterialTheme.colorScheme.error)
        }
        RouteSummary(vm)
        // 進階選項在模擬中也可以改，會即時送給執行中的模擬。
        RouteOptionsSection(vm, enabled = true, open = optionsOpen)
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
        StraightToggle(vm, settings, editable)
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

/** 目前怎麼連接各路徑點：直線、規劃中、或已沿哪種道路規劃；規劃失敗另有錯誤訊息。 */
@Composable
private fun PlanStatus(vm: DriftViewModel, planning: RoutePlanning) {
    if (vm.anchors.size < 2 || vm.planFailed) return
    val road = when (planning) {
        RoutePlanning.FOOT -> R.string.plan_foot
        RoutePlanning.BIKE -> R.string.plan_bike
        RoutePlanning.CAR -> R.string.plan_car
        RoutePlanning.STRAIGHT -> null
    }
    val text = when {
        road == null -> stringResource(R.string.plan_status_straight)
        vm.roadPath != null -> stringResource(R.string.plan_status_road, stringResource(road))
        else -> stringResource(R.string.plan_status_planning, stringResource(road))
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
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
private fun RouteOptionsSection(vm: DriftViewModel, enabled: Boolean, open: Boolean) {
    if (!open) return
    val unlimited = stringResource(R.string.option_unlimited)
    val fixed = stringResource(R.string.option_fixed)
    val none = stringResource(R.string.option_none)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceRow(
            R.string.option_laps,
            LAP_CHOICES.map { (if (it == 0) unlimited else "$it") to it },
            vm.routeLaps,
            enabled
        ) { vm.routeLaps = it }
        ChoiceRow(
            R.string.option_variation,
            VARIATION_CHOICES.map { (if (it == 0) fixed else "±$it%") to it },
            vm.speedVariationPercent,
            enabled
        ) { vm.speedVariationPercent = it }
        // 抵達路徑點：停留秒數後自動繼續，或停下等「繼續」（等待時不需要停留秒數）。
        ChoiceRow(
            R.string.option_arrival,
            listOf(stringResource(R.string.arrival_mode_dwell) to 0, stringResource(R.string.arrival_mode_wait) to 1),
            if (vm.waitAtStops) 1 else 0,
            enabled
        ) { vm.waitAtStops = it == 1 }
        if (!vm.waitAtStops) {
            ChoiceRow(
                R.string.option_dwell,
                DWELL_CHOICES.map { (if (it == 0) none else "$it") to it },
                vm.dwellSeconds,
                enabled
            ) { vm.dwellSeconds = it }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ChoiceRow(
    title: Int,
    options: List<Pair<String, Int>>,
    selected: Int,
    enabled: Boolean,
    onPick: (Int) -> Unit
) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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

/** 開關：直線連接各路徑點，不查道路（選取時用主色並寫出「直線」，免得被當成規劃按鈕）；關掉時回到自動規劃，依目前速度選人行、單車或汽車道路。與設定頁的規劃方式共用同一個設定值。 */
@Composable
private fun StraightToggle(vm: DriftViewModel, settings: SettingsStore, editable: Boolean) {
    val straight = settings.routePlanning == RoutePlanning.STRAIGHT
    val label = stringResource(R.string.plan_straight)
    Hint(label) {
        FilterChip(
            selected = straight,
            enabled = editable,
            onClick = {
                if (straight) settings.routePlanningAuto = true
                settings.updateRoutePlanning(if (straight) planningForSpeed(vm.speedKmh) else RoutePlanning.STRAIGHT)
            },
            label = { Text(label) },
            leadingIcon = { Icon(Icons.Filled.Timeline, contentDescription = null) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
            )
        )
    }
}
