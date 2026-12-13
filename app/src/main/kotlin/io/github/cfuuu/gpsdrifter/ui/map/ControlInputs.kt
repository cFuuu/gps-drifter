package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.RoutePlanning
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import kotlin.math.abs

private val PRESET_CORNER = 8.dp

@Composable
internal fun ValueRow(label: Int, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Suppress("DEPRECATION") // The replacement overload needs SliderState plumbing that adds nothing here.
@Composable
internal fun LabeledSlider(
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    enabled: Boolean,
    onChange: (Double) -> Unit
) {
    Slider(
        value = value.toFloat().coerceIn(range.start.toFloat(), range.endInclusive.toFloat()),
        onValueChange = { onChange(it.toDouble()) },
        valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
        enabled = enabled
    )
}

/** Quick-pick chips. A null label means "show the number itself". */
@Composable
internal fun Presets(options: List<Pair<Int?, Double>>, enabled: Boolean, onPick: (Double) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (label, value) ->
            // 晶片內建的左右留白太大，放不下「慢跑 10」這類文字，所以用留白較小的外框按鈕。
            OutlinedButton(
                onClick = { onPick(value) },
                enabled = enabled,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(PRESET_CORNER),
                contentPadding = PaddingValues(horizontal = 4.dp)
            ) {
                Text(if (label != null) stringResource(label) else "${value.toInt()}m", maxLines = 1)
            }
        }
    }
}

/** 交通方式：圖示、名稱（長按提示）、預設速度，以及路線模式沿道路規劃時用的方式。 */
private class Transport(val icon: ImageVector, val name: Int, val kmh: Double, val planning: RoutePlanning)

private val TRANSPORTS = listOf(
    Transport(Icons.AutoMirrored.Filled.DirectionsWalk, R.string.plan_foot, SpeedPresets.WALK, RoutePlanning.FOOT),
    Transport(Icons.AutoMirrored.Filled.DirectionsRun, R.string.speed_jog_name, SpeedPresets.JOG, RoutePlanning.FOOT),
    Transport(Icons.AutoMirrored.Filled.DirectionsBike, R.string.plan_bike, SpeedPresets.BIKE, RoutePlanning.BIKE),
    Transport(Icons.Filled.DirectionsCar, R.string.plan_car, SpeedPresets.DRIVE, RoutePlanning.CAR)
)

private const val SPEED_MATCH_TOLERANCE = 0.05

/** 依速度推回沿道路規劃的方式：跑步以下走人行、單車速度以下騎單車，再快就開車。 */
internal fun planningForSpeed(kmh: Double): RoutePlanning = when {
    kmh <= SpeedPresets.JOG -> RoutePlanning.FOOT
    kmh <= SpeedPresets.BIKE -> RoutePlanning.BIKE
    else -> RoutePlanning.CAR
}

/**
 * 四個模式共用的交通方式列：走路、跑步、單車、開車，只顯示圖示。
 * 點選時帶入預設速度；規劃方式設為自動且沿道路規劃時一併切換規劃方式（直線連接或設定固定方式則不變）。
 * [changesPlanning] 為 false（模擬中）時只改速度，避免正在走的路線在畫面上被丟棄重算。
 */
@Composable
internal fun TransportRow(vm: DriftViewModel, settings: SettingsStore, enabled: Boolean, changesPlanning: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        TRANSPORTS.forEach { transport ->
            IconChoiceChip(
                choice = IconChoice(transport.icon, stringResource(transport.name)),
                selected = abs(vm.speedKmh - transport.kmh) < SPEED_MATCH_TOLERANCE,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = {
                    vm.speedKmh = transport.kmh
                    val auto = settings.routePlanningAuto && settings.routePlanning != RoutePlanning.STRAIGHT
                    if (changesPlanning && auto) {
                        settings.updateRoutePlanning(transport.planning)
                    }
                }
            )
        }
    }
}
