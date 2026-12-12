package io.github.cfuuu.gpsdrifter.data.net

import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONException

data class PlaceResult(val name: String, val point: GeoPoint) {
    /** 第一個逗號前的名稱。 */
    val title: String get() = name.substringBefore(',').trim()

    /** 名稱之後的地址；沒有地址時為空字串。 */
    val subtitle: String get() = if (',' in name) name.substringAfter(',').trim() else ""
}

/** Place-name search backed by OpenStreetMap Nominatim. */
object PlaceSearch {
    suspend fun search(query: String): List<PlaceResult> {
        if (query.isBlank()) return emptyList()
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val body = httpGet("https://nominatim.openstreetmap.org/search?format=json&accept-language=zh-TW&limit=8&q=$q")
        return body?.let(::parseNominatim) ?: emptyList()
    }

    internal fun parseNominatim(json: String): List<PlaceResult> = try {
        val array = JSONArray(json)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val lat = item.optString("lat").toDoubleOrNull() ?: continue
                val lon = item.optString("lon").toDoubleOrNull() ?: continue
                val point = try {
                    GeoPoint(lat, lon)
                } catch (_: IllegalArgumentException) {
                    continue
                }
                add(PlaceResult(item.optString("display_name", "$lat, $lon"), point))
            }
        }
    } catch (_: JSONException) {
        emptyList()
    }
}
