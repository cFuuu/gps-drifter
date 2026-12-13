package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ManualStepsTest {
    private val minute = 60_000L
    private val now = 1_000 * minute
    private val dayStart = 0L

    @Test
    fun `3000 steps at 100 per minute take 30 minutes`() {
        assertEquals(30 * minute, ManualSteps.durationMs(3_000))
    }

    @Test
    fun `steps outside 1 to 20000 are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { ManualSteps.durationMs(0) }
        assertThrows(IllegalArgumentException::class.java) { ManualSteps.durationMs(ManualSteps.MAX_STEPS + 1) }
    }

    @Test
    fun `without earlier records the span ends now`() {
        val span = ManualSteps.place(1_000, now, emptyList(), dayStart)
        assertEquals(TimeSpan(now - 10 * minute, now), span)
    }

    @Test
    fun `a recent simulated record pushes the span before it`() {
        val busy = listOf(TimeSpan(now - 5 * minute, now))
        val span = ManualSteps.place(1_000, now, busy, dayStart)
        assertEquals(TimeSpan(now - 15 * minute, now - 5 * minute), span)
    }

    @Test
    fun `gaps too short are skipped and records that do not overlap are ignored`() {
        val busy = listOf(
            TimeSpan(now - 5 * minute, now),
            // 只有 3 分鐘空檔，放不下 10 分鐘
            TimeSpan(now - 20 * minute, now - 8 * minute),
            // 很早以前的紀錄，不影響
            TimeSpan(now - 200 * minute, now - 190 * minute)
        )
        val span = ManualSteps.place(1_000, now, busy, dayStart)
        assertEquals(TimeSpan(now - 30 * minute, now - 20 * minute), span)
    }

    @Test
    fun `returns null when the span would start before the day`() {
        val busy = listOf(TimeSpan(now - 995 * minute, now))
        assertNull(ManualSteps.place(1_000, now, busy, dayStart))
    }

    @Test
    fun `a span may end exactly where a record starts`() {
        val busy = listOf(TimeSpan(now - 10 * minute, now))
        val span = ManualSteps.place(500, now, busy, dayStart)!!
        assertEquals(now - 10 * minute, span.endMs)
    }
}
