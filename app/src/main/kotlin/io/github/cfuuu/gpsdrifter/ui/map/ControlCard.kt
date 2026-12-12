package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

internal enum class SaveTarget { PLACE, ROUTE }

/** 控制卡上兩個會影響到地圖頁其他部分的動作。 */
internal class ControlActions(val onStart: () -> Unit, val onSave: (SaveTarget) -> Unit)

private const val MAX_RADIUS_METERS = 1000.0
private const val MAX_SPEED_KMH = 80.0
private const val PANEL_MAX_HEIGHT_DP = 300
private const val RADIUS_NEAR = 50.0
private const val RADIUS_MID = 200.0
private const val RADIUS_FAR = 500.0

/** 地圖下方的控制卡：模式、半徑或路線、速度，以及開始、暫停、停止。 */
@Composable
internal fun ControlCard(
    vm: DriftViewModel,
    settings: SettingsStore,
    status: MockLocationStatus,
    message: Int?,
    actions: ControlActions
) {
    val running = status as? MockLocationStatus.Running
    val editable = running == null
    var expanded by rememberSaveable { mutableStateOf(true) }
    // 開始模擬後自動收合，只留狀態與按鈕；停止後展開。
    LaunchedEffect(running != null) { expanded = running == null }

    val context = LocalContext.current
    val store = remember { CooldownStore(context) }
    val target = if (vm.mode.isRoute) vm.anchors.firstOrNull() else vm.center
    val check = if (settings.cooldownEnabled && editable) rememberCooldownCheck(store, target) else null

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 12.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardHeader(vm, expanded) { expanded = !expanded }
            if (expanded) {
                Column(
                    modifier = Modifier.heightIn(max = PANEL_MAX_HEIGHT_DP.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModeChips(vm, editable)
                    if (vm.mode == DriftMode.AROUND) {
                        AroundSection(vm, editable)
                    } else {
                        RouteSection(vm, settings, editable)
                    }
                    if (showsSpeed(vm)) SpeedSection(vm, editable)
                }
            }
            if (check != null) CooldownInfo(check, vm.autoStartAfterCooldown) { vm.autoStartAfterCooldown = it }
            StatusArea(status = status, message = message)
            ActionRow(vm, running, check, if (settings.cooldownEnabled) store else null, actions)
        }
    }
}

private fun showsSpeed(vm: DriftViewModel) = vm.mode.isRoute || vm.radiusMeters > 0

@Composable
private fun CardHeader(vm: DriftViewModel, expanded: Boolean, onToggle: () -> Unit) {
    val modeLabel = stringResource(
        when (vm.mode) {
            DriftMode.AROUND -> R.string.mode_around
            DriftMode.ROUTE_LOOP -> R.string.mode_loop
            DriftMode.ROUTE_PING_PONG -> R.string.mode_ping_pong
        }
    )
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            buildString {
                append(stringResource(R.string.panel_title)).append(" · ").append(modeLabel)
                if (showsSpeed(vm)) append(" · ").append(stringResource(R.string.speed_value, vm.speedKmh))
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
            contentDescription = null
        )
    }
}

@Composable
private fun ModeChips(vm: DriftViewModel, editable: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        for ((mode, label) in listOf(
            DriftMode.AROUND to R.string.mode_around,
            DriftMode.ROUTE_LOOP to R.string.mode_loop,
            DriftMode.ROUTE_PING_PONG to R.string.mode_ping_pong
        )) {
            FilterChip(
                selected = vm.mode == mode,
                enabled = editable,
                onClick = { vm.mode = mode },
                label = { Text(stringResource(label)) }
            )
        }
    }
}

@Composable
private fun AroundSection(vm: DriftViewModel, editable: Boolean) {
    val center = vm.center
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (center == null) {
                stringResource(R.string.hint_around)
            } else {
                stringResource(R.string.center_label, center.latitude, center.longitude)
            },
            style = MaterialTheme.typography.bodySmall
        )
        ValueRow(R.string.radius_label, stringResource(R.string.radius_value, vm.radiusMeters.toInt()))
        LabeledSlider(vm.radiusMeters, 0.0..MAX_RADIUS_METERS, editable) { vm.radiusMeters = it }
        Presets(
            listOf(R.string.preset_stay to 0.0, null to RADIUS_NEAR, null to RADIUS_MID, null to RADIUS_FAR),
            editable
        ) { vm.radiusMeters = it }
    }
}

@Composable
private fun SpeedSection(vm: DriftViewModel, editable: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ValueRow(R.string.speed_label, stringResource(R.string.speed_value, vm.speedKmh))
        LabeledSlider(vm.speedKmh, 1.0..MAX_SPEED_KMH, editable) { vm.speedKmh = it }
        Presets(
            listOf(
                R.string.preset_walk to SpeedPresets.WALK,
                R.string.preset_jog to SpeedPresets.JOG,
                R.string.preset_bike to SpeedPresets.BIKE,
                R.string.preset_drive to SpeedPresets.DRIVE
            ),
            editable
        ) { vm.speedKmh = it }
    }
}

@Composable
private fun StatusArea(status: MockLocationStatus, message: Int?) {
    val context = LocalContext.current
    message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    when (status) {
        is MockLocationStatus.Running -> RunningInfo(status)
        MockLocationStatus.NeedsMockApp -> Column {
            Text(stringResource(R.string.error_need_mock_app), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { openDeveloperOptions(context) }) {
                Text(stringResource(R.string.open_developer_options))
            }
        }
        is MockLocationStatus.Failed -> Text(
            stringResource(R.string.error_generic, status.message ?: "-"),
            color = MaterialTheme.colorScheme.error
        )
        MockLocationStatus.Stopped -> Unit
    }
}

private fun openDeveloperOptions(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // Developer options not enabled on this device; the status text already explains the steps.
    }
}
