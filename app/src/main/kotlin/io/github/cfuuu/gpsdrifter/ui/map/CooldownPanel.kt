package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.simulation.Cooldown
import io.github.cfuuu.gpsdrifter.simulation.CooldownCheck
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.check
import kotlinx.coroutines.delay

private const val TICK_MS = 1_000L

/** 從最後位置移到 [target] 還要冷卻多久，每秒更新；沒有紀錄或沒有目標時回傳 null。 */
@Composable
internal fun rememberCooldownCheck(store: CooldownStore, target: GeoPoint?): CooldownCheck? {
    val now by produceState(System.currentTimeMillis(), target) {
        // 沒有目標時不需要每秒更新。
        while (target != null) {
            delay(TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val fix = store.lastFix()
    return if (target == null || fix == null) null else Cooldown.check(fix.point, fix.atMillis, target, now)
}

/** 停止模擬時位置會跳回真實位置：回傳該次移動的距離與建議冷卻秒數，不需要冷卻就回傳 null。 */
internal fun stopJump(store: CooldownStore, current: GeoPoint): Pair<Double, Long>? {
    val real = store.realOrigin() ?: return null
    val distance = GeoMath.distanceMeters(current, real)
    val seconds = Cooldown.requiredSeconds(distance)
    return if (seconds > 0L) distance to seconds else null
}

/** 控制卡裡的冷卻資訊與「冷卻後自動開始」開關。 */
@Composable
internal fun CooldownInfo(check: CooldownCheck, autoStart: Boolean, onAutoStartChange: (Boolean) -> Unit) {
    if (check.requiredSeconds == 0L) return
    val distance = Formatting.distance(check.distanceMeters)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (check.isCoolingDown) {
            Text(
                stringResource(
                    R.string.cooldown_waiting,
                    distance,
                    Formatting.duration(check.requiredSeconds),
                    Formatting.duration(check.remainingSeconds)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.cooldown_auto_start),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = autoStart, onCheckedChange = onAutoStartChange)
            }
        } else {
            Text(
                stringResource(R.string.cooldown_done, distance),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** 冷卻還沒結束就按開始時的確認。 */
@Composable
internal fun EarlyStartDialog(check: CooldownCheck, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cooldown_early_title)) },
        text = {
            Text(
                stringResource(
                    R.string.cooldown_early_body,
                    Formatting.distance(check.distanceMeters),
                    Formatting.duration(check.remainingSeconds)
                )
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.cooldown_early_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** 停止模擬會讓位置跳回真實位置，先提醒距離與建議等待時間。 */
@Composable
internal fun StopWarningDialog(distanceMeters: Double, seconds: Long, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.stop_warn_title)) },
        text = {
            Text(
                stringResource(
                    R.string.stop_warn_body,
                    Formatting.distance(distanceMeters),
                    Formatting.duration(seconds)
                )
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.stop_warn_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
