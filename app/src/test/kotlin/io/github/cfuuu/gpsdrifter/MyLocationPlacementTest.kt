package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 按「目前位置」時各模式要不要設點（[DriftViewModel.placeMyLocation]）。 */
class MyLocationPlacementTest {
    private val stale = GeoPoint(25.0, 121.5)
    private val fresh = GeoPoint(25.0001, 121.5001)
    private val other = GeoPoint(25.1, 121.6)

    private fun vm(mode: DriftMode) = DriftViewModel().apply { this.mode = mode }

    @Test
    fun aroundModeSetsCenter() {
        val vm = vm(DriftMode.AROUND)
        assertFalse(vm.placeMyLocation(stale, startPlaced = false))
        assertEquals(stale, vm.center)
        assertTrue(vm.anchors.isEmpty())
    }

    @Test
    fun emptyRouteGetsStartPoint() {
        val vm = vm(DriftMode.ROUTE_LOOP)
        assertTrue(vm.placeMyLocation(stale, startPlaced = false))
        assertEquals(listOf(stale), vm.anchors)
    }

    @Test
    fun fresherFixCorrectsSameStartInsteadOfAddingAnother() {
        val vm = vm(DriftMode.ROUTE_PING_PONG)
        val placed = vm.placeMyLocation(stale, startPlaced = false)
        assertTrue(vm.placeMyLocation(fresh, placed))
        assertEquals(listOf(fresh), vm.anchors)
    }

    @Test
    fun existingRouteIsLeftAlone() {
        val vm = vm(DriftMode.ROUTE_LOOP)
        vm.onMapTap(other)
        assertFalse(vm.placeMyLocation(stale, startPlaced = false))
        assertEquals(listOf(other), vm.anchors)
    }
}
