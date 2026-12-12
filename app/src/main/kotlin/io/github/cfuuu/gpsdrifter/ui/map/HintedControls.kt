package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

/** 長按會顯示 [text] 的提示框；同時讓純圖示的控制項有名稱可讀。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Hint(text: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberTooltipState(),
        content = content
    )
}

/** 只顯示圖示的單選晶片；名稱放在長按提示與無障礙說明裡。 */
@Composable
internal fun IconChoiceChip(
    selected: Boolean,
    enabled: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Hint(label) {
        FilterChip(
            selected = selected,
            enabled = enabled,
            onClick = onClick,
            label = { Icon(icon, contentDescription = label) }
        )
    }
}

/** 只顯示圖示的外框按鈕；名稱放在長按提示與無障礙說明裡。 */
@Composable
internal fun HintedIconButton(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Hint(label) {
        OutlinedIconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label) }
    }
}
