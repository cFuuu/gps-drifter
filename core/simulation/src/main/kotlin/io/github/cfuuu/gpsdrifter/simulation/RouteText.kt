package io.github.cfuuu.gpsdrifter.simulation

/**
 * Parses one waypoint per line, written "lat,lon" (spaces allowed, blank lines ignored).
 * Returns null if any non-blank line is malformed, so a typo is never silently dropped.
 */
fun parseWaypointsOrNull(text: String): List<GeoPoint>? {
    val points = ArrayList<GeoPoint>()
    for (line in text.lineSequence()) {
        if (line.isBlank()) continue
        val parts = line.split(',')
        if (parts.size != 2) return null
        points += GeoPoint.parseOrNull(parts[0], parts[1]) ?: return null
    }
    return points
}
