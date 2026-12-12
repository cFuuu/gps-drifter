package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R

/** 地圖上方的準備狀態列：全部完成後不顯示。 */
@Composable
fun SetupChecklist(status: SetupStatus, onRequestPermissions: () -> Unit, modifier: Modifier = Modifier) {
    if (status.missing == 0) return
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(true) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.setup_missing, status.missing),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null
                )
            }
            if (expanded) {
                ChecklistRows(status, context, onRequestPermissions)
            }
        }
    }
}

@Composable
private fun ChecklistRows(status: SetupStatus, context: Context, onRequestPermissions: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ChecklistRow(R.string.setup_developer, status.developerOptions, R.string.setup_open_about) {
            openSettings(context, Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
        ChecklistRow(R.string.setup_mock_app, status.mockApp, R.string.setup_open_developer) {
            openSettings(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        }
        ChecklistRow(R.string.setup_location, status.location, R.string.setup_grant, onRequestPermissions)
        ChecklistRow(R.string.setup_notification, status.notification, R.string.setup_grant, onRequestPermissions)
    }
}

@Composable
private fun ChecklistRow(label: Int, done: Boolean, actionLabel: Int, onAction: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (!done) TextButton(onClick = onAction) { Text(stringResource(actionLabel)) }
    }
}

private fun openSettings(context: Context, action: String) {
    try {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // 這台裝置沒有對應的設定頁；畫面上的文字已說明手動步驟。
    }
}
