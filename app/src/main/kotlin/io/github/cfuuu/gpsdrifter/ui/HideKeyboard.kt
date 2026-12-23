package io.github.cfuuu.gpsdrifter.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

/** 輸入對話框關閉前先收起鍵盤，否則焦點回到地圖頁的搜尋框時鍵盤會留著。 */
@Composable
internal fun hidingKeyboard(action: () -> Unit): () -> Unit {
    val keyboard = LocalSoftwareKeyboardController.current
    return {
        keyboard?.hide()
        action()
    }
}
