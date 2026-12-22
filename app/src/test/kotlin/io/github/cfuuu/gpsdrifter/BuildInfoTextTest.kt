package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.ui.settings.buildInfoText
import org.junit.Assert.assertEquals
import org.junit.Test

class BuildInfoTextTest {
    @Test
    fun releaseShowsHashAndTime() {
        assertEquals("0.1.0（abc1234，2026-12-22 11:30）", buildInfoText("0.1.0", "abc1234", "2026-12-22 11:30", null))
    }

    @Test
    fun debugAddsBranch() {
        assertEquals(
            "0.1.0（abc1234，2026-12-22 11:30，feat/1-x）",
            buildInfoText("0.1.0", "abc1234", "2026-12-22 11:30", "feat/1-x")
        )
    }

    @Test
    fun unknownGitStillFormats() {
        assertEquals("0.1.0（unknown，2026-12-22 11:30）", buildInfoText("0.1.0", "unknown", "2026-12-22 11:30", null))
    }
}
