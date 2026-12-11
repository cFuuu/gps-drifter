package io.github.cfuuu.gpsdrifter.simulation

/** Converts travelled distance to whole steps, carrying the fractional remainder forward. */
class StepCounter(private val strideMeters: Double = DEFAULT_STRIDE_METERS) {
    init {
        require(strideMeters > 0.0 && strideMeters.isFinite()) { "strideMeters must be positive" }
    }

    private var carryMeters = 0.0

    /** Adds [distanceMeters] (>= 0) and returns how many whole steps that completed. */
    fun add(distanceMeters: Double): Long {
        require(distanceMeters >= 0.0 && distanceMeters.isFinite()) { "distanceMeters must be >= 0" }
        carryMeters += distanceMeters
        val steps = (carryMeters / strideMeters).toLong()
        carryMeters -= steps * strideMeters
        return steps
    }

    companion object {
        const val DEFAULT_STRIDE_METERS = 0.72
    }
}
