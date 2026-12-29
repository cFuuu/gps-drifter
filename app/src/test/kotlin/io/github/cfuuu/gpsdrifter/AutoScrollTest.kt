package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.ui.map.autoScrollSpeed
import io.github.cfuuu.gpsdrifter.ui.map.towardsFinger
import org.junit.Assert.assertEquals
import org.junit.Test

/** 拖曳路徑點到面板邊緣時的自動捲動速度。 */
class AutoScrollTest {
    private fun speed(center: Float) = autoScrollSpeed(center, top = 100f, bottom = 900f, edge = 100f)

    @Test
    fun staysStillInTheMiddle() {
        for (center in listOf(200f, 500f, 800f)) assertEquals(0f, speed(center), 0f)
    }

    @Test
    fun speedsUpTowardsTheEdges() {
        assertEquals(-0.5f, speed(150f), 1e-6f)
        assertEquals(0.5f, speed(850f), 1e-6f)
        assertEquals(-1f, speed(0f), 0f)
        assertEquals(1f, speed(1_000f), 0f)
    }

    @Test
    fun scrollsOnlyTheWayTheFingerMoved() {
        assertEquals(-0.5f, towardsFinger(-0.5f, fingerMoved = -10f), 0f)
        assertEquals(0.5f, towardsFinger(0.5f, fingerMoved = 10f), 0f)
        assertEquals(0f, towardsFinger(0.5f, fingerMoved = -10f), 0f)
        assertEquals(0f, towardsFinger(-0.5f, fingerMoved = 10f), 0f)
        assertEquals(0f, towardsFinger(0.5f, fingerMoved = 0f), 0f)
    }

    @Test
    fun doesNotScrollATinyViewport() = assertEquals(0f, autoScrollSpeed(100f, 100f, 250f, 100f), 0f)
}
