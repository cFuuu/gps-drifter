package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.map.hasRouteEdit
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 暫停中編輯路徑點：何時算有未套用的變更，以及還原成執行中的路線。 */
class LiveRouteEditTest {
    private val a = GeoPoint(25.0, 121.5)
    private val b = GeoPoint(25.001, 121.5)
    private val c = GeoPoint(25.001, 121.501)
    private val live = MockLocationStatus.LiveRoute(listOf(a, b), pingPong = false)

    private fun running(paused: Boolean, route: MockLocationStatus.LiveRoute? = live) =
        MockLocationStatus.Running(a, paused = paused, route = route)

    private fun vm() = DriftViewModel().apply { restoreRoute(live.anchors, live.pingPong) }

    @Test
    fun samePointsMeanNoEdit() {
        assertFalse(running(paused = true).hasRouteEdit(vm()))
    }

    @Test
    fun addedPointWhilePausedIsAnEdit() {
        val vm = vm()
        vm.onMapTap(c)
        assertTrue(running(paused = true).hasRouteEdit(vm))
    }

    @Test
    fun onlyCountsWhilePausedOnARoute() {
        val vm = vm()
        vm.onMapTap(c)
        assertFalse(running(paused = false).hasRouteEdit(vm))
        assertFalse(running(paused = true, route = null).hasRouteEdit(vm))
    }

    @Test
    fun restoreBringsBackTheLiveRouteAndMode() {
        val vm = DriftViewModel().apply { mode = DriftMode.AROUND }
        vm.restoreRoute(listOf(a, b, c), pingPong = true)
        assertEquals(DriftMode.ROUTE_PING_PONG, vm.mode)
        assertEquals(listOf(a, b, c), vm.anchors)
        assertNull(vm.roadPath)
    }
}
