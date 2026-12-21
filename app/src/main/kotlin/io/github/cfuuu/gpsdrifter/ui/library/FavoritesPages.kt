package io.github.cfuuu.gpsdrifter.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibrarySort
import io.github.cfuuu.gpsdrifter.data.library.LibrarySortStore
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.MushroomSort
import io.github.cfuuu.gpsdrifter.data.library.PlaceSort
import io.github.cfuuu.gpsdrifter.data.library.RecentItem
import io.github.cfuuu.gpsdrifter.data.library.RecentSort
import io.github.cfuuu.gpsdrifter.data.library.RouteSort
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.data.library.addPlacesFromMushrooms
import io.github.cfuuu.gpsdrifter.data.library.deleteMushrooms
import io.github.cfuuu.gpsdrifter.data.library.deletePlaces
import io.github.cfuuu.gpsdrifter.data.library.deleteRecents
import io.github.cfuuu.gpsdrifter.data.library.deleteRoutes
import io.github.cfuuu.gpsdrifter.data.library.promoteRecents
import io.github.cfuuu.gpsdrifter.data.library.restoreMushrooms
import io.github.cfuuu.gpsdrifter.data.library.restorePlaces
import io.github.cfuuu.gpsdrifter.data.library.restoreRecents
import io.github.cfuuu.gpsdrifter.data.library.restoreRoutes
import io.github.cfuuu.gpsdrifter.service.MushroomAlarms
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import kotlinx.coroutines.launch

internal const val TAB_PLACES = 0
internal const val TAB_ROUTES = 1
internal const val TAB_RECENTS = 2
internal const val TAB_MUSHROOMS = 3
internal const val TAB_COUNT = 4

// 各頁排序選單的文字，順序必須與對應 enum 的宣告順序一致。
private val PLACE_SORT_LABELS =
    listOf(R.string.sort_newest, R.string.sort_oldest, R.string.sort_name, R.string.sort_distance)
private val ROUTE_SORT_LABELS =
    listOf(R.string.sort_newest, R.string.sort_oldest, R.string.sort_name, R.string.sort_points)
private val RECENT_SORT_LABELS = listOf(R.string.sort_time_newest, R.string.sort_time_oldest)
private val MUSHROOM_SORT_LABELS =
    listOf(R.string.sort_ready, R.string.sort_name, R.string.sort_distance, R.string.sort_newest)

/** 每一頁共用的工具：刪除復原提示、GPX 匯入匯出、Snackbar。 */
internal class PageTools(val undo: UndoNotifier, val gpx: GpxTransfer, val snackbar: SnackbarHostState)

/** 點清單項目時載入到地圖。 */
internal class PageLoaders(
    val place: (FavoritePlace) -> Unit,
    val route: (SavedRoute) -> Unit,
    val recent: (RecentItem) -> Unit
)

/** 排序設定與距離排序用的地圖中心。 */
internal class SortContext(val store: LibrarySortStore, val center: GeoPoint?)

/** 各頁共用的狀態：載入、對話框、多選、排序。 */
internal class PageContext(
    val loaders: PageLoaders,
    val onDialog: (Dialog) -> Unit,
    val selection: Selection,
    val onSelectAll: (Set<Long>) -> Unit,
    val onClearSelection: () -> Unit,
    val sorting: SortContext
)

/** 排序選單：可選的文字與目前選中的位置。 */
private class SortChoice(val labels: List<Int>, val selected: Int, val onSelect: (Int) -> Unit)

/** 多選時可用的批次動作；[promoteLabel] 為 null 代表這頁沒有「加入喜好」。 */
private class BatchActions(
    val onDelete: (Set<Long>) -> Unit,
    val promoteLabel: Int? = null,
    val onPromote: (Set<Long>) -> Unit = {}
)

/** 清單上方一列的內容：數量、這頁顯示中的 id（全選用）、排序、批次動作、名稱搜尋、右側額外按鈕。 */
private class HeaderSpec(
    val countRes: Int,
    val ids: List<Long>,
    val sort: SortChoice,
    val batch: BatchActions,
    val search: SearchBox? = null,
    val action: (@Composable () -> Unit)? = null
)

