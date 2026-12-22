package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
        RouteSetup(vm, settings, editable) {
            OptionsToggle(optionsOpen) { optionsOpen = !optionsOpen }
        }
        // 進階選項在模擬中也可以改，會即時送給執行中的模擬。
        if (optionsOpen) RouteOptionsSection(vm, enabled = true)
    }
}

/** 路徑點怎麼連接：規劃狀態與一圈長度、直線或沿道路、規劃失敗時重試；[trailing] 放在按鈕列尾端。 */
@Composable
internal fun RouteSetup(
    vm: DriftViewModel,
    settings: SettingsStore,
    editable: Boolean,
    trailing: @Composable () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 點數已在收合時的摘要裡，這裡不再重複。
        PlanStatus(vm, settings.routePlanning)
        RouteButtons(vm, settings, editable, trailing)
        if (vm.planFailed) {
            Text(stringResource(R.string.route_plan_failed), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun RouteButtons(
    vm: DriftViewModel,
    settings: SettingsStore,
    editable: Boolean,
    trailing: @Composable () -> Unit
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
        trailing()
    }
}

@Composable
private fun OptionsToggle(open: Boolean, onToggle: () -> Unit) {
    TextButton(onClick = onToggle) {
        Text(stringResource(R.string.route_options))
        Icon(
            if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null
        )
    }
}

/**
 * 目前怎麼連接各路徑點（直線、規劃中、或已沿哪種道路規劃），後面接一圈的長度與時間；
 * 行尾的 ⓘ 點一下才顯示插入、刪除路徑點的操作說明。規劃失敗另有錯誤訊息。
 */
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
    val summary = routeSummary(vm)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (summary == null) text else "$text · $summary",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        InfoHint(stringResource(R.string.hint_route_insert))
    }
}

/** 一圈的長度與以目前速度走完要多久；還算不出來時為 null。 */
@Composable
private fun routeSummary(vm: DriftViewModel): String? {
    val meters = vm.lapLengthMeters()
    if (meters <= 0.0 || vm.speedKmh <= 0.0) return null
    val seconds = (meters / (vm.speedKmh / KMH_TO_MPS)).toLong()
    return stringResource(R.string.route_summary, Formatting.distance(meters), Formatting.duration(seconds))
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
