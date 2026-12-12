package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CooldownTest {
    @Test
    fun shortHopsNeedNoCooldown() {
        assertEquals(0L, Cooldown.requiredSeconds(0.0))
        assertEquals(0L, Cooldown.requiredSeconds(Cooldown.FREE_METERS))
    }

    @Test
    fun tableBoundariesPickTheRightRow() {
        assertEquals(30L, Cooldown.requiredSeconds(1_000.0))
        assertEquals(120L, Cooldown.requiredSeconds(1_000.1))
        assertEquals(360L, Cooldown.requiredSeconds(10_000.0))
        assertEquals(5_400L, Cooldown.requiredSeconds(1_000_000.0))
        assertEquals(Cooldown.MAX_SECONDS, Cooldown.requiredSeconds(1_000_001.0))
    }

    @Test
    fun cooldownNeverDecreasesWithDistance() {
        var last = 0L
        for (km in 0..2_000 step 5) {
            val now = Cooldown.requiredSeconds(km * 1_000.0)
            assertTrue("km=$km", now >= last)
            last = now
        }
    }

    @Test
    fun invalidDistanceIsTreatedAsNoCooldown() {
        assertEquals(0L, Cooldown.requiredSeconds(Double.NaN))
        assertEquals(0L, Cooldown.requiredSeconds(Double.POSITIVE_INFINITY))
    }

    @Test
    fun remainingSubtractsElapsedAndClampsAtZero() {
        assertEquals(60L, Cooldown.remainingSeconds(5_000.0, 60))
        assertEquals(0L, Cooldown.remainingSeconds(5_000.0, 500))
        assertEquals(120L, Cooldown.remainingSeconds(5_000.0, -50)) // 時鐘倒退不會讓冷卻變長
    }
}

class CooldownCheckTest {
    private val a = GeoPoint(25.0330, 121.5654)
    private val far = GeoMath.offset(a, 20_000.0, 90.0) // 約 20 km，需要 660 秒

    @Test
    fun justMovedNeedsFullCooldown() {
        val r = Cooldown.check(a, 1_000_000L, far, 1_000_000L)
        assertEquals(660L, r.requiredSeconds)
        assertEquals(660L, r.remainingSeconds)
        assertTrue(r.isCoolingDown)
    }

    @Test
    fun cooldownCountsDownAndEnds() {
        assertEquals(360L, Cooldown.check(a, 0L, far, 300_000L).remainingSeconds)
        val done = Cooldown.check(a, 0L, far, 661_000L)
        assertEquals(0L, done.remainingSeconds)
        assertTrue(!done.isCoolingDown)
    }

    @Test
    fun staysInPlaceNeedsNothing() {
        assertTrue(!Cooldown.check(a, 0L, a, 0L).isCoolingDown)
    }
}
