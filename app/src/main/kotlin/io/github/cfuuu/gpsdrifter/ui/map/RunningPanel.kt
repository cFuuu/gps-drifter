package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import java.util.Locale

private const val SPEED_STEP_KMH = 1.0

/**
 * 模擬中的儀表。半開時只到調速為止（高度記在 [SheetState.halfContentPx]），全開才看得到後面的細項。
 * 調速度會由 MapScreen 送給服務，但不切換路線規劃方式。
 */
@Composable
internal fun RunningBody(
    vm: DriftViewModel,
    settings: SettingsStore,
    running: MockLocationStatus.Running,
    actions: ControlActions
) {
    val sheet = actions.sheet
    DisposableEffect(sheet) { onDispose { sheet.halfContentPx = 0f } }
    val adjustable = running.speedKmh != null
    Column(
        modifier = Modifier.onSizeChanged { sheet.halfContentPx = it.height.toFloat() },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RunningStats(running.progress)
        LapProgress(running.progress)
        // 改過路線時要看得到道路規劃的結果與重試；平常放在細項裡。
        if (running.hasRouteEdit(vm)) RouteSetup(vm, settings, editable = true)
        SpeedStepper(vm, adjustable)
    }
    TransportRow(vm, settings, adjustable, changesPlanning = false)
    when {
        vm.mode == DriftMode.JOYSTICK -> JoystickSection()
        vm.mode.isRoute -> {
            if (!running.hasRouteEdit(vm)) RouteSetup(vm, settings, editable = running.paused)
            WaypointList(vm, editable = running.paused, actions.onRemovePoint)
            RouteOptionsSection(vm, enabled = true)
        }
    }
    RunningDetails(running)
}

@Composable
internal fun StatusNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
}

/** 每按一次增減 1 km/h；原地停留用不到速度，停用。 */
@Composable
internal fun SpeedStepper(vm: DriftViewModel, enabled: Boolean) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { vm.speedKmh = steppedSpeed(vm.speedKmh, -SPEED_STEP_KMH) },
                enabled = enabled && vm.speedKmh > MIN_SPEED_KMH
            ) { Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.speed_down)) }
            Text(
                stringResource(R.string.speed_value, vm.speedKmh),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { vm.speedKmh = steppedSpeed(vm.speedKmh, SPEED_STEP_KMH) },
                enabled = enabled && vm.speedKmh < MAX_SPEED_KMH
            ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.speed_up)) }
        }
    }
}

internal fun steppedSpeed(kmh: Double, step: Double) = (kmh + step).coerceIn(MIN_SPEED_KMH, MAX_SPEED_KMH)

/** 展開時的「目前座標」與複製鈕，以及已寫入的步數。 */
@Composable
internal fun RunningDetails(running: MockLocationStatus.Running) {
    val context = LocalContext.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.current_position),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { copyCoordinates(context, running.point) }) {
            Text(stringResource(R.string.copy_coordinates))
        }
    }
    if (running.stepsWritten > 0) {
        Text(
            stringResource(R.string.steps_written, running.stepsWritten.toInt()),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** 需要使用者知道的狀態，收合時也顯示：跑完、停在路徑點等待、返回中。 */
@Composable
internal fun runningNote(running: MockLocationStatus.Running): String? = when {
    running.progress.finished -> stringResource(R.string.run_finished, running.progress.maxLaps)
    running.waiting -> stringResource(R.string.status_waiting)
    running.returning -> stringResource(R.string.status_returning)
    else -> null
}

private fun copyCoordinates(context: Context, point: GeoPoint) {
    val text = String.format(Locale.ROOT, "%.6f, %.6f", point.latitude, point.longitude)
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("coordinates", text))
    // Android 13 以上系統自己會顯示已複製的提示。
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
    }
}
