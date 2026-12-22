package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.launch

/** 長按會顯示 [text] 的提示框；同時讓純圖示的控制項有名稱可讀。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content
    )
}

/** 圖示與它的名稱。 */
internal class IconChoice(val icon: ImageVector, val label: String)

/** 只顯示圖示的單選晶片，圖示置中；名稱放在長按提示與無障礙說明裡。寬度由 [modifier] 決定。 */
@Composable
internal fun IconChoiceChip(
    choice: IconChoice,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 寬度的權重要加在最外層的容器上，Row 才讀得到；提示框與晶片再填滿這個容器。
    Box(modifier = modifier) {
        Hint(choice.label) {
            FilterChip(
                selected = selected,
                enabled = enabled,
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Icon(choice.icon, contentDescription = choice.label)
                    }
                }
            )
        }
    }
}

/** 只顯示圖示的外框按鈕；名稱放在長按提示與無障礙說明裡。 */
@Composable
internal fun HintedIconButton(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Hint(label) {
        OutlinedIconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label) }
    }
}

/** ⓘ 圖示：點一下顯示 [text] 的說明，平常不佔版面。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InfoHint(text: String) {
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text) } },
        state = state
    ) {
        IconButton(onClick = { scope.launch { state.show() } }) {
            Icon(Icons.Outlined.Info, contentDescription = text, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
