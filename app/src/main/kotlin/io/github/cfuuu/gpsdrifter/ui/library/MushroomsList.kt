package io.github.cfuuu.gpsdrifter.ui.library

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.MushroomCsv
import io.github.cfuuu.gpsdrifter.data.library.MushroomSpot
import io.github.cfuuu.gpsdrifter.data.library.deleteMushroom
import io.github.cfuuu.gpsdrifter.data.library.importMushrooms
import io.github.cfuuu.gpsdrifter.data.library.restoreMushroom
import io.github.cfuuu.gpsdrifter.data.library.setMushroomCleared
import io.github.cfuuu.gpsdrifter.service.MushroomAlarms
import io.github.cfuuu.gpsdrifter.simulation.Respawn
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val IMPORT_MIME_TYPES = arrayOf("text/*", "application/csv", "application/octet-stream")
private const val TICK_MS = 1_000L
private const val SECONDS_PER_MINUTE = 60
private const val MAX_IMPORT_CHARS = 1_000_000

/** 蘑菇點清單：點一下載入地圖；選單可標記已打（開始重生倒數）、重新命名、刪除。 */
@Composable
internal fun MushroomsList(
    store: LibraryStore,
    undo: UndoNotifier,
    onLoad: (FavoritePlace) -> Unit,
    onRename: (MushroomSpot) -> Unit
) {
    val context = LocalContext.current
    val respawnMs = remember { MushroomAlarms.respawnMs(context) }
    val spots = store.library.mushrooms
    // 有點在倒數時每秒更新一次時間。
    val now by produceState(System.currentTimeMillis(), spots) {
        while (true) {
            value = System.currentTimeMillis()
            if (spots.none { it.clearedAtMs != null }) break
            delay(TICK_MS)
        }
    }
    CardList(spots, R.string.empty_mushrooms, { it.id }) { spot ->
        val remaining = spot.clearedAtMs?.let { Respawn.remainingMs(it, respawnMs, now) } ?: 0L
        val status = if (remaining > 0) {
            stringResource(R.string.mushroom_respawn_in, formatCountdown(remaining))
        } else {
            stringResource(R.string.mushroom_ready)
        }
        EntryCard(
            title = spot.name,
            subtitle = "${formatPoint(spot.point)} · $status",
            onClick = { onLoad(FavoritePlace(spot.id, spot.name, spot.point)) },
            actions = listOfNotNull(
                MenuAction(R.string.mushroom_mark_cleared) {
                    val clearedAt = System.currentTimeMillis()
                    store.setMushroomCleared(spot.id, clearedAt)
                    MushroomAlarms.schedule(context, spot.copy(clearedAtMs = clearedAt))
                },
                if (remaining > 0) {
                    MenuAction(R.string.mushroom_unmark) {
                        store.setMushroomCleared(spot.id, null)
                        MushroomAlarms.cancel(context, spot.id)
                    }
                } else {
                    null
                },
                MenuAction(R.string.rename) { onRename(spot) },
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

private fun formatCountdown(ms: Long): String {
    val seconds = (ms + TICK_MS - 1) / TICK_MS
    return String.format(Locale.US, "%d:%02d", seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
}

/** 蘑菇分頁頂端的匯入列：選一個文字或 CSV 檔，一行一個點。 */
@Composable
internal fun MushroomImportBar(store: LibraryStore, snackbar: SnackbarHostState) {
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
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { launcher.launch(IMPORT_MIME_TYPES) }) {
            Text(stringResource(R.string.mushroom_import))
        }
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
