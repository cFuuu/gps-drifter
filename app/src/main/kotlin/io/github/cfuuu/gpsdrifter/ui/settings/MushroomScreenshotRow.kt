package io.github.cfuuu.gpsdrifter.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.canReadImages
import io.github.cfuuu.gpsdrifter.service.imagePermission

/**
 * 截圖自動記錄蘑菇：打開時要求讀取相片權限；被拒絕時提示並提供前往系統設定的按鈕。
 * 回到畫面時重新檢查權限（使用者可能在系統設定改過）。
 */
@Composable
internal fun MushroomScreenshotRow(settings: SettingsStore) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(canReadImages(context)) }
    var denied by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        granted = canReadImages(context)
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
        settings.mushroomScreenshotCapture = ok
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_mushroom_screenshot))
            Text(stringResource(R.string.settings_mushroom_screenshot_desc), style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = settings.mushroomScreenshotCapture && granted,
            onCheckedChange = { on ->
                if (on && !granted) request.launch(imagePermission()) else settings.mushroomScreenshotCapture = on
            }
        )
    }
    if (denied && !granted) {
        Text(stringResource(R.string.settings_mushroom_screenshot_denied), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { openAppSettings(context) }) {
            Text(stringResource(R.string.settings_mushroom_screenshot_open_settings))
        }
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )
}
