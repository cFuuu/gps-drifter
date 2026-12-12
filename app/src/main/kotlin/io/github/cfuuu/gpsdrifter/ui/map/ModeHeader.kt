package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

/**
 * 面板收合時仍看得到的部分：四個模式圖示加一行摘要（或下一步的操作提示）。
 * 右側的箭頭提示可以上拉展開細項。
 */
@Composable
internal fun CardHeader(vm: DriftViewModel, editable: Boolean, sheet: SheetState) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ModeChips(vm, editable)
            Spacer(Modifier.weight(1f))
            Icon(
                if (sheet.level == SheetLevel.FULL) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                contentDescription = stringResource(R.string.sheet_handle)
            )
        }
        Text(
            summaryText(vm),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 還沒設好起點或路徑點時顯示操作提示，設好之後顯示目前的半徑、點數與速度。 */
@Composable
private fun summaryText(vm: DriftViewModel): String {
    val speed = stringResource(R.string.speed_value, vm.speedKmh)
    return when (vm.mode) {
        DriftMode.AROUND -> when {
            vm.center == null -> stringResource(R.string.hint_around)
            vm.radiusMeters > 0 -> stringResource(R.string.radius_value, vm.radiusMeters.toInt()) + " · " + speed
            else -> stringResource(R.string.radius_value, 0)
        }
        DriftMode.ROUTE_LOOP, DriftMode.ROUTE_PING_PONG -> when {
            vm.anchors.isEmpty() -> stringResource(R.string.hint_route)
            else -> stringResource(R.string.points_count, (vm.roadPath ?: vm.anchors).size) + " · " + speed
        }
        DriftMode.JOYSTICK -> if (vm.center == null) stringResource(R.string.hint_around) else speed
    }
}

@Composable
private fun ModeChips(vm: DriftViewModel, editable: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((mode, icon, label) in listOf(
            Triple(DriftMode.AROUND, Icons.Filled.TripOrigin, R.string.mode_around),
            Triple(DriftMode.ROUTE_LOOP, Icons.Filled.Repeat, R.string.mode_loop),
            Triple(DriftMode.ROUTE_PING_PONG, Icons.Filled.SwapHoriz, R.string.mode_ping_pong),
            Triple(DriftMode.JOYSTICK, Icons.Filled.SportsEsports, R.string.mode_joystick)
        )) {
            IconChoiceChip(
                selected = vm.mode == mode,
                enabled = editable,
                icon = icon,
                label = stringResource(label),
                onClick = {
                    vm.mode = mode
                    // 搖桿的最高速度以單車速度起跳，步行速度太慢。
                    if (mode == DriftMode.JOYSTICK && vm.speedKmh < SpeedPresets.JOG) vm.speedKmh = SpeedPresets.BIKE
                }
            )
        }
    }
}
