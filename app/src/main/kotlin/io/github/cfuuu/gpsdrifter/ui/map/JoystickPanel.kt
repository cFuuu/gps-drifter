package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

/** 搖桿模式：起點、使用說明，以及「顯示在其他應用程式上層」權限狀態。 */
@Composable
internal fun JoystickSection(vm: DriftViewModel) {
    val context = LocalContext.current
    val canDraw = rememberCanDrawOverlays()
    val center = vm.center
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (center == null) {
                stringResource(R.string.hint_around)
            } else {
                stringResource(R.string.center_label, center.latitude, center.longitude)
            },
            style = MaterialTheme.typography.bodySmall
        )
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

private fun openOverlaySettings(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // 這台裝置沒有對應的設定頁。
    }
}
