package io.github.cfuuu.gpsdrifter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 全 App 共用的提示列。協程在 AppRoot 的範圍執行，顯示提示的面板關閉後，提示與「復原」仍然有效；
 * 同時只有一則，新的取代舊的。
 */
@Stable
internal class Notices(private val scope: CoroutineScope) {
    val host = SnackbarHostState()

    /** 顯示 [message]；有 [action] 時附上按鈕，按下呼叫 [onAction]。 */
    fun show(
        message: String,
        action: String? = null,
        duration: SnackbarDuration = SnackbarDuration.Short,
        onAction: () -> Unit = {}
    ) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            if (host.showSnackbar(message, action, duration = duration) == SnackbarResult.ActionPerformed) onAction()
        }
    }
}

/** 由 AppRoot 提供。 */
internal val LocalNotices = staticCompositionLocalOf<Notices> { error("LocalNotices is not provided") }

@Composable
internal fun rememberNotices(): Notices {
    val scope = rememberCoroutineScope()
    return remember(scope) { Notices(scope) }
}

/** 提示列的位置：蓋在底部導覽列上，避開系統手勢列與鍵盤；左右滑可以提早關掉。 */
@Composable
internal fun NoticeHost(notices: Notices, modifier: Modifier = Modifier) {
    SnackbarHost(
        hostState = notices.host,
        modifier = modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) { data ->
        // 每則提示各自的滑動狀態，上一則滑掉後不會影響下一則。
        key(data) {
            val swipe = rememberSwipeToDismissBoxState()
            LaunchedEffect(swipe.currentValue) {
                if (swipe.currentValue != SwipeToDismissBoxValue.Settled) data.dismiss()
            }
            // 墊上導覽列的底色並至少同高，黑條四周才不會露出下面的文字。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .heightIn(min = BAR_MIN_HEIGHT),
                contentAlignment = Alignment.Center
            ) {
                SwipeToDismissBox(state = swipe, backgroundContent = {}) { Snackbar(data) }
            }
        }
    }
}
