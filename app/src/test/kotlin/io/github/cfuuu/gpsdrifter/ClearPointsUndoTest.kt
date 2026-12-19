package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 清除全部路徑點後的復原（[DriftViewModel.clearPoints]、[DriftViewModel.restorePoints]）。 */
class ClearPointsUndoTest {
    private val a = GeoPoint(0.0, 0.0)
    private val b = GeoPoint(0.001, 0.0)
    private val c = GeoPoint(0.001, 0.001)

    private fun routeWith(vararg points: GeoPoint) = DriftViewModel().apply {
        mode = DriftMode.ROUTE_LOOP
        points.forEach(::onMapTap)
    }

    @Test
    fun clearReturnsSnapshotAndRestorePutsAllPointsBack() {
        val vm = routeWith(a, b, c)
        val cleared = vm.clearPoints()
        assertNotNull(cleared)
        assertTrue(vm.anchors.isEmpty())

        vm.restorePoints(cleared!!)
        assertEquals(listOf(a, b, c), vm.anchors)
    }

    @Test
    fun clearWithoutPointsReturnsNull() {
        assertNull(routeWith().clearPoints())
    }

    @Test
    fun restoreSkipsWhenNewPointsWereAdded() {
        val vm = routeWith(a, b)
        val cleared = vm.clearPoints()!!
        vm.onMapTap(c)

        vm.restorePoints(cleared)
        assertEquals(listOf(c), vm.anchors)
    }

    @Test
    fun restoreAfterModeChangeKeepsPointsButDropsRoad() {
        val vm = routeWith(a, b, c)
        val cleared = vm.clearPoints()!!
        vm.mode = DriftMode.ROUTE_PING_PONG

        vm.restorePoints(cleared)
        assertEquals(listOf(a, b, c), vm.anchors)
        assertNull(vm.roadPath)
    }
}
