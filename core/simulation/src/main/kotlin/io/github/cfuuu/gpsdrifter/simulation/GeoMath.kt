package io.github.cfuuu.gpsdrifter.simulation

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Spherical-earth geometry helpers (accurate to ~0.5%, ample for meter-scale simulation). */
object GeoMath {
    const val EARTH_RADIUS_METERS = 6_371_008.8

    /** Great-circle distance between two points, in meters (haversine). */
    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2) * sin(dLat / 2) + cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Initial bearing from [from] to [to], in degrees clockwise from north, range [0, 360). */
    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /** The point reached by travelling [distanceMeters] from [origin] along [bearingDegrees]. */
    fun offset(origin: GeoPoint, distanceMeters: Double, bearingDegrees: Double): GeoPoint {
        val angular = distanceMeters / EARTH_RADIUS_METERS
        val bearing = Math.toRadians(bearingDegrees)
        val lat1 = Math.toRadians(origin.latitude)
        val lon1 = Math.toRadians(origin.longitude)
        val lat2 = asin(sin(lat1) * cos(angular) + cos(lat1) * sin(angular) * cos(bearing))
        val lon2 = lon1 + atan2(
            sin(bearing) * sin(angular) * cos(lat1),
            cos(angular) - sin(lat1) * sin(lat2),
        )
        val lonDeg = ((Math.toDegrees(lon2) + 540.0) % 360.0) - 180.0
        return GeoPoint(Math.toDegrees(lat2).coerceIn(-90.0, 90.0), lonDeg)
    }

    /**
     * 依序走過 [points] 一個週期的長度（公尺）：[PatrolMode.LOOP] 最後接回起點，
     * [PatrolMode.PING_PONG] 走到底再原路折返（單程 ×2）；少於 2 個點為 0。
     */
    fun patrolLengthMeters(points: List<GeoPoint>, mode: PatrolMode): Double {
        if (points.size < 2) return 0.0
        val oneWay = points.zipWithNext().sumOf { (a, b) -> distanceMeters(a, b) }
        return when (mode) {
            PatrolMode.LOOP -> oneWay + distanceMeters(points.last(), points.first())
            PatrolMode.PING_PONG -> oneWay * 2
        }
    }
}
