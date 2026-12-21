package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SportsEsports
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
 * 面板收合時仍看得到的部分：四個平均分配的模式圖示，加一行摘要。
 * 摘要右側的箭頭提示可以上拉展開細項。
 */
@Composable
internal fun CardHeader(
    vm: DriftViewModel,
    editable: Boolean,
    pointsEditable: Boolean,
    sheet: SheetState,
    onClearPoints: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ModeChips(vm, editable)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                summaryText(vm),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // 路線模式有路徑點時，復原與清除放在收合時也看得到的地方。
            if (vm.mode.isRoute && vm.anchors.isNotEmpty()) {
                val undo = stringResource(R.string.route_undo)
                val clear = stringResource(R.string.route_clear)
                HintedIconButton(undo, Icons.AutoMirrored.Filled.Undo, pointsEditable, vm::undoPoint)
                HintedIconButton(clear, Icons.Filled.DeleteSweep, pointsEditable, onClearPoints)
            }
            Icon(
                if (sheet.level == SheetLevel.FULL) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                contentDescription = stringResource(R.string.sheet_handle)
            )
        }
    }
}

/** 每個模式自己的名稱，讓切換模式時文字也跟著不同。 */
private fun DriftMode.nameRes() = when (this) {
    DriftMode.AROUND -> R.string.mode_around
    DriftMode.ROUTE_LOOP -> R.string.mode_loop
    DriftMode.ROUTE_PING_PONG -> R.string.mode_ping_pong
    DriftMode.JOYSTICK -> R.string.mode_joystick
}

/** 還沒設點時要做的第一步；完整的模式說明在圖示說明頁（mode_*_desc）。 */
private fun DriftMode.actionHintRes() = when (this) {
    DriftMode.AROUND -> R.string.mode_hint_set_center
    DriftMode.ROUTE_LOOP, DriftMode.ROUTE_PING_PONG -> R.string.mode_hint_add_points
    DriftMode.JOYSTICK -> R.string.mode_hint_set_start
}

/** 還沒設好起點或路徑點時顯示「模式名稱 · 操作指示」；設好之後顯示「模式名稱 · 目前的半徑、點數與速度」。 */
@Composable
private fun summaryText(vm: DriftViewModel): String {
    val name = stringResource(vm.mode.nameRes())
    val speed = stringResource(R.string.speed_value, vm.speedKmh)
    val ready = if (vm.mode.isRoute) vm.anchors.isNotEmpty() else vm.center != null
    if (!ready) return "$name · ${stringResource(vm.mode.actionHintRes())}"
    val detail = when (vm.mode) {
        DriftMode.AROUND -> stringResource(R.string.radius_value, vm.radiusMeters.toInt()) +
            if (vm.radiusMeters > 0) " · $speed" else ""
        DriftMode.ROUTE_LOOP, DriftMode.ROUTE_PING_PONG ->
            stringResource(R.string.points_count, vm.anchors.size) + " · $speed"
        DriftMode.JOYSTICK -> speed
    }
    return "$name · $detail"
}

@Composable
private fun ModeChips(vm: DriftViewModel, editable: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        for ((mode, icon) in listOf(
            DriftMode.AROUND to ModeIcons.Around,
            DriftMode.ROUTE_LOOP to ModeIcons.Loop,
            DriftMode.ROUTE_PING_PONG to ModeIcons.PingPong,
            DriftMode.JOYSTICK to Icons.Filled.SportsEsports
        )) {
            IconChoiceChip(
                choice = IconChoice(icon, stringResource(mode.nameRes())),
                selected = vm.mode == mode,
                enabled = editable,
                modifier = Modifier.weight(1f),
                onClick = {
                    vm.mode = mode
                    // 搖桿的最高速度以單車速度起跳，步行速度太慢。
                    if (mode == DriftMode.JOYSTICK && vm.speedKmh < SpeedPresets.JOG) vm.speedKmh = SpeedPresets.BIKE
                }
            )
        }
    }
}
