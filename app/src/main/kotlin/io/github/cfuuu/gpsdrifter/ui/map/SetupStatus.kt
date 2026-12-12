package io.github.cfuuu.gpsdrifter.ui.map

import android.app.AppOpsManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

/** 開始模擬前必須完成的設定。 */
data class SetupStatus(
    val developerOptions: Boolean,
    val mockApp: Boolean,
    val location: Boolean,
    val notification: Boolean
) {
    val missing: Int get() = listOf(developerOptions, mockApp, location, notification).count { !it }
}

private const val MOCK_LOCATION_OP = "android:mock_location"

/** 讀取目前的設定狀態。 */
fun readSetupStatus(context: Context): SetupStatus {
    val developerOn = Settings.Global.getInt(
        context.contentResolver,
        Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
        0
    ) == 1
    return SetupStatus(
        developerOptions = developerOn,
        mockApp = isSelectedMockApp(context),
        location = hasLocationPermission(context),
        notification = hasNotificationPermission(context)
    )
}

/** 是否已在「開發人員選項 > 選取模擬位置應用程式」選了本 App。 */
private fun isSelectedMockApp(context: Context): Boolean {
    val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
    return try {
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(MOCK_LOCATION_OP, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(MOCK_LOCATION_OP, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: IllegalArgumentException) {
        false
    }
}

private fun Context.findLifecycleOwner(): LifecycleOwner? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is LifecycleOwner) return current
        current = current.baseContext
    }
    return null
}

/** 每次回到前景（例如從系統設定回來）就執行 [onResume]。 */
@Composable
private fun OnResume(onResume: () -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onResume)
    DisposableEffect(context) {
        val owner = context.findLifecycleOwner()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) latest()
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
}

/** 設定狀態；每次回到前景都會重新讀取。 */
@Composable
fun rememberSetupStatus(): SetupStatus {
    val context = LocalContext.current
    var status by remember { mutableStateOf(readSetupStatus(context)) }
    OnResume { status = readSetupStatus(context) }
    return status
}

/** 是否已允許「顯示在其他應用程式上層」（搖桿視窗需要）；每次回到前景都會重新讀取。 */
@Composable
fun rememberCanDrawOverlays(): Boolean {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    OnResume { allowed = Settings.canDrawOverlays(context) }
    return allowed
}
