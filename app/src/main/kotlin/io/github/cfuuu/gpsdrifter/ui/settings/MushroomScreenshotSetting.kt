package io.github.cfuuu.gpsdrifter.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.imagePermission

/** 截圖自動記錄蘑菇：打開時要求讀取相片權限（[granted] 為目前狀態）；被拒絕時提供前往系統設定的入口。 */
@Composable
internal fun MushroomScreenshotSetting(settings: SettingsStore, granted: Boolean) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        denied = !ok
        settings.mushroomScreenshotCapture = ok
    }
    SwitchSetting(
        SettingLabel(
            Icons.Filled.Screenshot,
            R.string.settings_mushroom_screenshot,
            R.string.settings_mushroom_screenshot_short
        ),
        settings.mushroomScreenshotCapture && granted,
        alert = SettingAlert(R.string.settings_mushroom_screenshot_denied) { openAppSettings(context) }
            .takeIf { denied && !granted }
    ) { on ->
        if (on && !granted) request.launch(imagePermission()) else settings.mushroomScreenshotCapture = on
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )
}
