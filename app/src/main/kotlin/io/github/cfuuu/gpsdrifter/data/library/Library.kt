package io.github.cfuuu.gpsdrifter.data.library

import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class FavoritePlace(val id: Long, val name: String, val point: GeoPoint)

data class SavedRoute(val id: Long, val name: String, val waypoints: List<GeoPoint>, val patrol: PatrolMode)

/**
 * 蘑菇點；[clearedAtMs] 是戰鬥結束時刻：標記「已打」時是當下，輸入剩餘時間時在未來；沒有標記為 null。
 * （欄位與 JSON key 沿用舊名，舊資料的意義不變。）
 */
data class MushroomSpot(val id: Long, val name: String, val point: GeoPoint, val clearedAtMs: Long? = null)

/** 最近使用的項目；[patrol] 為 null 代表單一地點，否則為路線。 */
data class RecentItem(val id: Long, val atMs: Long, val waypoints: List<GeoPoint>, val patrol: PatrolMode?)

/** 被刪除的項目與其原本位置，供復原使用。 */
data class Removed<T>(val item: T, val index: Int)

/** 判定兩個點相同的距離門檻（公尺）。 */
private const val SAME_POINT_METERS = 1.0

/** 最近使用最多保留筆數。 */
const val MAX_RECENTS = 30

/** Everything the user has saved. */
data class Library(
    val places: List<FavoritePlace> = emptyList(),
    val routes: List<SavedRoute> = emptyList(),
    val recents: List<RecentItem> = emptyList(),
    val mushrooms: List<MushroomSpot> = emptyList()
) {
    /** A fresh id that no existing item uses. */
    fun nextId(): Long {
        val ids = places.map { it.id } + routes.map { it.id } + recents.map { it.id } + mushrooms.map { it.id }
        return ids.maxOrNull()?.plus(1) ?: 1L
    }

    /** 加入一筆最近使用：重複者移除舊的、新的放最前面，只保留最新 [MAX_RECENTS] 筆。 */
    fun withRecent(waypoints: List<GeoPoint>, patrol: PatrolMode?, atMs: Long): Library {
        val kept = recents.filterNot { it.patrol == patrol && samePoints(it.waypoints, waypoints) }
        val item = RecentItem(nextId(), atMs, waypoints, patrol)
        return copy(recents = (listOf(item) + kept).take(MAX_RECENTS))
    }

    private fun samePoints(a: List<GeoPoint>, b: List<GeoPoint>): Boolean =
        a.size == b.size && a.indices.all { GeoMath.distanceMeters(a[it], b[it]) <= SAME_POINT_METERS }
}

/** JSON (de)serialisation for [Library]. Decoding skips malformed entries rather than failing. */
object LibraryCodec {
    fun encode(library: Library): String = JSONObject()
        .put(
            "places",
            JSONArray(
                library.places.map {
                    JSONObject().put(
                        "id",
                        it.id
                    ).put("name", it.name).put("lat", it.point.latitude).put("lon", it.point.longitude)
                }
            )
        )
        .put(
            "routes",
            JSONArray(
                library.routes.map { route ->
                    JSONObject().put("id", route.id).put("name", route.name).put("patrol", route.patrol.name)
                        .put("points", JSONArray(route.waypoints.flatMap { listOf(it.latitude, it.longitude) }))
                }
            )
        )
        .put(
            "recents",
            JSONArray(
                library.recents.map { recent ->
                    JSONObject().put("id", recent.id).put("at", recent.atMs)
                        .put("points", JSONArray(recent.waypoints.flatMap { listOf(it.latitude, it.longitude) }))
                        .also { o -> recent.patrol?.let { o.put("patrol", it.name) } }
                }
            )
        )
        .put(
            "mushrooms",
            JSONArray(
                library.mushrooms.map { spot ->
                    JSONObject().put("id", spot.id).put("name", spot.name)
                        .put("lat", spot.point.latitude).put("lon", spot.point.longitude)
                        .also { o -> spot.clearedAtMs?.let { o.put("cleared", it) } }
                }
            )
        )
        .toString()

    fun decode(json: String): Library = try {
        val root = JSONObject(json)
        Library(
            places = root.optJSONArray("places").objects().mapNotNull(::place),
            routes = root.optJSONArray("routes").objects().mapNotNull(::route),
            recents = root.optJSONArray("recents").objects().mapNotNull(::recent),
            mushrooms = root.optJSONArray("mushrooms").objects().mapNotNull(::mushroom)
        )
    } catch (_: JSONException) {
        Library()
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else List(length()) { optJSONObject(it) }.filterNotNull()

    private fun place(o: JSONObject): FavoritePlace? = try {
        FavoritePlace(o.getLong("id"), o.getString("name"), GeoPoint(o.getDouble("lat"), o.getDouble("lon")))
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun mushroom(o: JSONObject): MushroomSpot? = try {
        MushroomSpot(
            o.getLong("id"),
            o.getString("name"),
            GeoPoint(o.getDouble("lat"), o.getDouble("lon")),
            if (o.has("cleared")) o.getLong("cleared") else null
        )
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun route(o: JSONObject): SavedRoute? = try {
        val flat = o.getJSONArray("points")
        val points = List(flat.length() / 2) { GeoPoint(flat.getDouble(it * 2), flat.getDouble(it * 2 + 1)) }
        if (points.size < 2) {
            null
        } else {
            SavedRoute(o.getLong("id"), o.getString("name"), points, PatrolMode.valueOf(o.getString("patrol")))
        }
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun recent(o: JSONObject): RecentItem? = try {
        val flat = o.getJSONArray("points")
        val points = List(flat.length() / 2) { GeoPoint(flat.getDouble(it * 2), flat.getDouble(it * 2 + 1)) }
        val patrol = if (o.has("patrol")) PatrolMode.valueOf(o.getString("patrol")) else null
        val minPoints = if (patrol == null) 1 else 2
        if (points.size < minPoints) null else RecentItem(o.getLong("id"), o.getLong("at"), points, patrol)
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
