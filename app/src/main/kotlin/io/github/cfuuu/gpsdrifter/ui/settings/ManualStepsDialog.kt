package io.github.cfuuu.gpsdrifter.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.health.StepLog
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.ManualSteps
import io.github.cfuuu.gpsdrifter.simulation.TimeSpan
import io.github.cfuuu.gpsdrifter.ui.map.Formatting
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private const val MS_PER_MINUTE = 60_000L
private val MAX_DIGITS = ManualSteps.MAX_STEPS.toString().length

/** 設定頁的「手動增加步數」按鈕；需要先開啟步數同步（已取得 Health Connect 權限）。 */
@Composable
internal fun ManualStepsButton(settings: SettingsStore) {
    val context = LocalContext.current
    // 寫入期間對話框可能已關閉，協程放在按鈕這層，不會跟著對話框被取消。
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, enabled = settings.stepSyncEnabled) {
        Text(stringResource(R.string.manual_steps))
    }
    if (open) {
        ManualStepsDialog(
            strideMeters = settings.strideMeters,
            onDismiss = { open = false },
            onConfirm = { steps ->
                open = false
                scope.launch {
                    val message = addManualSteps(context, steps, settings.strideMeters)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}

@Composable
private fun ManualStepsDialog(strideMeters: Double, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var text by remember { mutableStateOf("") }
    val steps = text.toLongOrNull()?.takeIf { it in 1..ManualSteps.MAX_STEPS }
    AlertDialog(
        onDismissRequest = onDismiss,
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
                            (ManualSteps.durationMs(steps) / MS_PER_MINUTE).toInt(),
                            Formatting.distance(steps * strideMeters)
                        )
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(enabled = steps != null, onClick = { steps?.let(onConfirm) }) {
                Text(stringResource(R.string.manual_steps_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

/** 從現在往前找空檔寫入 Health Connect（標記為手動輸入），回傳要顯示給使用者的結果。 */
private suspend fun addManualSteps(context: Context, steps: Long, strideMeters: Double): String {
    val sync = StepSync(context)
    val allowed = sync.hasPermission()
    val log = StepLog(context)
    val now = System.currentTimeMillis()
    val span = if (allowed) planSpan(log, steps, now) else null
    val written = span != null &&
        sync.write(Instant.ofEpochMilli(span.startMs), Instant.ofEpochMilli(span.endMs), steps, steps * strideMeters)
    if (written) log.record(span!!, now)
    val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
    return when {
        written -> context.getString(
            R.string.manual_steps_added,
            steps.toInt(),
            clock.format(Instant.ofEpochMilli(span!!.startMs)),
            clock.format(Instant.ofEpochMilli(span.endMs))
        )
        !allowed -> context.getString(R.string.manual_steps_no_permission)
        span == null -> context.getString(R.string.manual_steps_no_room)
        else -> context.getString(R.string.manual_steps_failed)
    }
}

/** 今天之內、避開已寫入時段與進行中模擬的最晚時段；放不下回傳 null。 */
private fun planSpan(log: StepLog, steps: Long, now: Long): TimeSpan? {
    val zone = ZoneId.systemDefault()
    val dayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
    // 模擬中的步數還在累積、尚未寫入，這段時間也要避開。
    val running = MockLocationState.status as? MockLocationStatus.Running
    val session = running?.progress?.startedAtMs?.takeIf { it in 1 until now }?.let { TimeSpan(it, now) }
    return ManualSteps.place(steps, now, log.recent(now) + listOfNotNull(session), dayStart)
}
