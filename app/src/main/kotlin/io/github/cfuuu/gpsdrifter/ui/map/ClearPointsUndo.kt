package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalResources
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import kotlinx.coroutines.launch

/**
 * 清除全部路徑點，並在 [snackbar] 顯示「已清除 N 個路徑點」與「復原」。
 * 清除鈕緊貼在「復原一點」旁邊容易誤按，按「復原」會把整組點（含已規劃的道路）放回去。
 */
@Composable
internal fun rememberClearPointsWithUndo(vm: DriftViewModel, snackbar: SnackbarHostState): () -> Unit {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    return remember(vm, snackbar) {
        {
            vm.clearPoints()?.let { cleared ->
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val count = cleared.anchors.size
                    val result = snackbar.showSnackbar(
                        message = resources.getQuantityString(R.plurals.points_cleared, count, count),
                        actionLabel = resources.getString(R.string.undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) vm.restorePoints(cleared)
                }
            }
        }
    }
}
