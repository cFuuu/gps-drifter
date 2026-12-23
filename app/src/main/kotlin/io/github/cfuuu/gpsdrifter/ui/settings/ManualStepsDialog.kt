package io.github.cfuuu.gpsdrifter.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.health.StepLog
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.ManualSteps
import io.github.cfuuu.gpsdrifter.simulation.TimeSpan
import io.github.cfuuu.gpsdrifter.ui.hidingKeyboard
import io.github.cfuuu.gpsdrifter.ui.map.Formatting
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private const val MS_PER_MINUTE = 60_000L
private val MAX_DIGITS = ManualSteps.MAX_STEPS.toString().length

/** 設定頁的「手動增加步數」；需要先開啟步數同步（已取得 Health Connect 權限）。 */
@Composable
internal fun ManualStepsSetting(settings: SettingsStore) {
    val context = LocalContext.current
    // 寫入期間對話框可能已關閉，協程放在這一層，不會跟著對話框被取消。
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Long?>(null) }
    var result by remember { mutableStateOf<ManualResult?>(null) }
    fun add(steps: Long) {
        scope.launch { result = addManualSteps(context, steps, settings.strideMeters) }
    }
    // 讀取步數權限只在補登時要求；拒絕也照樣補登，結果會提醒可能被其他來源蓋掉。
    val readPermission = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        pending?.let(::add)
        pending = null
    }
    ValueSetting(
        SettingLabel(Icons.AutoMirrored.Filled.DirectionsWalk, R.string.manual_steps),
        stringResource(R.string.manual_steps_needs_sync).takeIf { !settings.stepSyncEnabled },
        enabled = settings.stepSyncEnabled
    ) { open = true }
    if (open) {
        ManualStepsDialog(
            strideMeters = settings.strideMeters,
            onDismiss = { open = false },
            onConfirm = { steps ->
                open = false
                scope.launch {
                    if (StepSync(context).canReadSteps()) {
                        add(steps)
                    } else {
                        pending = steps
                        readPermission.launch(setOf(StepSync.READ_STEPS))
                    }
                }
            }
        )
    }
    result?.let { ManualResultDialog(it) { result = null } }
}

/** 補登結果；寫入成功時提供「在 Health Connect 查看」。 */
private class ManualResult(val message: String, val written: Boolean)

@Composable
private fun ManualResultDialog(result: ManualResult, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(result.message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
        dismissButton = if (result.written) {
            {
                TextButton(onClick = {
                    openHealthConnectData(context)
                    onDismiss()
                }) { Text(stringResource(R.string.manual_steps_view)) }
            }
        } else {
            null
        }
    )
}

private fun openHealthConnectData(context: Context) {
    try {
        context.startActivity(HealthConnectClient.getHealthConnectManageDataIntent(context))
    } catch (_: ActivityNotFoundException) {
        // 沒有 Health Connect 的資料管理頁時，結果訊息已寫出時段。
    }
}

@Composable
private fun ManualStepsDialog(strideMeters: Double, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var text by remember { mutableStateOf("") }
    val steps = text.toLongOrNull()?.takeIf { it in 1..ManualSteps.MAX_STEPS }
    val close = hidingKeyboard(onDismiss)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.manual_steps)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { value -> text = value.filter(Char::isDigit).take(MAX_DIGITS) },
                    label = { Text(stringResource(R.string.manual_steps_count)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Text(
                    if (steps == null) {
                        stringResource(R.string.manual_steps_hint, ManualSteps.MAX_STEPS.toInt())
                    } else {
                        stringResource(
                            R.string.manual_steps_preview,
                            // 無條件進位，少量步數也至少顯示 1 分鐘。
                            ((ManualSteps.durationMs(steps) + MS_PER_MINUTE - 1) / MS_PER_MINUTE).toInt(),
                            Formatting.distance(steps * strideMeters)
                        )
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(enabled = steps != null, onClick = hidingKeyboard { steps?.let(onConfirm) }) {
                Text(stringResource(R.string.manual_steps_add))
            }
        },
        dismissButton = {
            TextButton(onClick = close) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

/**
 * 從現在往前找空檔寫入 Health Connect（標記為手動輸入）。
 * 有讀取權限時避開當天所有來源已記錄步數的時段：Health Connect 同一時段只計入優先的來源，重疊會被蓋掉。
 */
private suspend fun addManualSteps(context: Context, steps: Long, strideMeters: Double): ManualResult {
    val sync = StepSync(context)
    val allowed = sync.hasPermission()
    val log = StepLog(context)
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val dayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
    val others = if (allowed && sync.canReadSteps()) {
        sync.stepSpans(Instant.ofEpochMilli(dayStart), Instant.ofEpochMilli(now))
    } else {
        null
    }
    val span = if (allowed) planSpan(log.recent(now) + others.orEmpty(), steps, now, dayStart) else null
    val written = span != null &&
        sync.write(Instant.ofEpochMilli(span.startMs), Instant.ofEpochMilli(span.endMs), steps, steps * strideMeters)
    if (written) log.record(span, now)
    val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(zone)
    val message = when {
        written -> context.getString(
            R.string.manual_steps_added,
            steps.toInt(),
            clock.format(Instant.ofEpochMilli(span.startMs)),
            clock.format(Instant.ofEpochMilli(span.endMs))
        )
        !allowed -> context.getString(R.string.manual_steps_no_permission)
        span == null -> context.getString(R.string.manual_steps_no_room)
        else -> context.getString(R.string.manual_steps_failed)
    }
    val note = if (written && others == null) "\n\n" + context.getString(R.string.manual_steps_no_read) else ""
    return ManualResult(message + note, written)
}

/** 今天之內、避開 [busy] 與進行中模擬的最晚時段；放不下回傳 null。 */
private fun planSpan(busy: List<TimeSpan>, steps: Long, now: Long, dayStart: Long): TimeSpan? {
    // 模擬中的步數還在累積、尚未寫入，這段時間也要避開。
    val running = MockLocationState.status as? MockLocationStatus.Running
    val session = running?.progress?.startedAtMs?.takeIf { it in 1 until now }?.let { TimeSpan(it, now) }
    return ManualSteps.place(steps, now, busy + listOfNotNull(session), dayStart)
}
