package io.github.cfuuu.gpsdrifter.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val ROW_MIN_HEIGHT = 56.dp
private val GROUP_SHAPE = RoundedCornerShape(16.dp)

/** 圖示、名稱與開關列的一句說明（字串資源）。 */
internal class SettingLabel(val icon: ImageVector, val title: Int, val description: Int? = null)

/** 需要處理的事（例如缺少權限）：以警示色顯示在該列下方，點了就去處理。 */
internal class SettingAlert(val text: Int, val onClick: () -> Unit)

/** 一組相關的設定：上方小標題，下面是同一塊底色的列。 */
@Composable
internal fun SettingsGroup(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp).semantics { heading() }
        )
        Surface(shape = GROUP_SHAPE, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

/** 點了會開面板（或前往別處）的設定；[value] 是目前的值。 */
@Composable
internal fun ValueSetting(
    label: SettingLabel,
    value: String?,
    enabled: Boolean = true,
    alert: SettingAlert? = null,
    onClick: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick).settingRow(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LabelTexts(label, value, enabled, Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AlertLine(alert)
    }
}

/** 直接在列上切換的設定；整列都可以點。 */
@Composable
internal fun SwitchSetting(
    label: SettingLabel,
    checked: Boolean,
    enabled: Boolean = true,
    alert: SettingAlert? = null,
    onChange: (Boolean) -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
                .settingRow(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LabelTexts(label, label.description?.let { stringResource(it) }, enabled, Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
        AlertLine(alert)
    }
}

private fun Modifier.settingRow() =
    fillMaxWidth().heightIn(min = ROW_MIN_HEIGHT).padding(horizontal = 16.dp, vertical = 10.dp)

@Composable
private fun LabelTexts(label: SettingLabel, detail: String?, enabled: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme

    // 停用時比照 Material 的停用透明度。
    fun Color.orDisabled() = if (enabled) this else scheme.onSurface.copy(alpha = DISABLED_ALPHA)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(label.icon, contentDescription = null, tint = scheme.primary.orDisabled())
        Column {
            Text(
                stringResource(label.title),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface.orDisabled()
            )
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant.orDisabled()
                )
            }
        }
    }
}

@Composable
private fun AlertLine(alert: SettingAlert?) {
    if (alert == null) return
    Row(
        modifier = Modifier.clickable(role = Role.Button, onClick = alert.onClick).settingRow(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(alert.text),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error
        )
    }
}

private const val DISABLED_ALPHA = 0.38f
