package io.github.cfuuu.gpsdrifter.data.library

/** 從清單移除指定 id，回傳剩下的項目與被移除的項目（含原本位置，供復原）。 */
internal fun <T> List<T>.withoutIds(ids: Set<Long>, id: (T) -> Long): Pair<List<T>, List<Removed<T>>> {
    val removed = mapIndexedNotNull { index, item -> if (id(item) in ids) Removed(item, index) else null }
    return filterNot { id(it) in ids } to removed
}

/** 把一批被移除的項目依原本位置（由小到大）插回去。 */
internal fun <T> List<T>.withRestored(removed: List<Removed<T>>): List<T> {
    val list = toMutableList()
    removed.sortedBy { it.index }.forEach { list.add(it.index.coerceIn(0, list.size), it.item) }
    return list
}

/** 最近使用加入喜好：單點成為喜好地點、路線成為已存路線，名稱由 [namer] 產生。 */
fun Library.withPromotedRecents(items: List<RecentItem>, namer: (RecentItem) -> String): Library {
    var nextId = nextId()
    val newPlaces = mutableListOf<FavoritePlace>()
    val newRoutes = mutableListOf<SavedRoute>()
    items.forEach { recent ->
        val patrol = recent.patrol
        if (patrol == null) {
            newPlaces += FavoritePlace(nextId++, namer(recent), recent.waypoints.first())
        } else {
            newRoutes += SavedRoute(nextId++, namer(recent), recent.waypoints, patrol)
        }
    }
    return copy(places = places + newPlaces, routes = routes + newRoutes)
}

/** 蘑菇點複製成喜好地點（沿用名稱與座標）。 */
fun Library.withPlacesFromMushrooms(spots: List<MushroomSpot>): Library {
    var nextId = nextId()
    return copy(places = places + spots.map { FavoritePlace(nextId++, it.name, it.point) })
}

fun LibraryStore.promoteRecents(items: List<RecentItem>, namer: (RecentItem) -> String) =
    update { it.withPromotedRecents(items, namer) }

fun LibraryStore.addPlacesFromMushrooms(spots: List<MushroomSpot>) = update { it.withPlacesFromMushrooms(spots) }
