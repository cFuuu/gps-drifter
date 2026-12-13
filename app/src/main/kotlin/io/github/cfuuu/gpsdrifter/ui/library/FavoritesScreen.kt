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
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.library.RecentItem
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.data.library.addMushroom
import io.github.cfuuu.gpsdrifter.data.library.renameMushroom
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.NameDialog
import kotlinx.coroutines.launch

private const val TAB_PLACES = 0
private const val TAB_ROUTES = 1
private const val TAB_RECENTS = 2
private const val TAB_MUSHROOMS = 3

/** 讓 Snackbar 不被右下角 FAB 擋住的底部間距。 */
private val FAB_CLEARANCE = 88.dp

private sealed interface Dialog {
    data class RenamePlace(val item: FavoritePlace) : Dialog
    data class RenameRoute(val item: SavedRoute) : Dialog
    data class Promote(val item: RecentItem) : Dialog
    data class RenameMushroom(val item: MushroomSpot) : Dialog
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
                    TAB_RECENTS -> RecentsList(store, undo, onLoadRecent) { dialog = Dialog.Promote(it) }
                    else -> {
                        MushroomImportBar(store, snackbar)
                        MushroomsList(store, undo, onLoadPlace) { dialog = Dialog.RenameMushroom(it) }
                    }
                }
            }
            if (hasFab(tab)) {
                FloatingActionButton(
                    onClick = { adding = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_place)) }
            }
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = if (hasFab(tab)) FAB_CLEARANCE else 0.dp)
            )
        }
    }

    dialog?.let { target ->
        FavoritesNameDialog(store, target) { dialog = null }
    }
    if (adding) {
        AddPlaceDialog(
            defaultPoint = defaultPoint(),
            title = if (tab == TAB_MUSHROOMS) R.string.add_mushroom else R.string.add_place,
            onConfirm = { name, point ->
                if (tab == TAB_MUSHROOMS) store.addMushroom(name, point) else store.addPlace(name, point)
                adding = false
            },
            onDismiss = { adding = false }
        )
    }
}

/** 有新增按鈕的分頁：地點與蘑菇。 */
private fun hasFab(tab: Int) = tab == TAB_PLACES || tab == TAB_MUSHROOMS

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
        Tab(
            selected = tab == TAB_MUSHROOMS,
            onClick = { onSelect(TAB_MUSHROOMS) },
            text = { Text(stringResource(R.string.mushroom_tab, library.mushrooms.size)) }
        )
    }
}

@Composable
private fun FavoritesNameDialog(store: LibraryStore, target: Dialog, onClose: () -> Unit) {
    val title = if (target is Dialog.Promote) R.string.add_to_favorites else R.string.rename
    val initial = when (target) {
        is Dialog.RenamePlace -> target.item.name
        is Dialog.RenameRoute -> target.item.name
        is Dialog.RenameMushroom -> target.item.name
        is Dialog.Promote -> ""
    }
    NameDialog(
        title = stringResource(title),
        initial = initial,
        onConfirm = { name ->
            when (target) {
                is Dialog.RenamePlace -> store.renamePlace(target.item.id, name)
                is Dialog.RenameRoute -> store.renameRoute(target.item.id, name)
                is Dialog.RenameMushroom -> store.renameMushroom(target.item.id, name)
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
