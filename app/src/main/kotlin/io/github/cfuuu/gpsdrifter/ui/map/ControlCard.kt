package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.CooldownCheck
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

internal enum class SaveTarget { PLACE, ROUTE }

/** 控制卡與地圖頁其他部分的連結：開始與編輯路線的動作，以及面板狀態與跟著面板移動的浮動按鈕。 */
internal class ControlActions(
    val onStart: () -> Unit,
    /** 暫停中編輯路徑點後按「套用路線」。 */
    val onApplyRoute: () -> Unit,
    /** 從清單刪除第幾個路徑點（從 0 起算），會先確認。 */
    val onRemovePoint: (Int) -> Unit,
    val sheet: SheetState,
    /** 地圖左右兩側的浮動按鈕；面板拉高到放不下時會隱藏。 */
    val overlay: SheetOverlay
)

private const val MAX_RADIUS_METERS = 1000.0
internal const val MIN_SPEED_KMH = 1.0
internal const val MAX_SPEED_KMH = 80.0
private const val RADIUS_NEAR = 50.0
private const val RADIUS_MID = 200.0
private const val RADIUS_FAR = 500.0

/**
 * 地圖下方的控制面板：準備中收合只有一列（見 [ReadyBar]），展開後以分頁顯示細項；
 * 模擬中是儀表：收合為一列，半開有主要數據與調速，全開再加上路線選項等細項。
 */
@Composable
internal fun ControlCard(
    vm: DriftViewModel,
    settings: SettingsStore,
    status: MockLocationStatus,
    message: Int?,
    actions: ControlActions
) {
    val running = status as? MockLocationStatus.Running
    SheetAutoLevel(actions.sheet, running != null, message != null || status.isProblem())
    val check = if (running == null) readyCooldown(vm, settings) else null

    Box(modifier = Modifier.fillMaxSize().placedUnless(LocalControlsHidden.current)) {
        DriftSheet(
            state = actions.sheet,
            overlay = actions.overlay,
            footer = {
                Column(modifier = Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusArea(status = status, message = message)
                    if (running != null) {
                        (routeEditHint(vm, running) ?: runningNote(running))?.let { StatusNote(it) }
                        ActionRow(vm, running, actions, compact = !actions.sheet.showsBody)
                    } else {
                        if (check?.isCoolingDown == true) {
                            AutoStartSwitch(vm.autoStartAfterCooldown) { vm.autoStartAfterCooldown = it }
                        }
                        ReadyBar(vm, check, actions)
                    }
                }
            },
            body = {
                // 不是全開時一律從頂端看起，收回半開才不會停在捲到一半的地方。
                val scroll = rememberScrollState()
                val panelScroll = remember(scroll) { PanelScroll(scroll) }
                LaunchedEffect(actions.sheet.level) { if (actions.sheet.level != SheetLevel.FULL) scroll.scrollTo(0) }
                // 外層負責捲動；內層量出內容的實際高度，面板展開時就貼合內容、不留空白。
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { panelScroll.viewport = it.boundsInWindow() }
                        .verticalScroll(scroll)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .onSizeChanged { actions.sheet.bodyContentPx = it.height.toFloat() },
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CompositionLocalProvider(LocalPanelScroll provides panelScroll) {
                            if (running != null) {
                                RunningBody(vm, settings, running, actions)
                            } else {
                                ReadyTabs(vm, settings, actions.onRemovePoint)
                                check?.let { CooldownInfo(it) }
                            }
                        }
                    }
                }
            }
        )
    }
}

/** 從最後位置到這次起點的冷卻狀態；沒開冷卻提醒或還沒設點時為 null。 */
@Composable
private fun readyCooldown(vm: DriftViewModel, settings: SettingsStore): CooldownCheck? {
    val context = LocalContext.current
    val store = remember { CooldownStore(context) }
    val target = if (vm.mode.isRoute) vm.anchors.firstOrNull() else vm.center
    return if (settings.cooldownEnabled) rememberCooldownCheck(store, target) else null
}

/** 面板訊息中屬於正常進度提示（不是錯誤）的字串。 */
private val INFO_MESSAGES = setOf(R.string.start_after_planning, R.string.route_apply_wait)

private fun MockLocationStatus.isProblem() =
    this is MockLocationStatus.NeedsMockApp || this is MockLocationStatus.Failed

/** 開始模擬時半開成標準儀表，停止後收回一列；PEEK 放不下錯誤訊息與引導按鈕，出現時自動升到 HALF。 */
@Composable
private fun SheetAutoLevel(sheet: SheetState, running: Boolean, needsAttention: Boolean) {
    val scope = rememberCoroutineScope()
    var wasRunning by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(running) {
        if (running != wasRunning) sheet.settle(if (running) SheetLevel.HALF else SheetLevel.PEEK, scope)
        wasRunning = running
    }
    LaunchedEffect(needsAttention) {
        if (needsAttention && sheet.level == SheetLevel.PEEK) sheet.settle(SheetLevel.HALF, scope)
    }
}

/** 原地停留（半徑 0）用不到速度，速度區塊仍然保留位置、只是停用，避免版面跳動。 */
internal fun usesSpeed(vm: DriftViewModel) = vm.mode.isRoute || vm.mode == DriftMode.JOYSTICK || vm.radiusMeters > 0

@Composable
internal fun AroundSection(vm: DriftViewModel, editable: Boolean) {
    // 中心點只標在地圖上，不列經緯度數字；有沒有設中心點，這一區的高度都一樣。
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ValueRow(R.string.radius_label, stringResource(R.string.radius_value, vm.radiusMeters.toInt()))
        LabeledSlider(vm.radiusMeters, 0.0..MAX_RADIUS_METERS, editable) { vm.radiusMeters = it }
        Presets(
            listOf(R.string.preset_stay to 0.0, null to RADIUS_NEAR, null to RADIUS_MID, null to RADIUS_FAR),
            editable
        ) { vm.radiusMeters = it }
    }
}

@Composable
internal fun SpeedSection(vm: DriftViewModel, settings: SettingsStore, editable: Boolean, changesPlanning: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TransportRow(vm, settings, editable, changesPlanning)
        ValueRow(R.string.speed_label, stringResource(R.string.speed_value, vm.speedKmh))
        LabeledSlider(vm.speedKmh, MIN_SPEED_KMH..MAX_SPEED_KMH, editable) { vm.speedKmh = it }
    }
}

@Composable
private fun StatusArea(status: MockLocationStatus, message: Int?) {
    val context = LocalContext.current
    // 只有真正的錯誤用紅色；「規劃完成後會開始」這類進度提示用主色，免得被誤以為出錯。
    message?.let {
        val color = if (it in INFO_MESSAGES) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        Text(stringResource(it), color = color)
    }
    when (status) {
        is MockLocationStatus.Holding -> Text(
            stringResource(R.string.holding_hint),
            style = MaterialTheme.typography.bodySmall
        )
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
        is MockLocationStatus.Running, MockLocationStatus.Stopped -> Unit
    }
}

/** 開啟系統的開發人員選項；地圖的錯誤提示與設定頁共用。 */
internal fun openDeveloperOptions(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // 這台裝置沒有開發人員選項頁（多半是尚未開啟）；畫面上的文字已說明步驟。
    }
}
