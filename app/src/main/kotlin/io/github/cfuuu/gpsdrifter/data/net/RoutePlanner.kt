package io.github.cfuuu.gpsdrifter.data.net

import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import org.json.JSONException
import org.json.JSONObject

enum class RoutingProfile(val fossgisPath: String, val osrmProfile: String, val defaultSpeedMetersPerSecond: Double) {
    FOOT("routed-foot/route/v1/foot", "foot", 1.4),
    BIKE("routed-bike/route/v1/bike", "bike", 4.5),
    CAR("routed-car/route/v1/driving", "driving", 11.0),
}

/** Plans a route that follows roads by chaining OSRM requests between consecutive waypoints. */
object RoutePlanner {
    /** @return the full road geometry, or null if any leg could not be planned. */
    suspend fun plan(waypoints: List<GeoPoint>, profile: RoutingProfile): List<GeoPoint>? {
        if (waypoints.size < 2) return null
        val result = ArrayList<GeoPoint>()
        for (i in 0 until waypoints.size - 1) {
            val leg = planLeg(waypoints[i], waypoints[i + 1], profile) ?: return null
            result += if (result.isEmpty()) leg else leg.drop(1)
        }
        return result
    }

    private suspend fun planLeg(a: GeoPoint, b: GeoPoint, profile: RoutingProfile): List<GeoPoint>? {
        for (url in candidateUrls(a, b, profile)) {
            val body = httpGet(url) ?: continue
            parseOsrmRoute(body)?.let { return it }
        }
        return null
    }

    internal fun candidateUrls(a: GeoPoint, b: GeoPoint, profile: RoutingProfile): List<String> {
        val coords = "${a.longitude},${a.latitude};${b.longitude},${b.latitude}?overview=full&geometries=geojson"
        return listOf(
            "https://routing.openstreetmap.de/${profile.fossgisPath}/$coords",
            "https://router.project-osrm.org/route/v1/${profile.osrmProfile}/$coords",
        )
    }

    /** Extracts the first route's geometry from an OSRM response; null if it is not a valid route. */
    internal fun parseOsrmRoute(json: String): List<GeoPoint>? = try {
        val root = JSONObject(json)
        if (root.optString("code") != "Ok") {
            null
        } else {
            val coordinates = root.getJSONArray("routes").getJSONObject(0).getJSONObject("geometry").getJSONArray("coordinates")
            val points = List(coordinates.length()) {
                val pair = coordinates.getJSONArray(it)
                GeoPoint(pair.getDouble(1), pair.getDouble(0)) // GeoJSON order is lon,lat
            }
            points.takeIf { it.size >= 2 }
        }
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
