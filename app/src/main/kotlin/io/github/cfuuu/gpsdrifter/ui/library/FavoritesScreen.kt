package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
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
) {
    val library = store.library
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var renaming by remember { mutableStateOf<Renaming?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.favorite_places, library.places.size)) })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.saved_routes, library.routes.size)) })
                }
                if (tab == 0) {
                    if (library.places.isEmpty()) {
                        Empty(R.string.empty_places)
                    } else {
                        LazyColumn(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(library.places, key = { it.id }) { place ->
                                Entry(
                                    title = place.name,
                                    subtitle = "%.5f, %.5f".format(place.point.latitude, place.point.longitude),
                                    onLoad = { onLoadPlace(place) },
                                    onRename = { renaming = Renaming.Place(place) },
                                    onDelete = { store.deletePlace(place.id) },
                                )
                            }
                        }
                    }
                } else {
                    if (library.routes.isEmpty()) {
                        Empty(R.string.empty_routes)
                    } else {
                        LazyColumn(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(library.routes, key = { it.id }) { route ->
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
            if (tab == 0) {
                FloatingActionButton(
                    onClick = { adding = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_place)) }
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
    if (adding) {
        AddPlaceDialog(
            onConfirm = { name, point -> store.addPlace(name, point); adding = false },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun Empty(message: Int) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(message), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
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

/** Adds a place by typing its coordinates. */
@Composable
private fun AddPlaceDialog(onConfirm: (String, GeoPoint) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableStateOf("") }
    var lon by rememberSaveable { mutableStateOf("") }
    val point = GeoPoint.parseOrNull(lat, lon)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_place)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.name_prompt)) }, singleLine = true)
                OutlinedTextField(lat, { lat = it }, label = { Text(stringResource(R.string.latitude)) }, singleLine = true)
                OutlinedTextField(lon, { lon = it }, label = { Text(stringResource(R.string.longitude)) }, singleLine = true)
                if ((lat.isNotBlank() || lon.isNotBlank()) && point == null) {
                    Text(stringResource(R.string.error_invalid_coordinates), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && point != null, onClick = { onConfirm(name.trim(), point!!) }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
