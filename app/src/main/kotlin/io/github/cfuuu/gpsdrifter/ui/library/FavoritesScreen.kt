package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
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
private const val TAB_COUNT = 4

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
    // 分頁狀態由 pager 保存（可左右滑動），分段按鈕與滑動同步。
    val pager = rememberPagerState(initialPage = TAB_PLACES) { TAB_COUNT }
    val tab = pager.currentPage
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val tools = PageTools(rememberUndoNotifier(snackbar), rememberGpxTransfer(store, snackbar), snackbar)
    val loaders = PageLoaders(onLoadPlace, onLoadRoute, onLoadRecent)

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                FavoritesTabs(tab) { scope.launch { pager.animateScrollToPage(it) } }
                HorizontalPager(state = pager, modifier = Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                    FavoritesPage(it, store, tools, loaders) { target -> dialog = target }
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
    if (adding) AddEntryDialog(store, tab, defaultPoint()) { adding = false }
}

/** 右下角新增按鈕的對話框：地點分頁新增地點，蘑菇分頁新增蘑菇點。 */
@Composable
private fun AddEntryDialog(store: LibraryStore, tab: Int, defaultPoint: GeoPoint?, onClose: () -> Unit) {
    val mushroom = tab == TAB_MUSHROOMS
    AddPlaceDialog(
        defaultPoint = defaultPoint,
        title = if (mushroom) R.string.add_mushroom else R.string.add_place,
        onConfirm = { name, point ->
            if (mushroom) store.addMushroom(name, point) else store.addPlace(name, point)
            onClose()
        },
        onDismiss = onClose
    )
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

/** 分頁只顯示名稱；各分頁的數量顯示在清單上方的 [ListHeader]。 */
@Composable
private fun FavoritesTabs(tab: Int, onSelect: (Int) -> Unit) {
    val labels = listOf(R.string.favorite_places, R.string.saved_routes, R.string.recent_items, R.string.mushroom_tab)
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = tab == index,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                // 不顯示選取時的打勾，四個短標籤才放得下且不會跳動。
                icon = {},
                label = { Text(stringResource(label), maxLines = 1) }
            )
        }
    }
}

/** 每一頁共用的工具：刪除復原提示、GPX 匯入匯出、Snackbar。 */
private class PageTools(val undo: UndoNotifier, val gpx: GpxTransfer, val snackbar: SnackbarHostState)

/** 點清單項目時載入到地圖。 */
private class PageLoaders(
    val place: (FavoritePlace) -> Unit,
    val route: (SavedRoute) -> Unit,
    val recent: (RecentItem) -> Unit
)

/** 一個分頁的內容：上方數量列（含匯入按鈕）與清單。 */
@Composable
private fun FavoritesPage(
    page: Int,
    store: LibraryStore,
    tools: PageTools,
    loaders: PageLoaders,
    onDialog: (Dialog) -> Unit
) {
    val library = store.library
    val (undo, gpx) = tools.undo to tools.gpx
    Column(modifier = Modifier.fillMaxSize()) {
        when (page) {
            TAB_PLACES -> {
                ListHeader(R.plurals.count_places, library.places.size)
                PlacesList(store, undo, loaders.place, { onDialog(Dialog.RenamePlace(it)) }, gpx.exportPlace)
            }
            TAB_ROUTES -> {
                ListHeader(R.plurals.count_routes, library.routes.size) {
                    TextButton(onClick = gpx.importGpx) { Text(stringResource(R.string.gpx_import)) }
                }
                RoutesList(store, undo, loaders.route, { onDialog(Dialog.RenameRoute(it)) }, gpx.exportRoute)
            }
            TAB_RECENTS -> {
                ListHeader(R.plurals.count_recents, library.recents.size)
                RecentsList(store, undo, loaders.recent) { onDialog(Dialog.Promote(it)) }
            }
            else -> {
                ListHeader(R.plurals.count_mushrooms, library.mushrooms.size) {
                    MushroomImportButton(store, tools.snackbar)
                }
                MushroomsList(store, undo, loaders.place) { onDialog(Dialog.RenameMushroom(it)) }
            }
        }
    }
}

/** 清單上方的一列：左邊小字顯示數量（清單為空時不顯示），右邊放這個分頁的動作按鈕。 */
@Composable
private fun ListHeader(countRes: Int, count: Int, action: (@Composable () -> Unit)? = null) {
    if (count == 0 && action == null) return
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (count > 0) pluralStringResource(countRes, count, count) else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        action?.invoke()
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
