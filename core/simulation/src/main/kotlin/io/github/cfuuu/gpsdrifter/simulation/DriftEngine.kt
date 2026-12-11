package io.github.cfuuu.gpsdrifter.simulation

/**
 * Produces a stream of plausible location fixes. Engines are stateful and driven by elapsed time,
 * so the caller decides the tick rate. Not thread-safe: call from a single thread.
 */
interface DriftEngine {
    /** Advances the simulation by [dtSeconds] (> 0) and returns the new fix. */
    fun next(dtSeconds: Double): LocationSample
}
