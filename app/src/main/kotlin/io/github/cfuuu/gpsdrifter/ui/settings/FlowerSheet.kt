package io.github.cfuuu.gpsdrifter.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.data.track.TrackLog
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.PlantingArea
import io.github.cfuuu.gpsdrifter.ui.LocalNotices
import io.github.cfuuu.gpsdrifter.ui.map.rememberFlowerCoverage
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PERCENT = 100
private val SquadRule = NumberRule.ofInt(1..PlantingArea.MAX_SQUAD)

/** 種花分析：隊伍隻數、近 7 天統計與清除軌跡；熱區的顯示開關在清單上。 */
@Composable
internal fun FlowerSheet(settings: SettingsStore, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val cleared = stringResource(R.string.settings_flower_cleared)
    var refreshKey by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val running = MockLocationState.status is MockLocationStatus.Running
    val coverage = rememberFlowerCoverage(enabled = true, settings.squadSize, running, refreshKey)
    SheetBody(R.string.settings_flower_manage, onDismiss) {
        Text(stringResource(R.string.settings_flower_desc), style = MaterialTheme.typography.bodyMedium)
        NumberSettingField(
            savedText = { settings.squadSize.toString() },
            label = R.string.settings_flower_squad,
            rule = SquadRule,
            onInput = { settings.squadSize = it }
        )
        coverage?.let { result ->
            val repeatPercent = (result.repeatRatio * PERCENT).roundToInt()
            Text(
                pluralStringResource(
                    R.plurals.settings_flower_summary,
                    result.coveredCells,
                    result.coveredCells,
                    repeatPercent
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        TextButton(onClick = { confirmClear = true }) {
            Text(stringResource(R.string.settings_flower_clear))
        }
    }
    // 軌跡刪了就救不回來，先確認再清除，完成後提示。
    if (confirmClear) {
        ClearTrackDialog(onDismiss = { confirmClear = false }) {
            confirmClear = false
            scope.launch {
                withContext(Dispatchers.IO) { TrackLog(context.applicationContext).clear() }
                refreshKey++
                notices.show(cleared)
            }
        }
    }
}

/** 清除種花軌跡前的確認；確認鈕用錯誤色標出這是刪除動作。 */
@Composable
private fun ClearTrackDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_flower_clear_title)) },
        text = { Text(stringResource(R.string.settings_flower_clear_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.settings_flower_clear), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
