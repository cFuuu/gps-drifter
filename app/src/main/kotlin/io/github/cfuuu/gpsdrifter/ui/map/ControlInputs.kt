package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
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

/** 速度快速選項：圖示、名稱（長按提示）與速度。 */
private class SpeedPreset(val icon: ImageVector, val name: Int, val kmh: Double)

private val SPEED_PRESETS = listOf(
    SpeedPreset(Icons.AutoMirrored.Filled.DirectionsWalk, R.string.preset_walk, SpeedPresets.WALK),
    SpeedPreset(Icons.AutoMirrored.Filled.DirectionsRun, R.string.preset_jog, SpeedPresets.JOG),
    SpeedPreset(Icons.AutoMirrored.Filled.DirectionsBike, R.string.preset_bike, SpeedPresets.BIKE),
    SpeedPreset(Icons.Filled.DirectionsCar, R.string.preset_drive, SpeedPresets.DRIVE)
)

/** 走路、跑步、單車、汽車四個速度快速選項：只顯示圖示與數字，名稱放在長按提示。 */
@Composable
internal fun SpeedPresetRow(enabled: Boolean, onPick: (Double) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SPEED_PRESETS.forEach { preset ->
            val name = stringResource(preset.name)
            // 權重要加在最外層的容器上，Row 才讀得到。
            Box(modifier = Modifier.weight(1f)) {
                Hint(name) {
                    OutlinedButton(
                        onClick = { onPick(preset.kmh) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PRESET_CORNER),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Icon(preset.icon, contentDescription = name)
                        Spacer(Modifier.width(4.dp))
                        Text(preset.kmh.toInt().toString(), maxLines = 1)
                    }
                }
            }
        }
    }
}
