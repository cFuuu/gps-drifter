package io.github.cfuuu.gpsdrifter.data.library

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** 記住喜好點各頁上次選的排序依據，可在 Compose 中觀察。 */
class LibrarySortStore(context: Context) {
    private val prefs = context.getSharedPreferences("library_sort", Context.MODE_PRIVATE)

    private var placesState by mutableStateOf(read(KEY_PLACES, PlaceSort.NEWEST))
    var places: PlaceSort
        get() = placesState
        set(value) {
            placesState = value
            save(KEY_PLACES, value)
        }

    private var routesState by mutableStateOf(read(KEY_ROUTES, RouteSort.NEWEST))
    var routes: RouteSort
        get() = routesState
        set(value) {
            routesState = value
            save(KEY_ROUTES, value)
        }

    private var recentsState by mutableStateOf(read(KEY_RECENTS, RecentSort.NEWEST))
    var recents: RecentSort
        get() = recentsState
        set(value) {
            recentsState = value
            save(KEY_RECENTS, value)
        }

    private var mushroomsState by mutableStateOf(read(KEY_MUSHROOMS, MushroomSort.READY))
    var mushrooms: MushroomSort
        get() = mushroomsState
        set(value) {
            mushroomsState = value
            save(KEY_MUSHROOMS, value)
        }

    private fun save(key: String, value: Enum<*>) = prefs.edit { putString(key, value.name) }

    private inline fun <reified E : Enum<E>> read(key: String, default: E): E =
        prefs.getString(key, null)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    private companion object {
        const val KEY_PLACES = "places"
        const val KEY_ROUTES = "routes"
        const val KEY_RECENTS = "recents"
        const val KEY_MUSHROOMS = "mushrooms"
    }
}
