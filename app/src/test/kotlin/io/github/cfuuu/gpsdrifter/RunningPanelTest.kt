package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.service.MockLocationStatus.Progress
import io.github.cfuuu.gpsdrifter.ui.map.SheetHeights
import io.github.cfuuu.gpsdrifter.ui.map.SheetLevel
import io.github.cfuuu.gpsdrifter.ui.map.SheetState
import io.github.cfuuu.gpsdrifter.ui.map.lapSegments
import io.github.cfuuu.gpsdrifter.ui.map.steppedSpeed
import org.junit.Assert.assertEquals
import org.junit.Test

/** 模擬中儀表的圈數進度與調速。 */
class RunningPanelTest {
    @Test
    fun oneSegmentPerLap() {
        val progress = Progress(lap = 2, maxLaps = 4, lapFraction = 0.6f)
        assertEquals(listOf(1f, 0.6f, 0f, 0f), lapSegments(progress))
    }

    @Test
    fun singleSegmentForOneUnlimitedOrManyLaps() {
        for (maxLaps in listOf(0, 1, 50)) {
            assertEquals(listOf(0.3f), lapSegments(Progress(lap = 1, maxLaps = maxLaps, lapFraction = 0.3f)))
        }
    }

    @Test
    fun finishedFillsEverything() {
        val progress = Progress(lap = 3, maxLaps = 3, lapFraction = 0f, finished = true)
        assertEquals(listOf(1f, 1f, 1f), lapSegments(progress))
    }

    @Test
    fun speedStaysWithinLimits() {
        assertEquals(18.0, steppedSpeed(17.0, 1.0), 0.0)
        assertEquals(1.0, steppedSpeed(1.5, -1.0), 0.0)
        assertEquals(80.0, steppedSpeed(79.6, 1.0), 0.0)
    }
}

/** 面板各層高度（[SheetState.heightsFor]）。 */
class SheetHeightsTest {
    private fun heights(body: Float, half: Float) = SheetState(SheetLevel.PEEK).run {
        bodyContentPx = body
        halfContentPx = half
        heightsFor(peek = 100f, containerPx = 1_000f, availablePx = 900f, gapPx = 10f)
    }

    @Test
    fun halfFitsAllContentWithoutSections() = assertEquals(SheetHeights(100f, 310f, 310f), heights(200f, 0f))

    @Test
    fun halfStopsAtTheFirstSection() = assertEquals(SheetHeights(100f, 260f, 610f), heights(500f, 150f))

    @Test
    fun tallContentIsCapped() = assertEquals(SheetHeights(100f, 800f, 900f), heights(5_000f, 0f))
}
