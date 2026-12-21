package io.github.cfuuu.gpsdrifter.ui.library

import android.content.res.Resources
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.RecentItem
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.data.library.deletePlace
import io.github.cfuuu.gpsdrifter.data.library.deleteRecent
import io.github.cfuuu.gpsdrifter.data.library.deleteRoute
import io.github.cfuuu.gpsdrifter.data.library.restorePlace
import io.github.cfuuu.gpsdrifter.data.library.restoreRecent
import io.github.cfuuu.gpsdrifter.data.library.restoreRoute
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.map.ModeIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 清單上方已有數量列（ListHeader），頂端只留一點間距。
private val LIST_PADDING = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 16.dp)
private val EMPTY_ICON_SIZE = 48.dp

/** 多選狀態：有選取的項目就是多選中，此時點卡片改為切換選取。長按卡片開始多選。 */
internal class Selection(val ids: Set<Long>, val onToggle: (Long) -> Unit, val onStart: (Long) -> Unit) {
    val active: Boolean get() = ids.isNotEmpty()
}

/** 地點卡片的動作；[center] 為計算「距離地圖中心」的基準，null 時改顯示座標。 */
internal class PlaceCallbacks(
    val onLoad: (FavoritePlace) -> Unit,
    val onRename: (FavoritePlace) -> Unit,
    val onExport: (FavoritePlace) -> Unit,
    val center: GeoPoint? = null
)

/** 路線卡片的動作。 */
internal class RouteCallbacks(
    val onLoad: (SavedRoute) -> Unit,
    val onRename: (SavedRoute) -> Unit,
    val onExport: (SavedRoute) -> Unit
)

/** 最近使用卡片的動作。 */
internal class RecentCallbacks(val onLoad: (RecentItem) -> Unit, val onPromote: (RecentItem) -> Unit)

/** 一張卡片的內容與點擊（非多選時）；[icon] 為左側的類型圖示（地點、循環、來回）。 */
internal class EntryContent(
    val id: Long,
    val title: String,
    val subtitle: String,
    val icon: ImageVector? = null,
    val onClick: () -> Unit
)

@Composable
internal fun PlacesList(
    items: List<FavoritePlace>,
    store: LibraryStore,
    undo: UndoNotifier,
    selection: Selection,
    callbacks: PlaceCallbacks
) {
    CardList(items, R.string.empty_places, { it.id }, PlaceIcon) { place ->
        EntryCard(
            EntryContent(place.id, place.name, placeSubtitle(place.point, callbacks.center), PlaceIcon) {
                callbacks.onLoad(place)
            },
            listOf(
                MenuAction(R.string.rename) { callbacks.onRename(place) },
                MenuAction(R.string.gpx_export) { callbacks.onExport(place) },
                MenuAction(R.string.delete, danger = true) {
                    store.deletePlace(place.id)?.let { removed ->
                        undo.show(place.name) { store.restorePlace(removed) }
                    }
                }
            ),
            selection
        )
    }
}

@Composable
internal fun RoutesList(
    items: List<SavedRoute>,
    store: LibraryStore,
    undo: UndoNotifier,
    selection: Selection,
    callbacks: RouteCallbacks
) {
    CardList(items, R.string.empty_routes, { it.id }, ModeIcons.Loop) { route ->
        EntryCard(
            EntryContent(route.id, route.name, routeSubtitle(route), route.patrol.icon()) { callbacks.onLoad(route) },
            listOf(
                MenuAction(R.string.rename) { callbacks.onRename(route) },
                MenuAction(R.string.gpx_export) { callbacks.onExport(route) },
                MenuAction(R.string.delete, danger = true) {
                    store.deleteRoute(route.id)?.let { removed ->
                        undo.show(route.name) { store.restoreRoute(removed) }
                    }
                }
            ),
            selection
        )
    }
}

