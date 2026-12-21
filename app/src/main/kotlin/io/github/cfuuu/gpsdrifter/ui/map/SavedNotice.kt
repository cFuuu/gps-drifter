package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalResources
import io.github.cfuuu.gpsdrifter.R
import kotlinx.coroutines.launch

/** 切到收藏頁的指定分頁（參數為分頁編號）；由 AppRoot 提供，地圖頁儲存後的「查看」使用。 */
internal val LocalOpenFavorites = staticCompositionLocalOf<(Int) -> Unit> { {} }

/**
 * 從地圖儲存地點、路線或蘑菇點後，在 [snackbar] 顯示「已儲存「名稱」」與「查看」；
 * 回傳的函式參數為名稱與收藏頁的分頁編號，按「查看」時切到該分頁。
 */
@Composable
internal fun rememberSavedNotice(snackbar: SnackbarHostState): (String, Int) -> Unit {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    // 只保留最新的切頁動作，不因重組傳入新的 lambda 而重建。
    val openFavorites by rememberUpdatedState(LocalOpenFavorites.current)
    return remember(snackbar) {
        { name, page ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar(
                    message = resources.getString(R.string.saved_item, name),
                    actionLabel = resources.getString(R.string.view_saved),
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) openFavorites(page)
            }
        }
    }
}
