package io.github.cfuuu.gpsdrifter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.RoutePlanning
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.data.settings.ThemeMode
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.ui.AppSheet
import io.github.cfuuu.gpsdrifter.ui.AppSheetItem
import io.github.cfuuu.gpsdrifter.ui.map.LayerSheet

private val StrideRule = NumberRule.ofDouble(SettingsStore.STRIDE_RANGE)
private val MushroomRadiusRule = NumberRule.ofInt(SettingsStore.MUSHROOM_RADIUS_RANGE)
private val MushroomRespawnRule = NumberRule.ofInt(SettingsStore.MUSHROOM_RESPAWN_RANGE)

/** 從設定清單拉出來的面板。 */
internal enum class SettingSheet { DRIFT, PLANNING, MUSHROOM, FLOWER, STRIDE, THEME, LAYER, LEGEND }

/** [onReschedule] 重新排定蘑菇提醒；由清單頁執行，面板關閉的當下才套用的值也排得到。 */
@Composable
internal fun SettingSheetHost(
    sheet: SettingSheet,
    settings: SettingsStore,
    onReschedule: () -> Unit,
    onDismiss: () -> Unit
) {
    when (sheet) {
        SettingSheet.DRIFT -> DriftSettingSheet(settings, onDismiss)
        SettingSheet.PLANNING -> PlanningSheet(settings, onDismiss)
        SettingSheet.MUSHROOM -> MushroomSheet(settings, onReschedule, onDismiss)
        SettingSheet.FLOWER -> FlowerSheet(settings, onDismiss)
        SettingSheet.STRIDE -> StrideSheet(settings, onDismiss)
        SettingSheet.THEME -> ThemeSheet(settings, onDismiss)
        SettingSheet.LAYER -> LayerSheet(settings.mapLayer, settings::updateMapLayer, onDismiss)
        SettingSheet.LEGEND -> SheetBody(R.string.icon_legend_title, onDismiss) { IconLegend() }
    }
}

/** 面板內容：可捲動，鍵盤開啟時讓位。 */
@Composable
internal fun SheetBody(title: Int, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AppSheet(stringResource(title), onDismiss) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/** 單選面板的選項（值與文字）與目前的值。 */
private class Choices<T>(val options: List<Pair<T, Int>>, val current: T)

/** 單選面板：說明在上，選了立即套用並關閉。 */
@Composable
private fun <T> ChoiceSheet(
    title: Int,
    description: Int?,
    choices: Choices<T>,
    onDismiss: () -> Unit,
    onPick: (T) -> Unit
) {
    AppSheet(stringResource(title), onDismiss) { close ->
        Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            if (description != null) {
                Text(
                    stringResource(description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
            }
            Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
                choices.options.forEach { (value, label) ->
                    AppSheetItem(stringResource(label), selected = value == choices.current) {
                        onPick(value)
                        close()
                    }
                }
            }
        }
    }
}

@Composable
private fun DriftSettingSheet(settings: SettingsStore, onDismiss: () -> Unit) = ChoiceSheet(
    title = R.string.settings_drift,
    // 說明漂移強度只影響位置晃動，並與路線面板的速度浮動區分。
    description = R.string.settings_drift_desc,
    choices = Choices(DriftStrength.entries.map { it to it.labelRes() }, settings.driftStrength),
    onDismiss = onDismiss,
    onPick = settings::updateDriftStrength
)

@Composable
private fun ThemeSheet(settings: SettingsStore, onDismiss: () -> Unit) = ChoiceSheet(
    title = R.string.settings_theme,
    description = null,
    choices = Choices(ThemeMode.entries.map { it to it.labelRes() }, settings.themeMode),
    onDismiss = onDismiss,
    onPick = settings::updateThemeMode
)

@Composable
private fun PlanningSheet(settings: SettingsStore, onDismiss: () -> Unit) = ChoiceSheet(
    title = R.string.settings_route_planning,
    description = R.string.settings_route_planning_desc,
    choices = Choices(
        listOf(null, RoutePlanning.FOOT, RoutePlanning.BIKE, RoutePlanning.CAR, RoutePlanning.STRAIGHT)
            .map { it to planningLabelRes(it) },
        settings.fixedPlanning()
    ),
    onDismiss = onDismiss
) { picked ->
    settings.routePlanningAuto = picked == null
    when {
        picked != null -> settings.updateRoutePlanning(picked)
        // 從直線改回自動：先放一個道路規劃方式，地圖頁會再依目前速度修正。
        settings.routePlanning == RoutePlanning.STRAIGHT -> settings.updateRoutePlanning(RoutePlanning.FOOT)
    }
}

/** 蘑菇點：靠近提醒的半徑、重生時間與到期前提醒；改後兩者時重新排定還在倒數的提醒。 */
@Composable
private fun MushroomSheet(settings: SettingsStore, onReschedule: () -> Unit, onDismiss: () -> Unit) {
    SheetBody(R.string.settings_mushroom, onDismiss) {
        Text(stringResource(R.string.settings_mushroom_desc), style = MaterialTheme.typography.bodyMedium)
        NumberSettingField(
            savedText = { settings.mushroomRadiusMeters.toString() },
            label = R.string.settings_mushroom_radius,
            rule = MushroomRadiusRule,
            onInput = { settings.mushroomRadiusMeters = it }
        )
        // 重生時間改了要重排所有倒數，邊輸入邊套用會依序套用 1、12、120；改成按完成或離開欄位才套用。
        NumberSettingField(
            savedText = { settings.mushroomRespawnMinutes.toString() },
            label = R.string.settings_mushroom_respawn,
            rule = MushroomRespawnRule,
            onCommit = { minutes ->
                if (minutes != settings.mushroomRespawnMinutes) {
                    settings.mushroomRespawnMinutes = minutes
                    onReschedule()
                }
            }
        )
        MushroomLeadPicker(settings, onReschedule)
        Text(stringResource(R.string.settings_mushroom_screenshot), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.settings_mushroom_screenshot_desc), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StrideSheet(settings: SettingsStore, onDismiss: () -> Unit) {
    SheetBody(R.string.settings_stride, onDismiss) {
        NumberSettingField(
            savedText = { "%.2f".format(settings.strideMeters) },
            label = R.string.settings_stride,
            rule = StrideRule,
            onInput = settings::updateStride
        )
    }
}
