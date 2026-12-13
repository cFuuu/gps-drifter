package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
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
private val LAP_CHOICES = listOf(0, 1, 2, 5)

@Suppress("MagicNumber")
private val VARIATION_CHOICES = listOf(0, 10, 20, 30)

@Suppress("MagicNumber")
private val DWELL_CHOICES = listOf(0, 5, 10, 30, 60)

/** 進階選項：循環次數、速度浮動範圍、每個路徑點的停留時間。 */
@Composable
private fun RouteOptionsSection(vm: DriftViewModel, enabled: Boolean, open: Boolean) {
    if (!open) return
    val fixed = stringResource(R.string.option_fixed)
    val none = stringResource(R.string.option_none)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LapsRow(vm, enabled)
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

/** 自訂圈數的上限。 */
private const val MAX_CUSTOM_LAPS = 999
private const val MAX_LAP_DIGITS = 3

// 圈數列各晶片的寬度權重（數字晶片為 1）。
private const val UNLIMITED_WEIGHT = 1.6f
private const val CUSTOM_WEIGHT = 2.6f
private val LAP_CHIP_CORNER = 8.dp

// 晶片高 32dp、觸控區 48dp，上下各多 8dp。
private val LAP_ROW_VERTICAL_PADDING = 8.dp

/** 圈數：常用的幾個值加上「自訂」；目前圈數不在常用值內時，自訂晶片顯示該值並為選取狀態。 */
@Composable
private fun LapsRow(vm: DriftViewModel, enabled: Boolean) {
    var dialogOpen by rememberSaveable { mutableStateOf(false) }
    val custom = vm.routeLaps !in LAP_CHOICES
    // 開對話框前先放掉地圖頁的焦點（搜尋框），關閉後鍵盤才不會跳到搜尋框上。
    val focusManager = LocalFocusManager.current
    Column {
        Text(stringResource(R.string.option_laps), style = MaterialTheme.typography.titleSmall)
        // 固定一排：寬度依權重分配，「自訂」要放得下「自訂 999」所以較寬。
        // 上下補上晶片原有的觸控留白，與其他選項列的間距一致。
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = LAP_ROW_VERTICAL_PADDING)
        ) {
            LAP_CHOICES.forEach { laps ->
                LapChip(
                    text = if (laps == 0) stringResource(R.string.option_unlimited) else "$laps",
                    selected = vm.routeLaps == laps,
                    enabled = enabled,
                    modifier = Modifier.weight(if (laps == 0) UNLIMITED_WEIGHT else 1f)
                ) { vm.routeLaps = laps }
            }
            LapChip(
                text = if (custom) {
                    stringResource(R.string.option_custom_laps, vm.routeLaps)
                } else {
                    stringResource(R.string.option_custom)
                },
                selected = custom,
                enabled = enabled,
                modifier = Modifier.weight(CUSTOM_WEIGHT)
            ) {
                focusManager.clearFocus()
                dialogOpen = true
            }
        }
    }
    if (dialogOpen) {
        CustomLapsDialog(vm.routeLaps.takeIf { it > 0 }, onDismiss = { dialogOpen = false }) { laps ->
            vm.routeLaps = laps
            dialogOpen = false
        }
    }
}

/**
 * 圈數列的單一選項：外觀比照晶片（選取時填色），但用留白較小的外框按鈕，
 * 因為晶片內建的左右留白太大，一排擠五個時連一位數都放不下。寬度由 [modifier]（權重）決定。
 */
@Composable
private fun LapChip(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(FilterChipDefaults.Height),
        shape = RoundedCornerShape(LAP_CHIP_CORNER),
        colors = if (selected) {
            ButtonDefaults.outlinedButtonColors(
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer
            )
        } else {
            ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurfaceVariant)
        },
        border = if (selected) null else BorderStroke(1.dp, scheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
    }
}

/** 輸入 1～[MAX_CUSTOM_LAPS] 圈；[initial] 為目前的圈數（不限時為 null）。 */
@Composable
private fun CustomLapsDialog(initial: Int?, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    // 游標放在原有數字後面，直接接著輸入或刪除。
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val text = initial?.toString().orEmpty()
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    val laps = field.text.toIntOrNull()?.takeIf { it in 1..MAX_CUSTOM_LAPS }
    // 關閉前先收起鍵盤，否則焦點回到地圖頁的搜尋框時鍵盤會留著。
    val keyboard = LocalSoftwareKeyboardController.current
    val close = {
        keyboard?.hide()
        onDismiss()
    }
    // 打開就讓輸入框取得焦點，可直接輸入。
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.custom_laps_title)) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { value ->
                    val digits = value.text.filter(Char::isDigit).take(MAX_LAP_DIGITS)
                    field = if (digits == value.text) value else TextFieldValue(digits, TextRange(digits.length))
                },
                label = { Text(stringResource(R.string.custom_laps_hint, MAX_CUSTOM_LAPS)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.focusRequester(focus)
            )
        },
        confirmButton = {
            TextButton(enabled = laps != null, onClick = {
                keyboard?.hide()
                laps?.let(onConfirm)
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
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
