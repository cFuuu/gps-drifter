package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Test

class MushroomWatchTest {
    private val spot = GeoPoint(25.0, 121.5)
    private fun at(meters: Double) = GeoMath.offset(spot, meters, 90.0)

    @Test
    fun firesOnceOnEnter() {
        val gate = ProximityGate(40.0)
        val spots = mapOf(1L to spot)
        assertEquals(emptyList<Long>(), gate.update(at(100.0), spots))
        assertEquals(listOf(1L), gate.update(at(30.0), spots))
        assertEquals(emptyList<Long>(), gate.update(at(10.0), spots))
    }

    @Test
    fun hysteresisNeedsLeavingBeyondExit() {
        val gate = ProximityGate(40.0)
        val spots = mapOf(1L to spot)
        gate.update(at(30.0), spots)
        // 走到 50 m（還在 60 m 退出範圍內）再回來：不再提醒。
        gate.update(at(50.0), spots)
        assertEquals(emptyList<Long>(), gate.update(at(30.0), spots))
        // 離開到 60 m 外再回來：再提醒一次。
        gate.update(at(70.0), spots)
        assertEquals(listOf(1L), gate.update(at(30.0), spots))
    }

    @Test
    fun severalSpotsSortedByDistance() {
        val gate = ProximityGate(40.0)
        val near = GeoMath.offset(spot, 5.0, 0.0)
        val spots = mapOf(1L to spot, 2L to near)
        assertEquals(listOf(2L, 1L), gate.update(GeoMath.offset(near, 5.0, 0.0), spots))
    }

    @Test
    fun removedSpotCanFireAgainWhenAddedBack() {
        val gate = ProximityGate(40.0)
        gate.update(at(10.0), mapOf(1L to spot))
        gate.update(at(10.0), emptyMap())
        assertEquals(listOf(1L), gate.update(at(10.0), mapOf(1L to spot)))
    }

    @Test
    fun resetClearsState() {
        val gate = ProximityGate(40.0)
        gate.update(at(10.0), mapOf(1L to spot))
        gate.reset()
        assertEquals(listOf(1L), gate.update(at(10.0), mapOf(1L to spot)))
    }

    @Test
    fun respawnCountdown() {
        assertEquals(300_000L, Respawn.remainingMs(1_000L, 300_000L, 1_000L))
        assertEquals(60_000L, Respawn.remainingMs(1_000L, 300_000L, 241_000L))
        assertEquals(0L, Respawn.remainingMs(1_000L, 300_000L, 999_000L))
    }
}
