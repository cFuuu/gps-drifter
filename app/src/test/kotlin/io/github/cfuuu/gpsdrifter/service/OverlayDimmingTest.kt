package io.github.cfuuu.gpsdrifter.service

import io.github.cfuuu.gpsdrifter.service.OverlayDimming.DIMMED_ALPHA
import io.github.cfuuu.gpsdrifter.service.OverlayDimming.FULL_ALPHA
import io.github.cfuuu.gpsdrifter.service.OverlayDimming.IDLE_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayDimmingTest {
    private val touched = 10_000L

    private fun alpha(afterMs: Long, keepOpaque: Boolean = false) =
        OverlayDimming.alpha(touched + afterMs, touched, keepOpaque)

    @Test
    fun staysOpaqueRightAfterTouch() {
        assertEquals(FULL_ALPHA, alpha(IDLE_MS - 1), 0f)
    }

    @Test
    fun dimsAfterIdle() {
        assertEquals(DIMMED_ALPHA, alpha(IDLE_MS), 0f)
    }

    @Test
    fun keepOpaqueNeverDims() {
        assertEquals(FULL_ALPHA, alpha(IDLE_MS * 10, keepOpaque = true), 0f)
    }

    @Test
    fun onlyCollapsedRunningPillMayDim() {
        assertFalse(OverlayDimming.keepOpaque(expanded = false, paused = false, waiting = false, stopArmed = false))
        assertTrue(OverlayDimming.keepOpaque(expanded = true, paused = false, waiting = false, stopArmed = false))
        assertTrue(OverlayDimming.keepOpaque(expanded = false, paused = true, waiting = false, stopArmed = false))
        assertTrue(OverlayDimming.keepOpaque(expanded = false, paused = false, waiting = true, stopArmed = false))
        assertTrue(OverlayDimming.keepOpaque(expanded = false, paused = false, waiting = false, stopArmed = true))
    }
}
