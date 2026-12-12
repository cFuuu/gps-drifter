package io.github.cfuuu.gpsdrifter.data.search

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** 搜尋紀錄的純邏輯：去重、最新在前、最多保留 [MAX_ENTRIES] 筆。 */
object SearchHistoryLogic {
    const val MAX_ENTRIES = 10
    private const val SEPARATOR = '\n'

    /** 把 [query] 放到最前面；空白不記錄，重複的舊項目會被移除。 */
    fun add(history: List<String>, query: String): List<String> {
        val text = query.trim()
        if (text.isEmpty()) return history
        return (listOf(text) + history.filter { it != text }).take(MAX_ENTRIES)
    }

    fun remove(history: List<String>, query: String): List<String> = history.filter { it != query }

    fun encode(history: List<String>): String = history.joinToString(SEPARATOR.toString())

    fun decode(raw: String?): List<String> =
        raw.orEmpty().split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_ENTRIES)
}

/** 以 App 私有 SharedPreferences 保存搜尋紀錄。 */
class SearchHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("search_history", Context.MODE_PRIVATE)

    fun load(): List<String> = SearchHistoryLogic.decode(prefs.getString(KEY, null))

    fun save(history: List<String>) {
        prefs.edit { putString(KEY, SearchHistoryLogic.encode(history)) }
    }

    private companion object {
        const val KEY = "entries"
    }
}

/** 給 Compose 觀察的搜尋紀錄；尚未 [bind] 前為空，且不會寫入。 */
class SearchHistoryState {
    private var store: SearchHistoryStore? = null

    var entries by mutableStateOf<List<String>>(emptyList())
        private set

    /** 只會綁定第一次，之後重複呼叫無效。 */
    fun bind(newStore: SearchHistoryStore) {
        if (store != null) return
        store = newStore
        entries = newStore.load()
    }

    fun record(query: String) = update(SearchHistoryLogic.add(entries, query))

    fun remove(query: String) = update(SearchHistoryLogic.remove(entries, query))

    fun clear() = update(emptyList())

    private fun update(next: List<String>) {
        if (next == entries) return
        entries = next
        store?.save(next)
    }
}
