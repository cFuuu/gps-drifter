package io.github.cfuuu.gpsdrifter.widget

import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TeleportPlanTest {
    private val taipei = GeoPoint(25.0330, 121.5654)
    private val kaohsiung = GeoPoint(22.6273, 120.3014)
    private val now = 10_000_000L

    @Test
    fun noRecordMeansNoCooldown() {
        assertEquals(0L, TeleportPlan.remainingSeconds(true, null, kaohsiung, now))
    }

    @Test
    fun disabledSettingSkipsCooldown() {
        val fix = CooldownStore.Fix(taipei, now)
        assertEquals(0L, TeleportPlan.remainingSeconds(false, fix, kaohsiung, now))
    }

    @Test
    fun farJumpJustAfterLastFixIsCoolingDown() {
        val fix = CooldownStore.Fix(taipei, now)
        assertTrue(TeleportPlan.remainingSeconds(true, fix, kaohsiung, now) > 0L)
    }

    @Test
    fun cooldownEndsAfterEnoughTime() {
        val fix = CooldownStore.Fix(taipei, now - 3 * 60 * 60 * 1000L)
        assertEquals(0L, TeleportPlan.remainingSeconds(true, fix, kaohsiung, now))
    }

    @Test
    fun nearbyTargetNeedsNoCooldown() {
        val fix = CooldownStore.Fix(taipei, now)
        assertEquals(0L, TeleportPlan.remainingSeconds(true, fix, GeoPoint(25.0331, 121.5655), now))
    }
}
