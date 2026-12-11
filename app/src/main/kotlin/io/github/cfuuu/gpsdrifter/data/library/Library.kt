package io.github.cfuuu.gpsdrifter.data.library

import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class FavoritePlace(val id: Long, val name: String, val point: GeoPoint)

data class SavedRoute(
    val id: Long,
    val name: String,
    val waypoints: List<GeoPoint>,
    val patrol: PatrolMode,
)

/** Everything the user has saved. */
data class Library(
    val places: List<FavoritePlace> = emptyList(),
    val routes: List<SavedRoute> = emptyList(),
) {
    /** A fresh id that no existing item uses. */
    fun nextId(): Long = (places.map { it.id } + routes.map { it.id }).maxOrNull()?.plus(1) ?: 1L
}

/** JSON (de)serialisation for [Library]. Decoding skips malformed entries rather than failing. */
object LibraryCodec {
    fun encode(library: Library): String = JSONObject()
        .put("places", JSONArray(library.places.map {
            JSONObject().put("id", it.id).put("name", it.name).put("lat", it.point.latitude).put("lon", it.point.longitude)
        }))
        .put("routes", JSONArray(library.routes.map { route ->
            JSONObject().put("id", route.id).put("name", route.name).put("patrol", route.patrol.name)
                .put("points", JSONArray(route.waypoints.flatMap { listOf(it.latitude, it.longitude) }))
        }))
        .toString()

    fun decode(json: String): Library = try {
        val root = JSONObject(json)
        Library(
            places = root.optJSONArray("places").objects().mapNotNull(::place),
            routes = root.optJSONArray("routes").objects().mapNotNull(::route),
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

    private fun route(o: JSONObject): SavedRoute? = try {
        val flat = o.getJSONArray("points")
        val points = List(flat.length() / 2) { GeoPoint(flat.getDouble(it * 2), flat.getDouble(it * 2 + 1)) }
        if (points.size < 2) null
        else SavedRoute(o.getLong("id"), o.getString("name"), points, PatrolMode.valueOf(o.getString("patrol")))
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
