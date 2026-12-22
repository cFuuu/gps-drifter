package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

/** 每個模式自己的名稱，讓切換模式時文字也跟著不同。 */
internal fun DriftMode.nameRes() = when (this) {
    DriftMode.AROUND -> R.string.mode_around
    DriftMode.ROUTE_LOOP -> R.string.mode_loop
    DriftMode.ROUTE_PING_PONG -> R.string.mode_ping_pong
    DriftMode.JOYSTICK -> R.string.mode_joystick
}

internal fun DriftMode.icon() = when (this) {
    DriftMode.AROUND -> ModeIcons.Around
    DriftMode.ROUTE_LOOP -> ModeIcons.Loop
    DriftMode.ROUTE_PING_PONG -> ModeIcons.PingPong
    DriftMode.JOYSTICK -> Icons.Filled.SportsEsports
}

/** 模式選單裡的一句說明；完整說明在圖示說明頁（mode_*_desc）。 */
internal fun DriftMode.shortDescriptionRes() = when (this) {
    DriftMode.AROUND -> R.string.mode_around_short
    DriftMode.ROUTE_LOOP -> R.string.mode_loop_short
    DriftMode.ROUTE_PING_PONG -> R.string.mode_ping_pong_short
    DriftMode.JOYSTICK -> R.string.mode_joystick_short
}

/** 使用者切換模式。搖桿的最高速度以單車速度起跳，步行速度太慢。 */
internal fun DriftViewModel.selectMode(picked: DriftMode) {
    mode = picked
    if (picked == DriftMode.JOYSTICK && speedKmh < SpeedPresets.JOG) speedKmh = SpeedPresets.BIKE
}

/** 還沒設點時要做的第一步；完整的模式說明在圖示說明頁（mode_*_desc）。 */
internal fun DriftMode.actionHintRes() = when (this) {
    DriftMode.AROUND -> R.string.mode_hint_set_center
    DriftMode.ROUTE_LOOP, DriftMode.ROUTE_PING_PONG -> R.string.mode_hint_add_points
    DriftMode.JOYSTICK -> R.string.mode_hint_set_start
}
