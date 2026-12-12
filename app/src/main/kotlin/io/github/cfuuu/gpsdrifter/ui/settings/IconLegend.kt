package io.github.cfuuu.gpsdrifter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R

/** 地圖頁上圖示的意思。 */
private val LEGEND: List<Pair<ImageVector, Int>> = listOf(
    Icons.Filled.TripOrigin to R.string.mode_around,
    Icons.Filled.Repeat to R.string.mode_loop,
    Icons.Filled.SwapHoriz to R.string.mode_ping_pong,
    Icons.Filled.SportsEsports to R.string.mode_joystick,
    Icons.AutoMirrored.Filled.DirectionsWalk to R.string.plan_foot,
    Icons.AutoMirrored.Filled.DirectionsBike to R.string.plan_bike,
    Icons.Filled.DirectionsCar to R.string.plan_car,
    Icons.Filled.Timeline to R.string.plan_straight,
    Icons.AutoMirrored.Filled.Undo to R.string.route_undo,
    Icons.Filled.DeleteSweep to R.string.route_clear,
    Icons.Filled.BookmarkAdd to R.string.save_place,
    Icons.Filled.Layers to R.string.layer_switch
)

/** 設定頁的「圖示說明」：把只剩圖示的按鈕對應回名稱。 */
@Composable
internal fun IconLegendCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.icon_legend_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.icon_legend_note), style = MaterialTheme.typography.bodySmall)
            for ((icon, label) in LEGEND) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
