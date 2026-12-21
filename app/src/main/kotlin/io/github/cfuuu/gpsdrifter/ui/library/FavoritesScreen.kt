package io.github.cfuuu.gpsdrifter.ui.library

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibrarySortStore
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.library.RecentItem
import io.github.cfuuu.gpsdrifter.data.library.SavedRoute
import io.github.cfuuu.gpsdrifter.data.library.addMushroom
import io.github.cfuuu.gpsdrifter.data.library.renameMushroom
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.NameDialog
import kotlinx.coroutines.launch

/** 讓 Snackbar 不被右下角 FAB 擋住的底部間距。 */
private val FAB_CLEARANCE = 88.dp

internal sealed interface Dialog {
    data class RenamePlace(val item: FavoritePlace) : Dialog
    data class RenameRoute(val item: SavedRoute) : Dialog
    data class Promote(val item: RecentItem) : Dialog
    data class RenameMushroom(val item: MushroomSpot) : Dialog
    data class MushroomTimer(val item: MushroomSpot) : Dialog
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
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    // 多選：長按卡片開始；切換分頁或按返回鍵就結束。
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(tab) { selected = emptySet() }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }
    val snackbar = remember { SnackbarHostState() }
    val sortStore = remember { LibrarySortStore(context) }
    val tools = PageTools(rememberUndoNotifier(snackbar), rememberGpxTransfer(store, snackbar), snackbar)
    val ctx = PageContext(
        loaders = PageLoaders(onLoadPlace, onLoadRoute, onLoadRecent),
        onDialog = { dialog = it },
        selection = Selection(
            selected,
            onToggle = { id -> selected = if (id in selected) selected - id else selected + id },
            onStart = { selected = setOf(it) }
        ),
        onSelectAll = { selected = it },
        onClearSelection = { selected = emptySet() },
        sorting = SortContext(sortStore, defaultPoint())
    )
    val showFab = hasFab(tab) && selected.isEmpty()

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                FavoritesTabs(tab) { scope.launch { pager.animateScrollToPage(it) } }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.Top,
                    userScrollEnabled = selected.isEmpty()
                ) { FavoritesPage(it, store, tools, ctx) }
            }
            if (showFab) {
                FloatingActionButton(
                    onClick = { adding = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_place)) }
            }
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (showFab) FAB_CLEARANCE else 0.dp)
            )
        }
    }

    when (val target = dialog) {
        null -> Unit
        is Dialog.MushroomTimer -> MushroomTimerDialog(store, target.item) { dialog = null }
        else -> FavoritesNameDialog(store, target) { dialog = null }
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

/** 顯示「已刪除」Snackbar；按下「復原」時呼叫 onUndo。 */
internal class UndoNotifier(private val res: Resources, private val post: (String, () -> Unit) -> Unit) {
    /** 刪除單一項目。 */
    fun show(name: String, onUndo: () -> Unit) = post(res.getString(R.string.deleted_item, name), onUndo)

    /** 其他可復原的動作，messageId 為帶一個項目名稱參數的字串。 */
    fun showMessage(@StringRes messageId: Int, name: String, onUndo: () -> Unit) =
        post(res.getString(messageId, name), onUndo)

    /** 一次刪除多筆。 */
    fun showCount(count: Int, onUndo: () -> Unit) =
        post(res.getQuantityString(R.plurals.deleted_count, count, count), onUndo)
}

@Composable
private fun rememberUndoNotifier(snackbar: SnackbarHostState): UndoNotifier {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    return remember(snackbar) {
        UndoNotifier(resources) { message, onUndo ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar(
                    message = message,
                    actionLabel = resources.getString(R.string.undo),
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) onUndo()
            }
        }
    }
}

/** 分頁只顯示名稱；各分頁的數量顯示在清單上方。 */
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

@Composable
private fun FavoritesNameDialog(store: LibraryStore, target: Dialog, onClose: () -> Unit) {
    val title = if (target is Dialog.Promote) R.string.add_to_favorites else R.string.rename
    val initial = when (target) {
        is Dialog.RenamePlace -> target.item.name
        is Dialog.RenameRoute -> target.item.name
        is Dialog.RenameMushroom -> target.item.name
        is Dialog.Promote -> ""
        is Dialog.MushroomTimer -> "" // 由 MushroomTimerDialog 處理，不會走到這裡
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
                is Dialog.MushroomTimer -> Unit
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
