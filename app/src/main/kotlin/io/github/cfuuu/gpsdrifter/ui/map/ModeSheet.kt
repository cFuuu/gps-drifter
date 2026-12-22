package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.AppSheet
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode

/** 模式面板：每個模式一列（圖示、名稱、一句說明），列與列之間有分隔線；點一下立即切換並關閉。 */
@Composable
internal fun ModeSheet(current: DriftMode, onPick: (DriftMode) -> Unit, onDismiss: () -> Unit) {
    AppSheet(stringResource(R.string.mode_title), onDismiss) { close ->
        Column(Modifier.padding(horizontal = 12.dp).selectableGroup()) {
            DriftMode.entries.forEachIndexed { index, mode ->
                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                ModeRow(mode, selected = mode == current) {
                    onPick(mode)
                    close()
                }
            }
        }
    }
}

@Composable
private fun ModeRow(mode: DriftMode, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(stringResource(mode.nameRes()), style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(stringResource(mode.shortDescriptionRes())) },
        leadingContent = {
            Icon(
                mode.icon(),
                contentDescription = null,
                tint = if (selected) scheme.primary else scheme.onSurfaceVariant
            )
        },
        trailingContent = {
            if (selected) {
                Icon(Icons.Filled.Check, stringResource(R.string.mode_selected), tint = scheme.primary)
            }
        },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) scheme.secondaryContainer else Color.Transparent
        ),
        modifier = Modifier
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    )
}
