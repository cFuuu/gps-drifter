package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.library.setMushroomCleared
import io.github.cfuuu.gpsdrifter.service.MushroomAlarms
import io.github.cfuuu.gpsdrifter.simulation.DurationText
import io.github.cfuuu.gpsdrifter.ui.hidingKeyboard

private const val MAX_INPUT_CHARS = 16

/** 輸入遊戲畫面上的戰鬥剩餘時間；戰鬥結束時刻 = 現在 + 剩餘時間，結束後再開始重生倒數。 */
@Composable
internal fun MushroomTimerDialog(store: LibraryStore, spot: MushroomSpot, onClose: () -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    val remainingMs = DurationText.parse(text)
    val close = hidingKeyboard(onClose)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.mushroom_set_timer)) },
        text = {
            Column {
                Text(spot.name)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(MAX_INPUT_CHARS) },
                    label = { Text(stringResource(R.string.mushroom_timer_label)) },
                    supportingText = { Text(stringResource(R.string.mushroom_timer_hint)) },
                    isError = text.isNotBlank() && remainingMs == null,
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = remainingMs != null,
                onClick = {
                    val battleEnd = System.currentTimeMillis() + (remainingMs ?: 0L)
                    store.setMushroomCleared(spot.id, battleEnd)
                    MushroomAlarms.schedule(context, spot.copy(clearedAtMs = battleEnd))
                    close()
                }
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}
