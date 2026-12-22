package io.github.cfuuu.gpsdrifter.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MushroomAlarms
import io.github.cfuuu.gpsdrifter.service.leadText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 分段按鈕上代表「自訂」的值。 */
private const val CUSTOM = -1
private const val CUSTOM_MIN_SECONDS = 5
private val LabelPadding = PaddingValues(horizontal = 4.dp)

// 自訂秒數：至少 5 秒，最多到設定允許的上限。
private val CUSTOM_RANGE = CUSTOM_MIN_SECONDS..SettingsStore.MUSHROOM_LEAD_RANGE.last

/** 重生前提醒：關閉、20 秒、30 秒、1 分或自訂秒數；改了就重新排定還在倒數的提醒。 */
@Composable
internal fun MushroomLeadPicker(settings: SettingsStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val presets = SettingsStore.MUSHROOM_LEAD_PRESETS
    var custom by rememberSaveable { mutableStateOf(settings.mushroomLeadSeconds !in presets) }
    var customText by rememberSaveable { mutableStateOf(settings.mushroomLeadSeconds.toString()) }
    val apply = { seconds: Int ->
        settings.mushroomLeadSeconds = seconds
        scope.launch(Dispatchers.IO) { MushroomAlarms.rescheduleAll(context.applicationContext) }
        Unit
    }
    Text(stringResource(R.string.settings_mushroom_lead))
    val options = presets + CUSTOM
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = if (option == CUSTOM) custom else !custom && settings.mushroomLeadSeconds == option,
                onClick = {
                    custom = option == CUSTOM
                    if (option != CUSTOM) apply(option)
                },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                // 不顯示打勾，五個短標籤才放得下。
                icon = {},
                // 預設左右留白太大，字體放大時「30 秒」會從空格換行，只剩看得到的「30」。
                contentPadding = LabelPadding,
                label = { Text(leadLabel(context, option), maxLines = 1, softWrap = false) }
            )
        }
    }
    if (custom) {
        OutlinedTextField(
            value = customText,
            onValueChange = {
                customText = it
                it.trim().toIntOrNull()?.takeIf { seconds -> seconds in CUSTOM_RANGE }?.let(apply)
            },
            label = { Text(stringResource(R.string.settings_mushroom_lead_seconds)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    }
    ExactAlarmHint(enabled = settings.mushroomLeadSeconds > 0)
}

/** 提醒開啟但沒有「鬧鐘與提醒」權限時，提示並提供前往開啟的按鈕；回到畫面時重新檢查。 */
@Composable
private fun ExactAlarmHint(enabled: Boolean) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(MushroomAlarms.canExact(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = MushroomAlarms.canExact(context)
        onPauseOrDispose {}
    }
    if (!enabled || allowed) return
    Text(stringResource(R.string.settings_exact_alarm_hint), style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = { openExactAlarmSettings(context) }) {
        Text(stringResource(R.string.settings_exact_alarm_grant))
    }
}

private fun leadLabel(context: Context, option: Int): String = when (option) {
    CUSTOM -> context.getString(R.string.settings_mushroom_lead_custom)
    0 -> context.getString(R.string.settings_mushroom_lead_off)
    // 選項很窄，數字與單位之間不留空格。
    else -> leadText(context, option.toLong()).replace(" ", "")
}

// 只有 Android 12 以上會走到這裡（以下版本不需要權限，canExact 恆為 true）。
@android.annotation.SuppressLint("InlinedApi")
private fun openExactAlarmSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
    )
}
