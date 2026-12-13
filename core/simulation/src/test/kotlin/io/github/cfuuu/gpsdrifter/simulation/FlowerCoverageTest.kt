package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowerCoverageTest {
    private val cell = FlowerCoverage.CELL_DEGREES

    // 取格子正中央，避免落在格線上。
    private val origin = GeoPoint(558_000.5 * cell, 2_700_000.5 * cell)
    private val now = 1_000_000_000_000L

    @Test
    fun squadSizeTiers() {
        assertEquals(PlantingArea(1, 2), PlantingArea.forSquad(1))
        assertEquals(PlantingArea(1, 2), PlantingArea.forSquad(9))
        assertEquals(PlantingArea(2, 3), PlantingArea.forSquad(10))
        assertEquals(PlantingArea(4, 5), PlantingArea.forSquad(39))
        assertEquals(PlantingArea(5, 6), PlantingArea.forSquad(40))
        // 超出範圍時夾在 1–40 之間。
        assertEquals(PlantingArea(1, 2), PlantingArea.forSquad(0))
        assertEquals(PlantingArea(5, 6), PlantingArea.forSquad(99))
    }

    @Test
    fun singlePointPlantsOneArea() {
        val result = FlowerCoverage.cover(listOf(TrackPoint(origin, now)), PlantingArea(5, 6), now)
        assertEquals(30, result.coveredCells)
        assertEquals(0.0, result.repeatRatio, 0.0)
    }

    @Test
    fun walkingEastFillsTheGapBetweenSamples() {
        // 以 1.25 m/s 往東走 50 m，只給頭尾兩點：中間的格子也要補上。
        val end = GeoPoint(origin.latitude, origin.longitude + 10 * cell)
        val track = listOf(TrackPoint(origin, now - 40_000), TrackPoint(end, now))
        val result = FlowerCoverage.cover(track, PlantingArea(1, 2), now)
        // 東西 11 格（含起訖）× 南北 2 格。
        assertEquals(22, result.coveredCells)
    }

    @Test
    fun drivingTooFastPlantsOnlyAtSamples() {
        // 40 秒走 500 m（45 km/h）超過種花速度，中間不補。
        val end = GeoPoint(origin.latitude, origin.longitude + 100 * cell)
        val track = listOf(TrackPoint(origin, now - 40_000), TrackPoint(end, now))
        val result = FlowerCoverage.cover(track, PlantingArea(1, 2), now)
        assertEquals(4, result.coveredCells)
    }

    @Test
    fun longGapIsTreatedAsSeparateRuns() {
        val end = GeoPoint(origin.latitude, origin.longitude + 10 * cell)
        val track = listOf(TrackPoint(origin, now - 10 * 60_000), TrackPoint(end, now))
        assertEquals(4, FlowerCoverage.cover(track, PlantingArea(1, 2), now).coveredCells)
    }

    @Test
    fun replantCountsOnlyAfterFiveMinutes() {
        val area = PlantingArea(1, 2)
        val soon = listOf(TrackPoint(origin, now - 60_000), TrackPoint(origin, now))
        assertEquals(0.0, FlowerCoverage.cover(soon, area, now).repeatRatio, 0.0)

        val later = listOf(TrackPoint(origin, now - FlowerCoverage.REPLANT_MS), TrackPoint(origin, now))
        val result = FlowerCoverage.cover(later, area, now)
        assertEquals(2, result.coveredCells)
        assertEquals(1.0, result.repeatRatio, 0.0)
        assertTrue(result.visits.values.all { it == 2 })
    }

    @Test
    fun flowersOlderThanSevenDaysAreDropped() {
        val far = GeoPoint(origin.latitude + 100 * cell, origin.longitude)
        val old = TrackPoint(far, now - FlowerCoverage.LIFETIME_MS - 1)
        val result = FlowerCoverage.cover(listOf(old, TrackPoint(origin, now)), PlantingArea(1, 2), now)
        assertEquals(2, result.coveredCells)
    }

    @Test
    fun cellBoundsContainThePoint() {
        val c = FlowerCoverage.cellOf(GeoPoint(-33.5, -70.6))
        assertTrue(c.southWest.latitude <= -33.5 && -33.5 < c.northEast.latitude)
        assertTrue(c.southWest.longitude <= -70.6 && -70.6 < c.northEast.longitude)
    }
}
