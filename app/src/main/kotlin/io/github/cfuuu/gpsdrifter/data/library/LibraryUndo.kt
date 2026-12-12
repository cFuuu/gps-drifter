package io.github.cfuuu.gpsdrifter.data.library

private fun <T> List<T>.insertAt(index: Int, item: T): List<T> =
    toMutableList().also { it.add(index.coerceIn(0, it.size), item) }

/** 刪除地點並回傳被刪項目與位置；找不到則回傳 null。 */
fun LibraryStore.deletePlace(id: Long): Removed<FavoritePlace>? {
    val index = library.places.indexOfFirst { it.id == id }
    if (index < 0) return null
    val item = library.places[index]
    update { lib -> lib.copy(places = lib.places.filterNot { it.id == id }) }
    return Removed(item, index)
}

fun LibraryStore.deleteRoute(id: Long): Removed<SavedRoute>? {
    val index = library.routes.indexOfFirst { it.id == id }
    if (index < 0) return null
    val item = library.routes[index]
    update { lib -> lib.copy(routes = lib.routes.filterNot { it.id == id }) }
    return Removed(item, index)
}

fun LibraryStore.deleteRecent(id: Long): Removed<RecentItem>? {
    val index = library.recents.indexOfFirst { it.id == id }
    if (index < 0) return null
    val item = library.recents[index]
    update { lib -> lib.copy(recents = lib.recents.filterNot { it.id == id }) }
    return Removed(item, index)
}

fun LibraryStore.restorePlace(removed: Removed<FavoritePlace>) =
    update { it.copy(places = it.places.insertAt(removed.index, removed.item)) }

fun LibraryStore.restoreRoute(removed: Removed<SavedRoute>) =
    update { it.copy(routes = it.routes.insertAt(removed.index, removed.item)) }

fun LibraryStore.restoreRecent(removed: Removed<RecentItem>) =
    update { it.copy(recents = it.recents.insertAt(removed.index, removed.item)) }