@Composable
internal fun RecentsList(
    items: List<RecentItem>,
    store: LibraryStore,
    undo: UndoNotifier,
    selection: Selection,
    callbacks: RecentCallbacks
) {
    CardList(items, R.string.empty_recents, { it.id }, Icons.Filled.History) { recent ->
        val title = recentTitle(recent)
        val icon = recent.patrol?.icon() ?: PlaceIcon
        EntryCard(
            EntryContent(recent.id, title, formatTime(recent.atMs), icon) { callbacks.onLoad(recent) },
            listOf(
                MenuAction(R.string.add_to_favorites) { callbacks.onPromote(recent) },
                MenuAction(R.string.delete, danger = true) {
                    store.deleteRecent(recent.id)?.let { removed ->
                        undo.show(title) { store.restoreRecent(removed) }
                    }
                }
            ),
            selection
        )
    }
}

@Composable
private fun recentTitle(recent: RecentItem): String = when (recent.patrol) {
    null -> formatPoint(recent.waypoints.first())
    PatrolMode.LOOP -> stringResource(R.string.recent_route_loop, recent.waypoints.size)
    PatrolMode.PING_PONG -> stringResource(R.string.recent_route_ping_pong, recent.waypoints.size)
}

/** 批次加入喜好時的自動名稱：單點「地點 MM/dd HH:mm」，路線「N 個點 · 循環 MM/dd HH:mm」。 */
internal fun promotedName(res: Resources, recent: RecentItem): String {
    val time = formatTime(recent.atMs)
    return when (recent.patrol) {
        null -> res.getString(R.string.promoted_place_name, time)
        PatrolMode.LOOP -> res.getString(R.string.recent_route_loop, recent.waypoints.size) + " " + time
        PatrolMode.PING_PONG -> res.getString(R.string.recent_route_ping_pong, recent.waypoints.size) + " " + time
    }
}

internal fun formatPoint(point: GeoPoint): String = "%.5f, %.5f".format(Locale.US, point.latitude, point.longitude)

internal fun formatTime(atMs: Long): String = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(atMs))

/** 清單；沒有項目時置中顯示 [emptyIcon]（有的話）與 [emptyRes] 的說明。 */
@Composable
internal fun <T> CardList(
    items: List<T>,
    emptyRes: Int,
    key: (T) -> Any,
    emptyIcon: ImageVector? = null,
    content: @Composable (T) -> Unit
) {
    if (items.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            emptyIcon?.let {
                Icon(
                    it,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(EMPTY_ICON_SIZE)
                )
            }
            Text(stringResource(emptyRes), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    LazyColumn(contentPadding = LIST_PADDING, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = key) { content(it) }
    }
}

/**
 * 一張清單卡片。平常點一下執行 [EntryContent.onClick]、長按開始多選；
 * 多選中點擊與長按都是切換選取，並以勾選圖示與底色標示，不顯示 ⋮ 選單。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EntryCard(content: EntryContent, actions: List<MenuAction>, selection: Selection) {
    val selecting = selection.active
    val selected = content.id in selection.ids
    val colors = if (selected) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    } else {
        CardDefaults.cardColors()
    }
    Card(
        colors = colors,
        modifier = Modifier.fillMaxWidth().clip(CardDefaults.shape).combinedClickable(
            onClick = { if (selecting) selection.onToggle(content.id) else content.onClick() },
            onLongClick = { if (selecting) selection.onToggle(content.id) else selection.onStart(content.id) }
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 多選中左側顯示勾選圈，平常顯示類型圖示。
            if (selecting) {
                Icon(
                    if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            } else {
                content.icon?.let { Icon(it, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            }
            Column(
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(content.title, style = MaterialTheme.typography.titleSmall)
                Text(content.subtitle, style = MaterialTheme.typography.bodySmall)
            }
            if (!selecting) EntryMenu(actions)
        }
    }
}

@Composable
private fun EntryMenu(actions: List<MenuAction>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = {
                        val color = if (action.danger) MaterialTheme.colorScheme.error else Color.Unspecified
                        Text(stringResource(action.labelRes), color = color)
                    },
                    onClick = {
                        open = false
                        action.onClick()
                    }
                )
            }
        }
    }
}