/** 依分頁顯示對應的內容。 */
@Composable
internal fun FavoritesPage(page: Int, store: LibraryStore, tools: PageTools, ctx: PageContext) {
    Column(modifier = Modifier.fillMaxSize()) {
        when (page) {
            TAB_PLACES -> PlacesPage(store, tools, ctx)
            TAB_ROUTES -> RoutesPage(store, tools, ctx)
            TAB_RECENTS -> RecentsPage(store, tools, ctx)
            else -> MushroomsPage(store, tools, ctx)
        }
    }
}

@Composable
private fun PlacesPage(store: LibraryStore, tools: PageTools, ctx: PageContext) {
    val sorts = ctx.sorting.store
    var query by rememberQuery()
    val all = LibrarySort.places(store.library.places, sorts.places, ctx.sorting.center)
    val items = all.matching(query) { it.name }
    PageHeader(
        HeaderSpec(
            R.plurals.count_places,
            items.map { it.id },
            SortChoice(PLACE_SORT_LABELS, sorts.places.ordinal) { sorts.places = PlaceSort.entries[it] },
            BatchActions(onDelete = { ids ->
                val removed = store.deletePlaces(ids)
                tools.undo.showCount(removed.size) { store.restorePlaces(removed) }
            }),
            SearchBox(query, all.size) { query = it }
        ),
        ctx
    )
    val callbacks = PlaceCallbacks(
        ctx.loaders.place,
        { ctx.onDialog(Dialog.RenamePlace(it)) },
        tools.gpx.exportPlace,
        ctx.sorting.center
    )
    FilteredList(items.isEmpty(), query) { PlacesList(items, store, tools.undo, ctx.selection, callbacks) }
}

@Composable
private fun RoutesPage(store: LibraryStore, tools: PageTools, ctx: PageContext) {
    val sorts = ctx.sorting.store
    var query by rememberQuery()
    val all = LibrarySort.routes(store.library.routes, sorts.routes)
    val items = all.matching(query) { it.name }
    PageHeader(
        HeaderSpec(
            R.plurals.count_routes,
            items.map { it.id },
            SortChoice(ROUTE_SORT_LABELS, sorts.routes.ordinal) { sorts.routes = RouteSort.entries[it] },
            BatchActions(onDelete = { ids ->
                val removed = store.deleteRoutes(ids)
                tools.undo.showCount(removed.size) { store.restoreRoutes(removed) }
            }),
            SearchBox(query, all.size) { query = it }
        ) { TextButton(onClick = tools.gpx.importGpx) { Text(stringResource(R.string.gpx_import)) } },
        ctx
    )
    val callbacks = RouteCallbacks(ctx.loaders.route, { ctx.onDialog(Dialog.RenameRoute(it)) }, tools.gpx.exportRoute)
    FilteredList(items.isEmpty(), query) { RoutesList(items, store, tools.undo, ctx.selection, callbacks) }
}

@Composable
private fun RecentsPage(store: LibraryStore, tools: PageTools, ctx: PageContext) {
    val sorts = ctx.sorting.store
    val items = LibrarySort.recents(store.library.recents, sorts.recents)
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    PageHeader(
        HeaderSpec(
            R.plurals.count_recents,
            items.map { it.id },
            SortChoice(RECENT_SORT_LABELS, sorts.recents.ordinal) { sorts.recents = RecentSort.entries[it] },
            BatchActions(
                onDelete = { ids ->
                    val removed = store.deleteRecents(ids)
                    tools.undo.showCount(removed.size) { store.restoreRecents(removed) }
                },
                promoteLabel = R.string.add_to_favorites,
                onPromote = { ids ->
                    val chosen = items.filter { it.id in ids }
                    store.promoteRecents(chosen) { promotedName(res, it) }
                    val message = res.getQuantityString(R.plurals.promoted_count, chosen.size, chosen.size)
                    scope.launch { tools.snackbar.showSnackbar(message) }
                }
            )
        ),
        ctx
    )
    val callbacks = RecentCallbacks(ctx.loaders.recent) { ctx.onDialog(Dialog.Promote(it)) }
    RecentsList(items, store, tools.undo, ctx.selection, callbacks)
}

