package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import org.junit.Assert.assertEquals
import org.junit.Test

/** App 重開後沿用上次的模式。 */
class LastModeTest {
    @Test
    fun `restores the saved mode`() {
        val vm = DriftViewModel()
        vm.restoreLastMode(DriftMode.JOYSTICK.name)
        assertEquals(DriftMode.JOYSTICK, vm.mode)
    }

    @Test
    fun `keeps the default when nothing usable is saved`() {
        for (saved in listOf(null, "", "REMOVED_MODE")) {
            val vm = DriftViewModel()
            vm.restoreLastMode(saved)
            assertEquals(DriftMode.AROUND, vm.mode)
        }
    }

    @Test
    fun `restoring again does not override the user's choice`() {
        val vm = DriftViewModel()
        vm.restoreLastMode(DriftMode.ROUTE_LOOP.name)
        vm.mode = DriftMode.ROUTE_PING_PONG
        vm.restoreLastMode(DriftMode.ROUTE_LOOP.name)
        assertEquals(DriftMode.ROUTE_PING_PONG, vm.mode)
    }
}
