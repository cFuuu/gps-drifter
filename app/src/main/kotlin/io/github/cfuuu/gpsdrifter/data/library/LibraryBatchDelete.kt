package io.github.cfuuu.gpsdrifter.data.library

// 各清單的批次刪除與一次復原（復原時依原本位置插回）。

fun LibraryStore.deletePlaces(ids: Set<Long>): List<Removed<FavoritePlace>> {
    val (kept, removed) = library.places.withoutIds(ids) { it.id }
    update { it.copy(places = kept) }
    return removed
}

fun LibraryStore.restorePlaces(removed: List<Removed<FavoritePlace>>) =
    update { it.copy(places = it.places.withRestored(removed)) }

fun LibraryStore.deleteRoutes(ids: Set<Long>): List<Removed<SavedRoute>> {
    val (kept, removed) = library.routes.withoutIds(ids) { it.id }
    update { it.copy(routes = kept) }
    return removed
}

fun LibraryStore.restoreRoutes(removed: List<Removed<SavedRoute>>) =
    update { it.copy(routes = it.routes.withRestored(removed)) }

fun LibraryStore.deleteRecents(ids: Set<Long>): List<Removed<RecentItem>> {
    val (kept, removed) = library.recents.withoutIds(ids) { it.id }
    update { it.copy(recents = kept) }
    return removed
}

fun LibraryStore.restoreRecents(removed: List<Removed<RecentItem>>) =
    update { it.copy(recents = it.recents.withRestored(removed)) }

fun LibraryStore.deleteMushrooms(ids: Set<Long>): List<Removed<MushroomSpot>> {
    val (kept, removed) = library.mushrooms.withoutIds(ids) { it.id }
    update { it.copy(mushrooms = kept) }
    return removed
}

fun LibraryStore.restoreMushrooms(removed: List<Removed<MushroomSpot>>) =
    update { it.copy(mushrooms = it.mushrooms.withRestored(removed)) }
