package io.github.cfuuu.gpsdrifter.simulation

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriftEngineTest {
    private val taipei = GeoPoint(25.0330, 121.5654)
    private val dt = 1.0

    private fun List<LocationSample>.assertSane() = forEach {
        assertTrue("accuracy ${it.accuracyMeters}", it.accuracyMeters in 3.0..15.0)
        assertTrue("speed ${it.speedMetersPerSecond}", it.speedMetersPerSecond >= 0.0)
        assertTrue("bearing ${it.bearingDegrees}", it.bearingDegrees >= 0.0 && it.bearingDegrees < 360.0)
    }

    @Test
    fun stationaryStaysNearCenterAndIsNotFrozen() {
        val engine = StationaryDrift(taipei, sigmaMeters = 2.5, random = Random(1))
        val samples = List(5_000) { engine.next(dt) }
        samples.assertSane()
        val maxDist = samples.maxOf { GeoMath.distanceMeters(taipei, it.point) }
        assertTrue("max distance $maxDist", maxDist < 20.0)
        assertTrue("positions identical", samples.map { it.point }.toSet().size > 4_000)
    }

    @Test
    fun stationaryAverageSpreadMatchesSigma() {
        val engine = StationaryDrift(taipei, sigmaMeters = 3.0, random = Random(7))
        val d = List(20_000) { GeoMath.distanceMeters(taipei, engine.next(dt).point) }
        // Rayleigh mean = sigma * sqrt(pi/2) ~ 3.76 m for sigma 3.
        assertEquals(3.76, d.average(), 0.8)
    }

    @Test
    fun zeroSigmaStaysExactlyAtCenter() {
        val engine = StationaryDrift(taipei, sigmaMeters = 0.0, random = Random(2))
        repeat(50) { assertEquals(taipei, engine.next(dt).point) }
    }

    @Test
    fun randomWalkNeverLeavesRadius() {
        val radius = 50.0
        val engine = RandomWalkDrift(taipei, radius, random = Random(3))
        val samples = List(20_000) { engine.next(dt) }
        samples.assertSane()
        assertTrue(samples.all { GeoMath.distanceMeters(taipei, it.point) <= radius + 0.5 })
        assertTrue("never moved far", samples.maxOf { GeoMath.distanceMeters(taipei, it.point) } > radius * 0.3)
    }

    @Test
    fun randomWalkWithLargeStepsStaysInside() {
        val engine = RandomWalkDrift(taipei, 10.0, averageSpeedMetersPerSecond = 5.0, random = Random(4))
        repeat(2_000) { assertTrue(GeoMath.distanceMeters(taipei, engine.next(5.0).point) <= 10.5) }
    }

    private val square = listOf(
        taipei,
        GeoMath.offset(taipei, 100.0, 90.0),
        GeoMath.offset(GeoMath.offset(taipei, 100.0, 90.0), 100.0, 0.0),
        GeoMath.offset(taipei, 100.0, 0.0),
    )

    @Test
    fun loopRouteStaysNearPathAndKeepsGoing() {
        val engine = RoutePatrolDrift(square, PatrolMode.LOOP, 2.0, lateralSigmaMeters = 1.0, random = Random(5))
        val samples = List(2_000) { engine.next(dt) } // 4000 m = 10 laps
        samples.assertSane()
        assertTrue(samples.all { GeoMath.distanceMeters(taipei, it.point) < 160.0 })
        assertTrue(samples.map { it.point }.toSet().size > 1_900)
    }

    @Test
    fun straightRouteWithoutJitterReachesEndThenReturns() {
        val end = GeoMath.offset(taipei, 100.0, 90.0)
        val engine = RoutePatrolDrift(listOf(taipei, end), PatrolMode.PING_PONG, 1.0, 0.0, Random(6))
        val samples = List(150) { engine.next(dt) } // ~100 m out, ~50 m back
        val tolerance = 25.0 // speed varies ~15%, so only approximate timing
        val farthest = samples.maxOf { GeoMath.distanceMeters(taipei, it.point) }
        assertTrue("farthest $farthest", farthest in (100.0 - tolerance)..100.5)
        val outbound = samples.first().bearingDegrees
        assertEquals(90.0, outbound, 1.0)
        val inbound = samples.last().bearingDegrees
        assertEquals(270.0, inbound, 1.0)
    }

    @Test
    fun sameSeedGivesSameTrack() {
        fun run() = RandomWalkDrift(taipei, 30.0, random = Random(99)).let { e -> List(100) { e.next(dt) } }
        assertEquals(run(), run())
    }

    @Test
    fun smallAndLargeStepsGiveSimilarSpread() {
        fun spread(step: Double, count: Int): Double {
            val e = StationaryDrift(taipei, sigmaMeters = 3.0, random = Random(11))
            return List(count) { GeoMath.distanceMeters(taipei, e.next(step).point) }.average()
        }
        assertEquals(spread(0.5, 40_000), spread(5.0, 40_000), 0.8)
    }

    @Test
    fun invalidArgumentsAreRejected() {
        assertThrowsIae { StationaryDrift(taipei, sigmaMeters = -1.0) }
        assertThrowsIae { RandomWalkDrift(taipei, 0.0) }
        assertThrowsIae { RoutePatrolDrift(listOf(taipei)) }
        assertThrowsIae { RoutePatrolDrift(listOf(taipei, taipei)) }
        assertThrowsIae { StationaryDrift(taipei).next(0.0) }
        assertThrowsIae { StationaryDrift(taipei).next(Double.NaN) }
    }

    private fun assertThrowsIae(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected IllegalArgumentException")
    }
}
