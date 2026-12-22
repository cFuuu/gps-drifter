package io.github.cfuuu.gpsdrifter.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.map.ModeIcons

/** 圖示、名稱，以及（只有模式才有的）一句說明。 */
private data class LegendItem(val icon: ImageVector, val name: Int, val description: Int? = null)

private val LEGEND: List<LegendItem> = listOf(
    LegendItem(ModeIcons.Around, R.string.mode_around, R.string.mode_around_desc),
    LegendItem(ModeIcons.Loop, R.string.mode_loop, R.string.mode_loop_desc),
    LegendItem(ModeIcons.PingPong, R.string.mode_ping_pong, R.string.mode_ping_pong_desc),
    LegendItem(Icons.Filled.SportsEsports, R.string.mode_joystick, R.string.mode_joystick_desc),
    LegendItem(Icons.AutoMirrored.Filled.DirectionsWalk, R.string.plan_foot),
    LegendItem(Icons.AutoMirrored.Filled.DirectionsRun, R.string.speed_jog_name),
    LegendItem(Icons.AutoMirrored.Filled.DirectionsBike, R.string.plan_bike),
    LegendItem(Icons.Filled.DirectionsCar, R.string.plan_car),
    LegendItem(Icons.Filled.Timeline, R.string.plan_straight),
    LegendItem(Icons.AutoMirrored.Filled.Undo, R.string.route_undo),
    LegendItem(Icons.Filled.DeleteSweep, R.string.route_clear),
    LegendItem(Icons.Filled.UTurnLeft, R.string.return_to_start),
    LegendItem(Icons.Outlined.FolderOpen, R.string.pick_saved_legend),
    LegendItem(Icons.Filled.BookmarkAdd, R.string.save_legend),
    LegendItem(Icons.Filled.Layers, R.string.layer_switch)
)

/** 設定頁的「圖示說明」：把只剩圖示的按鈕對應回名稱，模式另外附上說明。模式以外的圖示預設收合，用小箭頭展開。 */
@Composable
internal fun IconLegendCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.icon_legend_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.icon_legend_note), style = MaterialTheme.typography.bodySmall)
            val (modes, others) = LEGEND.partition { it.description != null }
            modes.forEach { LegendRow(it) }
            var expanded by rememberSaveable { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.icon_legend_more, others.size),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null
                )
            }
            if (expanded) others.forEach { LegendRow(it) }
        }
    }
}

@Composable
private fun LegendRow(item: LegendItem) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(stringResource(item.name), style = MaterialTheme.typography.bodyMedium)
            item.description?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
        }
    }
}
