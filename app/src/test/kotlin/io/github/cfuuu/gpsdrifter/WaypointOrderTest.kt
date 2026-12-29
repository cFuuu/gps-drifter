package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.ui.map.WaypointMove
import io.github.cfuuu.gpsdrifter.ui.map.dropIndex
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import org.junit.Assert.assertEquals
import org.junit.Test

/** 路徑點清單的排序。 */
class WaypointOrderTest {
    private val points = List(4) { GeoPoint(25.0 + it / 100.0, 121.5) }
    private val vm = DriftViewModel().apply { loadRoute(points, pingPong = false) }

    private fun order() = vm.anchors.map { points.indexOf(it) }

    @Test
    fun movesDownAndUp() {
        vm.reorderAnchor(0, 2)
        assertEquals(listOf(1, 2, 0, 3), order())
        vm.reorderAnchor(3, 0)
        assertEquals(listOf(3, 1, 2, 0), order())
    }

    @Test
    fun ignoresInvalidMoves() {
        vm.reorderAnchor(1, 1)
        vm.reorderAnchor(-1, 2)
        vm.reorderAnchor(0, 4)
        assertEquals(listOf(0, 1, 2, 3), order())
    }

    @Test
    fun dropSnapsToTheNearestRow() {
        assertEquals(1, dropIndex(from = 1, offsetPx = 40f, rowPx = 100f, count = 4))
        assertEquals(2, dropIndex(from = 1, offsetPx = 60f, rowPx = 100f, count = 4))
        assertEquals(3, dropIndex(from = 1, offsetPx = 900f, rowPx = 100f, count = 4))
        assertEquals(0, dropIndex(from = 1, offsetPx = -900f, rowPx = 100f, count = 4))
    }

    @Test
    fun menuMovesToEitherEnd() {
        vm.reorderAnchor(2, WaypointMove.TOP.target(2, 4)!!)
        assertEquals(listOf(2, 0, 1, 3), order())
        vm.reorderAnchor(1, WaypointMove.BOTTOM.target(1, 4)!!)
        assertEquals(listOf(2, 1, 3, 0), order())
    }

    @Test
    fun menuDisablesMovesPastTheEnds() {
        assertEquals(listOf(null, null, 1, 3), WaypointMove.entries.map { it.target(0, 4) })
        assertEquals(listOf(0, 2, null, null), WaypointMove.entries.map { it.target(3, 4) })
    }
}
