package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.ui.NameDialog

private sealed interface Renaming {
    data class Place(val item: FavoritePlace) : Renaming
    data class Route(val item: SavedRoute) : Renaming
}

@Composable
fun FavoritesScreen(
    store: LibraryStore,
    onLoadPlace: (FavoritePlace) -> Unit,
    onLoadRoute: (SavedRoute) -> Unit,
    onBack: () -> Unit,
) {
    val library = store.library
    var renaming by remember { mutableStateOf<Renaming?>(null) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onBack) { Text(stringResource(R.string.map_back)) }
                Text(stringResource(R.string.favorites), style = MaterialTheme.typography.headlineSmall)
            }
            if (library.places.isEmpty() && library.routes.isEmpty()) {
                Text(stringResource(R.string.empty_library))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (library.places.isNotEmpty()) {
                    item { Text(stringResource(R.string.places), style = MaterialTheme.typography.titleMedium) }
                    items(library.places, key = { "p${it.id}" }) { place ->
                        Entry(
                            title = place.name,
                            subtitle = "%.5f, %.5f".format(place.point.latitude, place.point.longitude),
                            onLoad = { onLoadPlace(place) },
                            onRename = { renaming = Renaming.Place(place) },
                            onDelete = { store.deletePlace(place.id) },
                        )
                    }
                }
                if (library.routes.isNotEmpty()) {
                    item { Text(stringResource(R.string.routes), style = MaterialTheme.typography.titleMedium) }
                    items(library.routes, key = { "r${it.id}" }) { route ->
                        Entry(
                            title = route.name,
                            subtitle = stringResource(R.string.route_points, route.waypoints.size),
                            onLoad = { onLoadRoute(route) },
                            onRename = { renaming = Renaming.Route(route) },
                            onDelete = { store.deleteRoute(route.id) },
                        )
                    }
                }
            }
        }
    }

    renaming?.let { target ->
        NameDialog(
            title = stringResource(R.string.rename),
            initial = when (target) {
                is Renaming.Place -> target.item.name
                is Renaming.Route -> target.item.name
            },
            onConfirm = { name ->
                when (target) {
                    is Renaming.Place -> store.renamePlace(target.item.id, name)
                    is Renaming.Route -> store.renameRoute(target.item.id, name)
                }
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
}

@Composable
private fun Entry(title: String, subtitle: String, onLoad: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onLoad) { Text(stringResource(R.string.load)) }
                TextButton(onClick = onRename) { Text(stringResource(R.string.rename)) }
                TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
