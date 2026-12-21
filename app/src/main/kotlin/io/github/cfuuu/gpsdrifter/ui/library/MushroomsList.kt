package io.github.cfuuu.gpsdrifter.ui.library

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibrarySort
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.MushroomCsv
import io.github.cfuuu.gpsdrifter.data.library.MushroomSort
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.library.RespawnClock
import io.github.cfuuu.gpsdrifter.data.library.deleteMushroom
import io.github.cfuuu.gpsdrifter.data.library.importMushrooms
import io.github.cfuuu.gpsdrifter.data.library.restoreMushroom
import io.github.cfuuu.gpsdrifter.data.library.setMushroomCleared
import io.github.cfuuu.gpsdrifter.service.MushroomAlarms
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.MushroomPhase
import io.github.cfuuu.gpsdrifter.simulation.MushroomTimeline
import io.github.cfuuu.gpsdrifter.ui.map.Formatting
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val IMPORT_MIME_TYPES = arrayOf("text/*", "application/csv", "application/octet-stream")
private const val TICK_MS = 1_000L
private const val MAX_IMPORT_CHARS = 1_000_000

/** 蘑菇清單的排序方式、卡片動作與名稱搜尋字（[query] 空白代表不過濾）。 */
internal class MushroomListConfig(
    val sort: MushroomSort,
    val center: GeoPoint?,
    val onLoad: (FavoritePlace) -> Unit,
    val onRename: (MushroomSpot) -> Unit,
    val onSetTimer: (MushroomSpot) -> Unit,
    val query: String? = null
)

/** 蘑菇點清單：點一下載入地圖；選單可標記已打（開始重生倒數）、重新命名、刪除。 */
@Composable
internal fun MushroomsList(store: LibraryStore, undo: UndoNotifier, selection: Selection, config: MushroomListConfig) {
    val context = LocalContext.current
    val respawnMs = remember { MushroomAlarms.respawnMs(context) }
    val all = store.library.mushrooms
    // 有點在倒數時每秒更新一次時間。
    val now by produceState(System.currentTimeMillis(), all) {
        while (true) {
            value = System.currentTimeMillis()
            if (all.none { it.clearedAtMs != null }) break
            delay(TICK_MS)
        }
    }
    val shown = all.matching(config.query) { it.name }
    val spots = LibrarySort.mushrooms(shown, config.sort, config.center, RespawnClock(respawnMs, now))
    CardList(spots, R.string.empty_mushrooms, { it.id }) { spot ->
        val phase = MushroomTimeline.phase(spot.clearedAtMs, respawnMs, now)
        val status = statusText(spot, phase, respawnMs, now)
        EntryCard(
            EntryContent(spot.id, spot.name, "${formatPoint(spot.point)} · $status") {
                config.onLoad(FavoritePlace(spot.id, spot.name, spot.point))
            },
            selection = selection,
            actions = listOfNotNull(
                MenuAction(R.string.mushroom_mark_cleared) {
                    applyCleared(context, store, spot.id, System.currentTimeMillis())
                    undo.showMessage(R.string.mushroom_marked, spot.name) {
                        applyCleared(context, store, spot.id, spot.clearedAtMs)
                    }
                },
                MenuAction(R.string.mushroom_set_timer) { config.onSetTimer(spot) },
                if (phase != MushroomPhase.READY) {
                    MenuAction(R.string.mushroom_unmark) {
                        applyCleared(context, store, spot.id, null)
                        undo.showMessage(R.string.mushroom_unmarked, spot.name) {
                            applyCleared(context, store, spot.id, spot.clearedAtMs)
                        }
                    }
                } else {
                    null
                },
                MenuAction(R.string.rename) { config.onRename(spot) },
                MenuAction(R.string.delete, danger = true) {
                    MushroomAlarms.cancel(context, spot.id)
                    store.deleteMushroom(spot.id)?.let { removed ->
                        undo.show(spot.name) {
                            store.restoreMushroom(removed)
                            MushroomAlarms.schedule(context, removed.item)
                        }
                    }
                }
            )
        )
    }
}

/** 把蘑菇點的標記時間改成 atMs（null 為取消標記）並同步鬧鐘與倒數通知；點已被刪除就不動。 */
private fun applyCleared(context: Context, store: LibraryStore, id: Long, atMs: Long?) {
    val spot = store.library.mushrooms.firstOrNull { it.id == id } ?: return
    store.setMushroomCleared(id, atMs)
    MushroomAlarms.cancel(context, id)
    if (atMs != null) MushroomAlarms.schedule(context, spot.copy(clearedAtMs = atMs))
}

/**
 * 卡片上的狀態：戰鬥中或等待重生時都顯示多久後重生；可打時若標記過，
 * 再顯示手機時間的重生時刻與已經過了多久（太久可能已被別人打掉）。
 */
@Composable
private fun statusText(spot: MushroomSpot, phase: MushroomPhase, respawnMs: Long, now: Long): String {
    val respawnAt = spot.clearedAtMs?.plus(respawnMs)
    val left = respawnAt?.let { formatCountdown(it - now) }.orEmpty()
    return when (phase) {
        MushroomPhase.BATTLE -> stringResource(R.string.mushroom_battle_left, left)
        MushroomPhase.RESPAWNING -> stringResource(R.string.mushroom_respawn_in, left)
        MushroomPhase.READY -> if (respawnAt == null) {
            stringResource(R.string.mushroom_ready)
        } else {
            val elapsed = Formatting.duration((now - respawnAt) / TICK_MS)
            stringResource(R.string.mushroom_ready_since, formatClock(respawnAt), elapsed)
        }
    }
}

/** 手機時間的時:分:秒；不是今天就在前面加上月/日。 */
private fun formatClock(atMs: Long): String {
    val pattern = if (DateUtils.isToday(atMs)) "HH:mm:ss" else "MM/dd HH:mm:ss"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(atMs))
}

/** 無條件進位到秒，超過一小時顯示 h:mm:ss。 */
internal fun formatCountdown(ms: Long): String = Formatting.duration((ms + TICK_MS - 1) / TICK_MS)

/** 蘑菇分頁的匯入按鈕：選一個文字或 CSV 檔，一行一個點。 */
@Composable
internal fun MushroomImportButton(store: LibraryStore, snackbar: SnackbarHostState) {
    val resolver = LocalContext.current.contentResolver
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val spots = MushroomCsv.parse(readText(resolver, uri))
                if (spots.isNotEmpty()) {
                    store.importMushrooms(spots) { res.getString(R.string.mushroom_default_name, it) }
                }
                snackbar.showSnackbar(res.getQuantityString(R.plurals.mushroom_imported, spots.size, spots.size))
            }
        }
    }
    TextButton(onClick = { launcher.launch(IMPORT_MIME_TYPES) }) {
        Text(stringResource(R.string.mushroom_import))
    }
}

private suspend fun readText(resolver: ContentResolver, uri: Uri): String = withContext(Dispatchers.IO) {
    try {
        resolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText().take(MAX_IMPORT_CHARS)
        }.orEmpty()
    } catch (_: IOException) {
        ""
    } catch (_: SecurityException) {
        ""
    }
}
