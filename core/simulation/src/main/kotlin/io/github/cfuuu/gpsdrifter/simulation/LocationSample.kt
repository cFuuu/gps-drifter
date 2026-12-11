package io.github.cfuuu.gpsdrifter.simulation

/** One simulated GPS fix. */
data class LocationSample(
    val point: GeoPoint,
    /** Horizontal accuracy radius in meters (smaller is better). */
    val accuracyMeters: Double,
    /** Direction of travel in degrees clockwise from north, range [0, 360). */
    val bearingDegrees: Double,
    /** Ground speed in meters per second, never negative. */
    val speedMetersPerSecond: Double,
)
