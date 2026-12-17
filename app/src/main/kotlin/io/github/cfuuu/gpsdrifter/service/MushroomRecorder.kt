package io.github.cfuuu.gpsdrifter.service

import android.content.Context
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.addMushroom
import io.github.cfuuu.gpsdrifter.data.library.setMushroomCleared
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.MushroomScreen
import io.github.cfuuu.gpsdrifter.simulation.PlaceNames
import io.github.cfuuu.gpsdrifter.ui.library.formatCountdown
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 記錄一次辨識的結果。 */
internal sealed interface RecordOutcome {
    /** 寫入了既有的蘑菇點 [name]，還有 [left] 重生；[read] 是截圖上讀到的名稱，和 [name] 不同時要讓使用者看到。 */
    data class Recorded(val name: String, val left: String, val read: String?) : RecordOutcome

    /** 沒有名稱相符的點，等使用者決定要不要用 [name] 新增。 */
    data class Unknown(val name: String, val left: String, val battleEndMs: Long) : RecordOutcome

    /** 新增了蘑菇點 [name] 並記錄。 */
    data class Added(val name: String) : RecordOutcome
}

/**
 * 把辨識到的戰鬥剩餘時間寫進蘑菇點並排定倒數。讀寫檔案在背景執行緒，
 * 結果（[RecordOutcome]）與 [onChanged] 都回到主執行緒。
 */
internal class MushroomRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onChanged: () -> Unit
) {
    /** 地點名稱比對到既有蘑菇點就直接記錄，否則回傳 [RecordOutcome.Unknown]。 */
    fun record(screen: MushroomScreen, battleEndMs: Long, done: (RecordOutcome) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val store = LibraryStore(context)
            val spots = store.library.mushrooms
            val id = screen.place?.let { PlaceNames.match(it, spots.associate { spot -> spot.id to spot.name }) }
            val left = formatCountdown(battleEndMs + MushroomAlarms.respawnMs(context) - System.currentTimeMillis())
            val matched = spots.firstOrNull { it.id == id }
            val outcome = if (matched != null) {
                save(store, matched.id, battleEndMs)
                RecordOutcome.Recorded(matched.name, left, screen.place)
            } else {
                val fallback = context.getString(R.string.mushroom_default_name, spots.size + 1)
                RecordOutcome.Unknown(screen.place ?: screen.kind ?: fallback, left, battleEndMs)
            }
            withContext(Dispatchers.Main) { done(outcome) }
        }
    }

    /** 在 [position] 新增蘑菇點 [name] 並記錄。 */
    fun add(name: String, battleEndMs: Long, position: GeoPoint, done: (RecordOutcome) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val store = LibraryStore(context)
            store.addMushroom(name, position)
            store.library.mushrooms.lastOrNull()?.let { save(store, it.id, battleEndMs) }
            withContext(Dispatchers.Main) { done(RecordOutcome.Added(name)) }
        }
    }

    // 寫入戰鬥結束時刻並排定倒數；在背景執行緒呼叫。
    private suspend fun save(store: LibraryStore, id: Long, battleEndMs: Long) {
        store.setMushroomCleared(id, battleEndMs)
        store.library.mushrooms.firstOrNull { it.id == id }?.let { MushroomAlarms.schedule(context, it) }
        withContext(Dispatchers.Main) { onChanged() }
    }
}
