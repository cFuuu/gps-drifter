package io.github.cfuuu.gpsdrifter.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.cfuuu.gpsdrifter.R

/** 名稱長度上限。 */
private const val MAX_NAME_LENGTH = 60

/**
 * Asks for a short non-blank name；[extra] 可在名稱欄下方加其他選項。
 * 開啟時名稱欄自動取得焦點（跳出鍵盤），預設文字全選，直接打字就會取代。
 */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    extra: (@Composable () -> Unit)? = null
) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val close = hidingKeyboard(onDismiss)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = field,
                    onValueChange = {
                        field = if (it.text.length <= MAX_NAME_LENGTH) it else it.copy(it.text.take(MAX_NAME_LENGTH))
                    },
                    label = { Text(stringResource(R.string.name_prompt)) },
                    singleLine = true,
                    modifier = Modifier.focusRequester(focus)
                )
                extra?.invoke()
            }
        },
        confirmButton = {
            TextButton(
                enabled = field.text.isNotBlank(),
                onClick = hidingKeyboard { onConfirm(field.text.trim()) }
            ) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}
