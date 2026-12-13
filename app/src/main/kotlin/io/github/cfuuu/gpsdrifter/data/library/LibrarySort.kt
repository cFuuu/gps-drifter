package io.github.cfuuu.gpsdrifter.data.library

import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.Respawn
import java.text.Collator

/** 地點頁的排序依據；第一個是預設。新增順序以 id 判斷（id 遞增產生）。 */
enum class PlaceSort { NEWEST, OLDEST, NAME, DISTANCE }

/** 路線頁的排序依據；第一個是預設。 */
enum class RouteSort { NEWEST, OLDEST, NAME, POINTS }

/** 最近頁的排序依據；第一個是預設。 */
enum class RecentSort { NEWEST, OLDEST }

/** 蘑菇頁的排序依據；第一個是預設。 */
enum class MushroomSort { READY, NAME, DISTANCE, NEWEST }

/** 各頁的顯示排序（只改顯示順序，不改存檔裡的順序）。距離以 [GeoPoint]（地圖中心）計算，沒有時退回新增順序。 */
object LibrarySort {
    private val collator: Collator = Collator.getInstance()

    private fun <T> byName(name: (T) -> String) = Comparator<T> { a, b -> collator.compare(name(a), name(b)) }

    fun places(items: List<FavoritePlace>, sort: PlaceSort, from: GeoPoint?): List<FavoritePlace> = when (sort) {
        PlaceSort.NEWEST -> items.sortedByDescending { it.id }
        PlaceSort.OLDEST -> items.sortedBy { it.id }
        PlaceSort.NAME -> items.sortedWith(byName { it.name })
        PlaceSort.DISTANCE ->
            from?.let { center -> items.sortedBy { GeoMath.distanceMeters(center, it.point) } }
                ?: items.sortedByDescending { it.id }
    }

    fun routes(items: List<SavedRoute>, sort: RouteSort): List<SavedRoute> = when (sort) {
        RouteSort.NEWEST -> items.sortedByDescending { it.id }
        RouteSort.OLDEST -> items.sortedBy { it.id }
        RouteSort.NAME -> items.sortedWith(byName { it.name })
        RouteSort.POINTS -> items.sortedByDescending { it.waypoints.size }
    }

    fun recents(items: List<RecentItem>, sort: RecentSort): List<RecentItem> = when (sort) {
        RecentSort.NEWEST -> items.sortedByDescending { it.atMs }
        RecentSort.OLDEST -> items.sortedBy { it.atMs }
    }

    /** [respawn] 用來算「可打優先」：可打的在前，其餘依剩餘倒數由短到長，同分依名稱。 */
    fun mushrooms(
        items: List<MushroomSpot>,
        sort: MushroomSort,
        from: GeoPoint?,
        respawn: RespawnClock
    ): List<MushroomSpot> = when (sort) {
        MushroomSort.READY ->
            items.sortedWith(compareBy<MushroomSpot> { respawn.remainingMs(it) }.then(byName { it.name }))
        MushroomSort.NAME -> items.sortedWith(byName { it.name })
        MushroomSort.DISTANCE ->
            from?.let { center -> items.sortedBy { GeoMath.distanceMeters(center, it.point) } }
                ?: items.sortedByDescending { it.id }
        MushroomSort.NEWEST -> items.sortedByDescending { it.id }
    }
}

/** 重生倒數的計算條件：重生需要多久、現在時間。 */
class RespawnClock(private val respawnMs: Long, private val nowMs: Long) {
    fun remainingMs(spot: MushroomSpot): Long =
        spot.clearedAtMs?.let { Respawn.remainingMs(it, respawnMs, nowMs) } ?: 0L
}
