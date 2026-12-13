package io.github.cfuuu.gpsdrifter.service

import io.github.cfuuu.gpsdrifter.service.OverlayDimming.DIMMED_ALPHA
import io.github.cfuuu.gpsdrifter.service.OverlayDimming.FULL_ALPHA
import io.github.cfuuu.gpsdrifter.service.OverlayDimming.IDLE_MS
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayDimmingTest {
    private val touched = 10_000L

    private fun alpha(afterMs: Long, paused: Boolean = false, waiting: Boolean = false, stopArmed: Boolean = false) =
        OverlayDimming.alpha(touched + afterMs, touched, paused, waiting, stopArmed)

    @Test
    fun staysOpaqueRightAfterTouch() {
        assertEquals(FULL_ALPHA, alpha(IDLE_MS - 1), 0f)
    }

    @Test
    fun dimsAfterIdle() {
        assertEquals(DIMMED_ALPHA, alpha(IDLE_MS), 0f)
    }

    @Test
    fun attentionStatesNeverDim() {
        assertEquals(FULL_ALPHA, alpha(IDLE_MS * 10, paused = true), 0f)
        assertEquals(FULL_ALPHA, alpha(IDLE_MS * 10, waiting = true), 0f)
        assertEquals(FULL_ALPHA, alpha(IDLE_MS * 10, stopArmed = true), 0f)
    }
}
