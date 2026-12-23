package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.service.JoystickPlacement
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** 搖桿模式：使用說明，以及「顯示在其他應用程式上層」權限狀態。 */
@Composable
internal fun JoystickSection() {
    val context = LocalContext.current
    val canDraw = rememberCanDrawOverlays()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.joystick_hint), style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                if (canDraw) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (canDraw) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
            Text(
                stringResource(if (canDraw) R.string.joystick_overlay_ok else R.string.joystick_overlay_missing),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            if (!canDraw) {
                TextButton(onClick = { openOverlaySettings(context) }) { Text(stringResource(R.string.setup_grant)) }
            }
        }
    }
}

/** 開啟本 App 的「顯示在其他應用程式上層」權限設定頁（搖桿與懸浮控制窗共用）。 */
internal fun openOverlaySettings(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // 這台裝置沒有對應的設定頁。
    }
}

/** 搖桿模擬中，讓懸浮搖桿停在控制面板上方，喜好點或設定面板開著時隱藏；離開 App 時恢復原狀。 */
@Composable
internal fun KeepJoystickAbovePanel(sheet: SheetState) {
    val rootView = LocalView.current.rootView
    val scope = rememberCoroutineScope()
    val controlsHidden = LocalControlsHidden.current
    // 地圖頁下緣到視窗底部的距離，也就是底部導覽列的高度。
    var belowPx by remember { mutableFloatStateOf(0f) }
    Spacer(
        Modifier.fillMaxSize().onGloballyPositioned { belowPx = rootView.height - it.boundsInWindow().bottom }
    )
    LifecycleStartEffect(sheet) {
        val job = scope.launch {
            launch { snapshotFlow { controlsHidden.value }.collect { JoystickPlacement.hidden = it } }
            snapshotFlow { (belowPx + sheet.heightPx).roundToInt() }.collect { JoystickPlacement.coveredPx = it }
        }
        onStopOrDispose {
            job.cancel()
            JoystickPlacement.coveredPx = 0
            JoystickPlacement.hidden = false
        }
    }
}
