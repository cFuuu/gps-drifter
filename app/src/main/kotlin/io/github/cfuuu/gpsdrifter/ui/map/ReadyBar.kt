package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.simulation.CooldownCheck
import io.github.cfuuu.gpsdrifter.ui.library.TAB_PLACES
import io.github.cfuuu.gpsdrifter.ui.library.TAB_ROUTES
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

/** 左邊的模式鈕與右邊的開始鈕同寬，左右對稱。 */
private val SIDE_BUTTON_WIDTH = 76.dp
private val BAR_HEIGHT = 48.dp
private val TightPadding = PaddingValues(horizontal = 4.dp)

/** 準備中固定在面板底部的一列：切換模式、目前設定的摘要（點一下展開或收合面板）、挑選已存的項目與開始。 */
@Composable
internal fun ReadyBar(vm: DriftViewModel, check: CooldownCheck?, actions: ControlActions) {
    val scope = rememberCoroutineScope()
    AutoStartEffect(vm, check, actions)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        ModeButton(vm)
        Column(modifier = Modifier.weight(1f).clickable { actions.sheet.cycle(scope) }) {
            Text(
                stringResource(vm.mode.nameRes()),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                setupText(vm),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        PickSavedButton(vm.mode.isRoute)
        StartButton(check, actions.onStart)
    }
}

/** 還沒設點時是下一步的操作指示；設好之後是目前的半徑、點數與速度。 */
@Composable
private fun setupText(vm: DriftViewModel): String {
    val ready = if (vm.mode.isRoute) vm.anchors.isNotEmpty() else vm.center != null
    if (!ready) return stringResource(vm.mode.actionHintRes())
    val speed = Formatting.unbroken(stringResource(R.string.speed_value, vm.speedKmh))
    return when (vm.mode) {
        DriftMode.AROUND -> stringResource(R.string.radius_value, vm.radiusMeters.toInt()) +
            if (vm.radiusMeters > 0) " · $speed" else ""
        DriftMode.ROUTE_LOOP, DriftMode.ROUTE_PING_PONG ->
            stringResource(R.string.points_count_short, vm.anchors.size) + " · $speed"
        DriftMode.JOYSTICK -> speed
    }
}

/** 目前模式的圖示；點一下開選單，每個模式都有名稱與一句說明。 */
@Composable
private fun ModeButton(vm: DriftViewModel) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.mode_switch, stringResource(vm.mode.nameRes()))
    Box {
        Hint(label) {
            FilledTonalButton(
                onClick = { open = true },
                contentPadding = TightPadding,
                modifier = Modifier
                    .width(SIDE_BUTTON_WIDTH)
                    .height(BAR_HEIGHT)
                    .semantics { contentDescription = label }
            ) {
                Icon(vm.mode.icon(), contentDescription = null)
                Icon(
                    if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                    contentDescription = null
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DriftMode.entries.forEach { mode ->
                ModeMenuItem(mode, selected = vm.mode == mode) {
                    vm.selectMode(mode)
                    open = false
                }
            }
        }
    }
}

@Composable
private fun ModeMenuItem(mode: DriftMode, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(mode.nameRes()), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(mode.shortDescriptionRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        leadingIcon = { Icon(mode.icon(), contentDescription = null) },
        trailingIcon = {
            if (selected) Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.mode_selected))
        },
        onClick = onClick
    )
}

/** 開始；冷卻中改顯示倒數，按下會先確認。 */
@Composable
private fun StartButton(check: CooldownCheck?, onStart: () -> Unit) {
    var confirmEarly by remember { mutableStateOf(false) }
    val size = Modifier.width(SIDE_BUTTON_WIDTH).height(BAR_HEIGHT)
    if (check?.isCoolingDown == true) {
        val remaining = Formatting.duration(check.remainingSeconds)
        val label = stringResource(R.string.start_cooling, remaining)
        OutlinedButton(
            onClick = { confirmEarly = true },
            contentPadding = TightPadding,
            modifier = size.semantics { contentDescription = label }
        ) { Text(remaining, maxLines = 1) }
    } else {
        val label = stringResource(R.string.start_simulation)
        Hint(label) {
            Button(onClick = onStart, contentPadding = TightPadding, modifier = size) {
                Icon(Icons.Filled.PlayArrow, contentDescription = label)
            }
        }
    }
    if (confirmEarly && check != null) {
        EarlyStartDialog(
            check = check,
            onConfirm = {
                confirmEarly = false
                onStart()
            },
            onDismiss = { confirmEarly = false }
        )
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

/** 從已存的項目挑一個來用：路線模式開喜好點的路線頁，其他模式開地點頁；選取後會載入並回到地圖。 */
@Composable
private fun PickSavedButton(isRoute: Boolean) {
    val openFavorites = LocalOpenFavorites.current
    HintedIconButton(
        label = stringResource(if (isRoute) R.string.pick_route else R.string.pick_place),
        icon = Icons.Outlined.FolderOpen,
        onClick = { openFavorites(if (isRoute) TAB_ROUTES else TAB_PLACES) }
    )
}
