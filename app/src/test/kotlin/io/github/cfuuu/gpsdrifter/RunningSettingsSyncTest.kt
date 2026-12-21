package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.simulation.RouteOptions
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 模擬中 App 畫面重建時，速度與路線選項以服務為準（[DriftViewModel.syncFromService]），且同步不算使用者編輯。 */
class RunningSettingsSyncTest {
    private val running = RouteOptions(maxLaps = 1, speedVariation = 0.1, dwellSeconds = 5.0)

    @Test
    fun recreatedScreenRestoresRunningSettingsFromService() {
        // 畫面重建後的新 ViewModel 是預設值（速度 5、不限、固定、無）。
        val vm = DriftViewModel()

        vm.syncFromService(17.0, running)

        assertEquals(17.0, vm.speedKmh, 0.0)
        assertEquals(1, vm.routeLaps)
        assertEquals(10, vm.speedVariationPercent)
        assertEquals(5, vm.dwellSeconds)
        assertFalse(vm.waitAtStops)
        assertEquals(running, vm.routeOptions())
    }

    @Test
    fun syncFromServiceIsNotCountedAsUserEdit() {
        val vm = DriftViewModel()

        vm.syncFromService(17.0, running.copy(waitAtStops = true))

        assertEquals(0, vm.speedEdits)
        assertEquals(0, vm.optionEdits)
    }

    @Test
    fun userChangesAreCountedAsEdits() {
        val vm = DriftViewModel()
        vm.syncFromService(17.0, running)

        vm.speedKmh = 20.0
        vm.routeLaps = 2
        vm.speedVariationPercent = 20
        vm.dwellSeconds = 10
        vm.waitAtStops = true

        assertEquals(1, vm.speedEdits)
        assertEquals(4, vm.optionEdits)
    }

    @Test
    fun settingSameValueIsNotAnEdit() {
        val vm = DriftViewModel()
        vm.syncFromService(17.0, running)

        vm.speedKmh = 17.0
        vm.routeLaps = 1

        assertEquals(0, vm.speedEdits)
        assertEquals(0, vm.optionEdits)
    }

    @Test
    fun missingServiceValuesKeepScreenValues() {
        val vm = DriftViewModel()
        vm.speedKmh = 12.0
        vm.routeLaps = 3

        // 原地停留沒有速度、非路線沒有選項：畫面上的值不動。
        vm.syncFromService(null, null)

        assertEquals(12.0, vm.speedKmh, 0.0)
        assertEquals(3, vm.routeLaps)
        assertTrue(vm.speedEdits > 0)
    }
}