@Composable
private fun MushroomsPage(store: LibraryStore, tools: PageTools, ctx: PageContext) {
    val sorts = ctx.sorting.store
    val context = LocalContext.current
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    var query by rememberQuery()
    val all = store.library.mushrooms
    val spots = all.matching(query) { it.name }
    PageHeader(
        HeaderSpec(
            R.plurals.count_mushrooms,
            spots.map { it.id },
            SortChoice(MUSHROOM_SORT_LABELS, sorts.mushrooms.ordinal) { sorts.mushrooms = MushroomSort.entries[it] },
            BatchActions(
                onDelete = { ids ->
                    // 刪除時取消重生鬧鐘，復原時重新排定。
                    val removed = store.deleteMushrooms(ids)
                    removed.forEach { MushroomAlarms.cancel(context, it.item.id) }
                    tools.undo.showCount(removed.size) {
                        store.restoreMushrooms(removed)
                        removed.forEach { MushroomAlarms.schedule(context, it.item) }
                    }
                },
                promoteLabel = R.string.add_to_places,
                onPromote = { ids ->
                    val chosen = spots.filter { it.id in ids }
                    store.addPlacesFromMushrooms(chosen)
                    val message = res.getQuantityString(R.plurals.added_places_count, chosen.size, chosen.size)
                    scope.launch { tools.snackbar.showSnackbar(message) }
                }
            ),
            SearchBox(query, all.size) { query = it }
        ) { MushroomImportButton(store, tools.snackbar) },
        ctx
    )
    val config = MushroomListConfig(
        sorts.mushrooms,
        ctx.sorting.center,
        ctx.loaders.place,
        onRename = { ctx.onDialog(Dialog.RenameMushroom(it)) },
        onSetTimer = { ctx.onDialog(Dialog.MushroomTimer(it)) },
        query = query
    )
    FilteredList(spots.isEmpty(), query) { MushroomsList(store, tools.undo, ctx.selection, config) }
}

/** 多選中顯示選取列，否則顯示數量列。 */
@Composable
private fun PageHeader(spec: HeaderSpec, ctx: PageContext) {
    if (ctx.selection.active) SelectionBar(spec, ctx) else CountBar(spec)
}

/**
 * 清單上方的一列：左邊小字顯示數量（清單為空時不顯示），右邊放搜尋、這頁的動作按鈕與排序；
 * 搜尋開啟時下方多一列輸入框。
 */
@Composable
private fun CountBar(spec: HeaderSpec) {
    val count = spec.ids.size
    val search = spec.search
    val searching = search?.query != null
    if (count == 0 && spec.action == null && !searching) return
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (count > 0) pluralStringResource(spec.countRes, count, count) else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (search != null && !searching && search.total >= SEARCH_MIN_ITEMS) {
            IconButton(onClick = { search.onChange("") }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_names))
            }
        }
        spec.action?.invoke()
        if (count > 1) SortMenu(spec.sort)
    }
    if (search != null && searching) SearchField(search)
}

/** 多選時的選取列：取消、已選數量、全選、（部分頁面）加入喜好、刪除。 */
@Composable
private fun SelectionBar(spec: HeaderSpec, ctx: PageContext) {
    val ids = ctx.selection.ids.intersect(spec.ids.toSet())
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = ctx.onClearSelection) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel_selection))
        }
        Text(
            pluralStringResource(R.plurals.selected_count, ids.size, ids.size),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { ctx.onSelectAll(spec.ids.toSet()) }) { Text(stringResource(R.string.select_all)) }
        spec.batch.promoteLabel?.let { label ->
            IconButton(onClick = {
                spec.batch.onPromote(ids)
                ctx.onClearSelection()
            }) { Icon(Icons.Filled.BookmarkAdd, contentDescription = stringResource(label)) }
        }
        IconButton(onClick = {
            spec.batch.onDelete(ids)
            ctx.onClearSelection()
        }) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.delete),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

/** 排序按鈕與選單，目前的排序依據打勾。 */
@Composable
private fun SortMenu(sort: SortChoice) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.sort))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sort.labels.forEachIndexed { index, label ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    trailingIcon = { if (index == sort.selected) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = {
                        open = false
                        sort.onSelect(index)
                    }
                )
            }
        }
    }
}
