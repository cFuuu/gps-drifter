package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

private enum class ReadyTab(val label: Int) {
    ROUTE(R.string.panel_tab_route),
    AREA(R.string.panel_tab_area),
    SPEED(R.string.panel_tab_speed),
    OPTIONS(R.string.panel_tab_options)
}

/** 各模式的分頁；搖桿只有速度與說明，不分頁。 */
private fun DriftMode.tabs() = when (this) {
    DriftMode.AROUND -> listOf(ReadyTab.AREA, ReadyTab.SPEED)
    DriftMode.ROUTE_LOOP, DriftMode.ROUTE_PING_PONG -> listOf(ReadyTab.ROUTE, ReadyTab.SPEED, ReadyTab.OPTIONS)
    DriftMode.JOYSTICK -> emptyList()
}

/** 準備中展開後的內容。切換模式時若原本的分頁不適用，就回到該模式的第一頁。 */
@Composable
internal fun ReadyTabs(vm: DriftViewModel, settings: SettingsStore, onRemovePoint: (Int) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(ReadyTab.ROUTE) }
    val tabs = vm.mode.tabs()
    val tab = picked.takeIf { it in tabs } ?: tabs.firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (tabs.isNotEmpty()) TabRow(tabs, tab) { picked = it }
        when (tab) {
            ReadyTab.ROUTE -> {
                RouteSetup(vm, settings, editable = true)
                WaypointList(vm, editable = true, onRemovePoint)
            }
            ReadyTab.AREA -> AroundSection(vm, editable = true)
            ReadyTab.SPEED -> SpeedSection(vm, settings, usesSpeed(vm), changesPlanning = true)
            ReadyTab.OPTIONS -> RouteOptionsSection(vm, enabled = true)
            null -> {
                SpeedSection(vm, settings, editable = true, changesPlanning = true)
                JoystickSection()
            }
        }
    }
}

@Composable
private fun TabRow(tabs: List<ReadyTab>, selected: ReadyTab?, onSelect: (ReadyTab) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { index, tab ->
            SegmentedButton(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                icon = {},
                label = { Text(stringResource(tab.label), maxLines = 1) }
            )
        }
    }
}
