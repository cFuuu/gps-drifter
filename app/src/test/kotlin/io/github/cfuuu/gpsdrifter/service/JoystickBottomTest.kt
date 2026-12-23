package io.github.cfuuu.gpsdrifter.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** 懸浮搖桿的垂直位置。 */
class JoystickBottomTest {
    private fun bottom(covered: Int) = joystickBottom(covered, margin = 24, size = 180, screenHeight = 800)

    @Test
    fun staysInTheCornerWhenNothingIsCovered() = assertEquals(24, bottom(0))

    @Test
    fun sitsAboveThePanel() = assertEquals(324, bottom(300))

    @Test
    fun neverLeavesTheScreen() = assertEquals(596, bottom(750))
}
