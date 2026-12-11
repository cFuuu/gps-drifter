package io.github.cfuuu.gpsdrifter.simulation

/** A WGS84 coordinate in decimal degrees. */
data class GeoPoint(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0) { "latitude out of range: $latitude" }
        require(longitude in -180.0..180.0) { "longitude out of range: $longitude" }
    }

    companion object {
        /** Parses user-typed text; returns null for blanks, non-numbers (incl. NaN/Infinity) or out-of-range values. */
        fun parseOrNull(latitude: String, longitude: String): GeoPoint? {
            val lat = latitude.trim().toDoubleOrNull() ?: return null
            val lon = longitude.trim().toDoubleOrNull() ?: return null
            return try {
                GeoPoint(lat, lon)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}
