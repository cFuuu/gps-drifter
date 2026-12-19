package io.github.cfuuu.gpsdrifter.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import io.github.cfuuu.gpsdrifter.R

/** 設定頁數字欄位的解析：去掉前後空白，不是數字或超出範圍時回傳 null。 */
internal object NumberInput {
    fun parseInt(text: String, range: IntRange): Int? = text.trim().toIntOrNull()?.takeIf { it in range }

    fun parseDouble(text: String, range: ClosedFloatingPointRange<Double>): Double? =
        text.trim().toDoubleOrNull()?.takeIf { it in range }
}

/** 數字欄位的規則：顯示用的合法範圍 [rangeText]、鍵盤類型與解析方式。 */
internal class NumberRule<T : Any>(val rangeText: String, val keyboardType: KeyboardType, val parse: (String) -> T?) {
    companion object {
        fun ofInt(range: IntRange) =
            NumberRule("${range.first}–${range.last}", KeyboardType.Number) { NumberInput.parseInt(it, range) }

        fun ofDouble(range: ClosedFloatingPointRange<Double>) =
            NumberRule("${range.start}–${range.endInclusive}", KeyboardType.Decimal) {
                NumberInput.parseDouble(it, range)
            }
    }
}

/**
 * 設定頁的數字欄位：內容不合法時顯示紅框與 [rule] 的合法範圍。
 * 每次輸入合法的值都呼叫 [onInput]（供邊輸入邊套用）；按「完成」或離開欄位時以合法的值呼叫 [onCommit]。
 * 離開時內容仍不合法，就把文字還原為 [savedText]（目前生效的值）。
 */
@Composable
internal fun <T : Any> NumberSettingField(
    savedText: () -> String,
    label: Int,
    rule: NumberRule<T>,
    onInput: (T) -> Unit = {},
    onCommit: (T) -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    var text by remember { mutableStateOf(savedText()) }
    var focused by remember { mutableStateOf(false) }
    val latestCommit by rememberUpdatedState(onCommit)
    // 編輯中直接切到其他分頁時欄位被移除，不一定會收到失焦；移除時也提交合法的值。
    DisposableEffect(Unit) {
        onDispose { if (focused) rule.parse(text)?.let(latestCommit) }
    }
    val invalid = rule.parse(text) == null
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            rule.parse(it)?.let(onInput)
        },
        label = { Text(stringResource(label)) },
        isError = invalid,
        supportingText = if (invalid) {
            { Text(stringResource(R.string.settings_number_range, rule.rangeText)) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = rule.keyboardType, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
            // 只在「有焦點 → 失焦」時提交，避免初次組合時誤觸發。
            if (focused && !state.isFocused) {
                val value = rule.parse(text)
                if (value != null) onCommit(value) else text = savedText()
            }
            focused = state.isFocused
        }
    )
}
