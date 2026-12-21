package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.simulation.RouteOptions
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 模擬中 App 畫面重建時，速度與路線選項以服務為準（[DriftViewModel.syncFromService]），且同步不算使用者編輯。 */
class RunningSettingsSyncTest {
    // 與預設值（17 km/h、1 圈、±10%、停留 5 秒）都不同，才看得出有沒有從服務還原。
    private val running = RouteOptions(maxLaps = 3, speedVariation = 0.2, dwellSeconds = 10.0)

    @Test
    fun newScreenStartsWithBikeOneLapTenPercentFiveSeconds() {
        val vm = DriftViewModel()

        assertEquals(17.0, vm.speedKmh, 0.0)
        assertEquals(1, vm.routeLaps)
        assertEquals(10, vm.speedVariationPercent)
        assertEquals(5, vm.dwellSeconds)
        assertFalse(vm.waitAtStops)
    }

    @Test
    fun recreatedScreenRestoresRunningSettingsFromService() {
        // 畫面重建後的新 ViewModel 是預設值。
        val vm = DriftViewModel()

        vm.syncFromService(25.0, running)

        assertEquals(25.0, vm.speedKmh, 0.0)
        assertEquals(3, vm.routeLaps)
        assertEquals(20, vm.speedVariationPercent)
        assertEquals(10, vm.dwellSeconds)
        assertFalse(vm.waitAtStops)
        assertEquals(running, vm.routeOptions())
    }

    @Test
    fun syncFromServiceIsNotCountedAsUserEdit() {
        val vm = DriftViewModel()

        vm.syncFromService(25.0, running.copy(waitAtStops = true))

        assertEquals(0, vm.speedEdits)
        assertEquals(0, vm.optionEdits)
    }

    @Test
    fun userChangesAreCountedAsEdits() {
        val vm = DriftViewModel()
        vm.syncFromService(25.0, running)

        vm.speedKmh = 20.0
        vm.routeLaps = 2
        vm.speedVariationPercent = 30
        vm.dwellSeconds = 30
        vm.waitAtStops = true

        assertEquals(1, vm.speedEdits)
        assertEquals(4, vm.optionEdits)
    }

    @Test
    fun settingSameValueIsNotAnEdit() {
        val vm = DriftViewModel()
        vm.syncFromService(25.0, running)

        vm.speedKmh = 25.0
        vm.routeLaps = 3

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
