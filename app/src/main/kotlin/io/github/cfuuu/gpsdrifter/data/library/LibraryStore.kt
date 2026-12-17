package io.github.cfuuu.gpsdrifter.data.library

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import java.io.File

/** Persists the [Library] as one JSON file in app-private storage (excluded from backups). */
class LibraryStore(context: Context) {
    private val file = File(context.filesDir, FILE_NAME)

    var library by mutableStateOf(load())
        private set

    fun addPlace(name: String, point: GeoPoint) = update {
        it.copy(places = it.places + FavoritePlace(it.nextId(), name.trim(), point))
    }

    fun addRoute(name: String, waypoints: List<GeoPoint>, patrol: PatrolMode) = update {
        it.copy(routes = it.routes + SavedRoute(it.nextId(), name.trim(), waypoints, patrol))
    }

    /** 記錄一筆最近使用；[patrol] 為 null 代表單一地點。 */
    fun addRecent(waypoints: List<GeoPoint>, patrol: PatrolMode?) = update {
        it.withRecent(waypoints, patrol, System.currentTimeMillis())
    }

    fun renamePlace(id: Long, name: String) = update { lib ->
        lib.copy(places = lib.places.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    fun renameRoute(id: Long, name: String) = update { lib ->
        lib.copy(routes = lib.routes.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    internal fun update(change: (Library) -> Library) {
        library = change(library)
        try {
            file.writeText(LibraryCodec.encode(library))
        } catch (_: java.io.IOException) {
            // Keep the in-memory copy; the next successful save will persist it.
        }
    }

    /** 重新讀檔：懸浮窗記錄蘑菇時由服務直接寫檔，App 回到前景時要讀回來。 */
    fun reload() {
        library = load()
    }

    private fun load(): Library = read(file)

    companion object {
        private const val FILE_NAME = "library.json"

        /** 不建立 Compose 狀態、直接讀出目前存的內容（給服務與廣播接收器使用）。 */
        fun read(context: Context): Library = read(File(context.filesDir, FILE_NAME))

        private fun read(file: File): Library = try {
            if (file.exists()) LibraryCodec.decode(file.readText()) else Library()
        } catch (_: java.io.IOException) {
            Library()
        }
    }
}
