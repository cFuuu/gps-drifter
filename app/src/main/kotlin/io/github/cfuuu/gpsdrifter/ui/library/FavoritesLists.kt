package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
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
import androidx.compose.ui.graphics.Color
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 清單上方已有數量列（ListHeader），頂端只留一點間距。
private val LIST_PADDING = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 16.dp)

@Composable
internal fun PlacesList(
    store: LibraryStore,
    undo: UndoNotifier,
    onLoad: (FavoritePlace) -> Unit,
    onRename: (FavoritePlace) -> Unit,
    onExport: (FavoritePlace) -> Unit
) {
    CardList(store.library.places, R.string.empty_places, { it.id }) { place ->
        EntryCard(
            title = place.name,
            subtitle = formatPoint(place.point),
            onClick = { onLoad(place) },
            actions = listOf(
                MenuAction(R.string.rename) { onRename(place) },
                MenuAction(R.string.gpx_export) { onExport(place) },
                MenuAction(R.string.delete, danger = true) {
                    store.deletePlace(place.id)?.let { removed ->
                        undo.show(place.name) { store.restorePlace(removed) }
                    }
                }
            )
        )
    }
}

@Composable
internal fun RoutesList(
    store: LibraryStore,
    undo: UndoNotifier,
    onLoad: (SavedRoute) -> Unit,
    onRename: (SavedRoute) -> Unit,
    onExport: (SavedRoute) -> Unit
) {
    CardList(store.library.routes, R.string.empty_routes, { it.id }) { route ->
        EntryCard(
            title = route.name,
            subtitle = stringResource(R.string.route_points, route.waypoints.size),
            onClick = { onLoad(route) },
            actions = listOf(
                MenuAction(R.string.rename) { onRename(route) },
                MenuAction(R.string.gpx_export) { onExport(route) },
                MenuAction(R.string.delete, danger = true) {
                    store.deleteRoute(route.id)?.let { removed ->
                        undo.show(route.name) { store.restoreRoute(removed) }
                    }
                }
            )
        )
    }
}

@Composable
internal fun RecentsList(
    store: LibraryStore,
    undo: UndoNotifier,
    onLoad: (RecentItem) -> Unit,
    onPromote: (RecentItem) -> Unit
) {
    CardList(store.library.recents, R.string.empty_recents, { it.id }) { recent ->
        val title = recentTitle(recent)
        EntryCard(
            title = title,
            subtitle = formatTime(recent.atMs),
            onClick = { onLoad(recent) },
            actions = listOf(
                MenuAction(R.string.add_to_favorites) { onPromote(recent) },
                MenuAction(R.string.delete, danger = true) {
                    store.deleteRecent(recent.id)?.let { removed ->
                        undo.show(title) { store.restoreRecent(removed) }
                    }
                }
            )
        )
    }
}

@Composable
private fun recentTitle(recent: RecentItem): String = when (recent.patrol) {
    null -> formatPoint(recent.waypoints.first())
    PatrolMode.LOOP -> stringResource(R.string.recent_route_loop, recent.waypoints.size)
    PatrolMode.PING_PONG -> stringResource(R.string.recent_route_ping_pong, recent.waypoints.size)
}

internal fun formatPoint(point: GeoPoint): String = "%.5f, %.5f".format(Locale.US, point.latitude, point.longitude)

private fun formatTime(atMs: Long): String = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(atMs))

@Composable
internal fun <T> CardList(items: List<T>, emptyRes: Int, key: (T) -> Any, content: @Composable (T) -> Unit) {
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(emptyRes), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    LazyColumn(contentPadding = LIST_PADDING, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = key) { content(it) }
    }
}

@Composable
internal fun EntryCard(title: String, subtitle: String, onClick: () -> Unit, actions: List<MenuAction>) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            EntryMenu(actions)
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
