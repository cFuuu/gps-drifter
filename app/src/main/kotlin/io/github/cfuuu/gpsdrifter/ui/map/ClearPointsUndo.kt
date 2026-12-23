package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.LocalNotices
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

/**
 * 清除全部路徑點，並在 提示列顯示「已清除 N 個路徑點」與「復原」。
 * 清除鈕緊貼在「復原一點」旁邊容易誤按，按「復原」會把整組點（含已規劃的道路）放回去。
 */
@Composable
internal fun rememberClearPointsWithUndo(vm: DriftViewModel): () -> Unit {
    val resources = LocalResources.current
    val notices = LocalNotices.current
    return remember(vm, notices) {
        {
            vm.clearPoints()?.let { cleared ->
                val count = cleared.anchors.size
                notices.show(
                    resources.getQuantityString(R.plurals.points_cleared, count, count),
                    resources.getString(R.string.undo)
                ) { vm.restorePoints(cleared) }
            }
        }
    }
}
