package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.RecentItem
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.NameDialog
import kotlinx.coroutines.launch

private const val TAB_PLACES = 0
private const val TAB_ROUTES = 1
private const val TAB_RECENTS = 2

/** 讓 Snackbar 不被右下角 FAB 擋住的底部間距。 */
private val FAB_CLEARANCE = 88.dp

private sealed interface Dialog {
    data class RenamePlace(val item: FavoritePlace) : Dialog
    data class RenameRoute(val item: SavedRoute) : Dialog
    data class Promote(val item: RecentItem) : Dialog
}

internal class MenuAction(val labelRes: Int, val danger: Boolean = false, val onClick: () -> Unit)

@Composable
fun FavoritesScreen(
    store: LibraryStore,
    defaultPoint: () -> GeoPoint?,
    onLoadPlace: (FavoritePlace) -> Unit,
    onLoadRoute: (SavedRoute) -> Unit,
    onLoadRecent: (RecentItem) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(TAB_PLACES) }
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val undo = rememberUndoNotifier(snackbar)
    val gpx = rememberGpxTransfer(store, snackbar)

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                FavoritesTabs(store, tab) { tab = it }
                when (tab) {
                    TAB_PLACES -> PlacesList(
                        store,
                        undo,
                        onLoadPlace,
                        { dialog = Dialog.RenamePlace(it) },
                        gpx.exportPlace
                    )
                    TAB_ROUTES -> {
                        GpxImportBar(gpx.importGpx)
                        RoutesList(store, undo, onLoadRoute, { dialog = Dialog.RenameRoute(it) }, gpx.exportRoute)
                    }
                    else -> RecentsList(store, undo, onLoadRecent) { dialog = Dialog.Promote(it) }
                }
            }
            if (tab == TAB_PLACES) {
                FloatingActionButton(
                    onClick = { adding = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_place)) }
            }
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = if (tab == TAB_PLACES) FAB_CLEARANCE else 0.dp)
            )
        }
    }

    dialog?.let { target ->
        FavoritesNameDialog(store, target) { dialog = null }
    }
    if (adding) {
        AddPlaceDialog(
            defaultPoint = defaultPoint(),
            onConfirm = { name, point ->
                store.addPlace(name, point)
                adding = false
            },
            onDismiss = { adding = false }
        )
    }
}

/** 顯示「已刪除」Snackbar；按下「復原」時呼叫 [onUndo]。 */
internal fun interface UndoNotifier {
    fun show(name: String, onUndo: () -> Unit)
}

@Composable
private fun rememberUndoNotifier(snackbar: SnackbarHostState): UndoNotifier {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    return remember(snackbar) {
        UndoNotifier { name, onUndo ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar(
                    message = resources.getString(R.string.deleted_item, name),
                    actionLabel = resources.getString(R.string.undo),
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) onUndo()
            }
        }
    }
}

@Composable
private fun FavoritesTabs(store: LibraryStore, tab: Int, onSelect: (Int) -> Unit) {
    val library = store.library
    PrimaryTabRow(selectedTabIndex = tab) {
        Tab(
            selected = tab == TAB_PLACES,
            onClick = { onSelect(TAB_PLACES) },
            text = { Text(stringResource(R.string.favorite_places, library.places.size)) }
        )
        Tab(
            selected = tab == TAB_ROUTES,
            onClick = { onSelect(TAB_ROUTES) },
            text = { Text(stringResource(R.string.saved_routes, library.routes.size)) }
        )
        Tab(
            selected = tab == TAB_RECENTS,
            onClick = { onSelect(TAB_RECENTS) },
            text = { Text(stringResource(R.string.recent_items, library.recents.size)) }
        )
    }
}

@Composable
private fun FavoritesNameDialog(store: LibraryStore, target: Dialog, onClose: () -> Unit) {
    val title = if (target is Dialog.Promote) R.string.add_to_favorites else R.string.rename
    val initial = when (target) {
        is Dialog.RenamePlace -> target.item.name
        is Dialog.RenameRoute -> target.item.name
        is Dialog.Promote -> ""
    }
    NameDialog(
        title = stringResource(title),
        initial = initial,
        onConfirm = { name ->
            when (target) {
                is Dialog.RenamePlace -> store.renamePlace(target.item.id, name)
                is Dialog.RenameRoute -> store.renameRoute(target.item.id, name)
                is Dialog.Promote -> promote(store, target.item, name)
            }
            onClose()
        },
        onDismiss = onClose
    )
}

/** 把最近使用項目存成喜好地點或已存路線。 */
private fun promote(store: LibraryStore, item: RecentItem, name: String) {
    val patrol = item.patrol
    if (patrol == null) store.addPlace(name, item.waypoints.first()) else store.addRoute(name, item.waypoints, patrol)
}
