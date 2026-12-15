package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.filled.UTurnRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.service.MockLocationService
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.CooldownCheck
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

/** 模擬中兩顆文字鈕旁還有圖示鈕，縮小左右內距，字型放大時文字才不會被截斷。 */
private val CompactPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/** 開始、儲存，或模擬中的暫停與停止；冷卻未結束時會先確認。停止後位置停在最後的模擬點，不會跳回。 */
@Composable
internal fun ActionRow(
    vm: DriftViewModel,
    running: MockLocationStatus.Running?,
    check: CooldownCheck?,
    actions: ControlActions
) {
    AutoStartEffect(vm, check, actions)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        when {
            running == null -> IdleButtons(vm, check, actions)
            running.hasRouteEdit(vm) -> RouteEditButtons(vm, running, actions)
            else -> RunningButtons(running)
        }
    }
}

/** 勾了「冷卻結束後自動開始」：冷卻一結束就開始。 */
@Composable
private fun AutoStartEffect(vm: DriftViewModel, check: CooldownCheck?, actions: ControlActions) {
    val cooling = check?.isCoolingDown == true
    LaunchedEffect(cooling, vm.autoStartAfterCooldown) {
        if (vm.autoStartAfterCooldown && check != null && !cooling) {
            vm.autoStartAfterCooldown = false
            actions.onStart()
        }
    }
}

@Composable
private fun RowScope.IdleButtons(vm: DriftViewModel, check: CooldownCheck?, actions: ControlActions) {
    var confirmEarly by remember { mutableStateOf(false) }
    val cooling = check?.isCoolingDown == true
    Button(onClick = { if (cooling) confirmEarly = true else actions.onStart() }, modifier = Modifier.weight(1f)) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null)
        Text(
            if (cooling && check != null) {
                stringResource(R.string.start_cooling, Formatting.duration(check.remainingSeconds))
            } else {
                stringResource(R.string.start_simulation)
            },
            maxLines = 1
        )
    }
    SaveButton(vm, actions)
    if (confirmEarly && check != null) {
        EarlyStartDialog(
            check = check,
            onConfirm = {
                confirmEarly = false
                actions.onStart()
            },
            onDismiss = { confirmEarly = false }
        )
    }
}

@Composable
private fun RowScope.RunningButtons(running: MockLocationStatus.Running) {
    val context = LocalContext.current
    // 停在路徑點等待時，這顆按鈕改成「繼續」往下一點走。
    val showsResume = running.paused || running.waiting
    OutlinedButton(
        onClick = {
            if (running.waiting && !running.paused) {
                MockLocationService.continueRoute(context)
            } else {
                MockLocationService.togglePause(context)
            }
        },
        modifier = Modifier.weight(1f),
        contentPadding = CompactPadding
    ) {
        Icon(if (showsResume) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = null)
        Text(stringResource(if (showsResume) R.string.resume else R.string.pause), maxLines = 1)
    }
    Button(
        onClick = { MockLocationService.stop(context) },
        modifier = Modifier.weight(1f),
        contentPadding = CompactPadding
    ) {
        Icon(Icons.Filled.Stop, contentDescription = null)
        Text(stringResource(R.string.stop_simulation), maxLines = 1)
    }
    // 路線模式（有圈數）才有原路返回；返回中改成「取消返回」。
    if (running.progress.lap > 0) {
        HintedIconButton(
            label = stringResource(if (running.returning) R.string.return_cancel else R.string.return_to_start),
            icon = if (running.returning) Icons.Filled.UTurnRight else Icons.Filled.UTurnLeft,
            enabled = running.returning || running.canReturn,
            onClick = { MockLocationService.toggleReturn(context) }
        )
    }
}

/** 暫停中改過路徑點：先「套用路線」或「還原」才能繼續，所以這時不顯示繼續鍵。 */
@Composable
private fun RowScope.RouteEditButtons(
    vm: DriftViewModel,
    running: MockLocationStatus.Running,
    actions: ControlActions
) {
    val context = LocalContext.current
    Button(
        onClick = actions.onApplyRoute,
        enabled = !vm.planning,
        modifier = Modifier.weight(1f),
        contentPadding = CompactPadding
    ) {
        Icon(Icons.Filled.Check, contentDescription = null)
        // 道路規劃中不能套用，按鈕直接寫出原因。
        Text(stringResource(if (vm.planning) R.string.route_planning else R.string.route_apply), maxLines = 1)
    }
    OutlinedButton(
        onClick = { MockLocationService.stop(context) },
        modifier = Modifier.weight(1f),
        contentPadding = CompactPadding
    ) {
        Icon(Icons.Filled.Stop, contentDescription = null)
        Text(stringResource(R.string.stop_simulation), maxLines = 1)
    }
    running.route?.let { live ->
        HintedIconButton(
            label = stringResource(R.string.route_revert),
            icon = Icons.Filled.Restore,
            onClick = { vm.restoreRoute(live.anchors, live.pingPong) }
        )
    }
}

@Composable
private fun SaveButton(vm: DriftViewModel, actions: ControlActions) {
    val isRoute = vm.mode.isRoute
    HintedIconButton(
        label = stringResource(if (isRoute) R.string.save_route else R.string.save_place),
        icon = Icons.Filled.BookmarkAdd,
        enabled = if (isRoute) vm.anchors.size >= 2 else vm.center != null,
        onClick = { actions.onSave(if (isRoute) SaveTarget.ROUTE else SaveTarget.PLACE) }
    )
}
