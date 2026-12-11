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
    private val file = File(context.filesDir, "library.json")

    var library by mutableStateOf(load())
        private set

    fun addPlace(name: String, point: GeoPoint) = update {
        it.copy(places = it.places + FavoritePlace(it.nextId(), name.trim(), point))
    }

    fun addRoute(name: String, waypoints: List<GeoPoint>, patrol: PatrolMode) = update {
        it.copy(routes = it.routes + SavedRoute(it.nextId(), name.trim(), waypoints, patrol))
    }

    fun renamePlace(id: Long, name: String) = update { lib ->
        lib.copy(places = lib.places.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    fun renameRoute(id: Long, name: String) = update { lib ->
        lib.copy(routes = lib.routes.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    fun deletePlace(id: Long) = update { lib -> lib.copy(places = lib.places.filterNot { it.id == id }) }

    fun deleteRoute(id: Long) = update { lib -> lib.copy(routes = lib.routes.filterNot { it.id == id }) }

    private fun update(change: (Library) -> Library) {
        library = change(library)
        try {
            file.writeText(LibraryCodec.encode(library))
        } catch (_: java.io.IOException) {
            // Keep the in-memory copy; the next successful save will persist it.
        }
    }

    private fun load(): Library = try {
        if (file.exists()) LibraryCodec.decode(file.readText()) else Library()
    } catch (_: java.io.IOException) {
        Library()
    }
}
