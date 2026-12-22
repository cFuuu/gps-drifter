package io.github.cfuuu.gpsdrifter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import kotlinx.coroutines.launch

/**
 * 由下往上拉出的選單面板（比照 Google Maps）：握把、標題、X，背景變暗；
 * 下滑、點背景、按返回鍵或 X 都會關閉。內容拿到的 close 會先播完收合動畫再呼叫 onDismiss。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = {
        scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            IconButton(onClick = close) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.sheet_close))
            }
        }
        content(close)
        Spacer(Modifier.height(16.dp))
    }
}

/** 面板裡的一個選項：整列可點，[selected] 時加底色並打勾，[danger] 時文字用警示色。 */
@Composable
internal fun AppSheetItem(text: String, selected: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(text, color = if (danger) scheme.error else Color.Unspecified) },
        trailingContent = { if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary) },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) scheme.secondaryContainer else Color.Transparent
        ),
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    )
}
