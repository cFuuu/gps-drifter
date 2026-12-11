package io.github.cfuuu.gpsdrifter.simulation

/** How much natural-looking jitter to add around the ideal position. */
enum class DriftStrength(val stationarySigmaMeters: Double, val lateralSigmaMeters: Double) {
    /** Exact coordinates, no wobble. Only reported accuracy still varies. */
    OFF(0.0, 0.0),
    LOW(1.0, 0.5),
    NORMAL(2.5, 1.5),
    HIGH(4.5, 3.0),
}
