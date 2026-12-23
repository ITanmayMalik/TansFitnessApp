package com.alderrhythm.app

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Test

class GpsMotionFilterTest {
    private val metersPerDegree = 6_371_000 * PI / 180
    private fun lat(north: Double) = 53.5 + north / metersPerDegree
    private fun lon(east: Double) = -113.5 + east / (metersPerDegree * cos(53.5 * PI / 180))
    private fun miss(e: GpsEstimate, east: Double, north: Double) =
        hypot((e.lon + 113.5) * metersPerDegree * cos(53.5 * PI / 180) - east, (e.lat - 53.5) * metersPerDegree - north)

    @Test fun positionAdvancesBetweenOneSecondFixes() {
        val filter = GpsMotionFilter()
        for (s in 0..10) filter.accept(GpsSample(lat(0.0), lon(5.0 * s), 4f, s * 1000L, 5f, 90f, speedAccuracyMps = 0.3f))
        var previous = -1.0
        for (tick in 0..9) {
            val e = requireNotNull(filter.at(10_000L + tick * 100))
            val east = (e.lon + 113.5) * metersPerDegree * cos(53.5 * PI / 180)
            assertTrue("tick $tick did not move forward", east > previous)
            assertTrue(miss(e, 50.0 + tick * 0.5, 0.0) < 1.0)
            previous = east
        }
        assertEquals(90.0, requireNotNull(filter.at(10_500)).bearingDeg!!, 3.0)
    }

    @Test fun filteredRideIsCloserToTheRoadThanRawFixes() {
        val filter = GpsMotionFilter()
        val random = Random(7)
        var raw = 0.0
        var filtered = 0.0
        for (s in 0..300) {
            val east = 5.0 * s
            val noisyEast = east + random.nextGaussian() * 4
            val noisyNorth = random.nextGaussian() * 4
            val e = filter.accept(GpsSample(lat(noisyNorth), lon(noisyEast), 6f, s * 1000L, 5f, 90f, speedAccuracyMps = 0.4f)) ?: continue
            if (s > 10) {
                raw += hypot(noisyEast - east, noisyNorth).let { it * it }
                filtered += miss(e, east, 0.0).let { it * it }
            }
        }
        assertTrue("raw ${sqrt(raw)} filtered ${sqrt(filtered)}", sqrt(filtered) < sqrt(raw) * 0.6)
    }

    @Test fun aVagueHeadingDoesNotBendAStraightRide() {
        val filter = GpsMotionFilter()
        for (s in 0..60) {
            val e = requireNotNull(filter.accept(GpsSample(lat(0.0), lon(5.0 * s), 5f, s * 1000L, 5f, 60f, 30f)))
            if (s > 10) assertTrue("off the road by ${miss(e, 5.0 * s, 0.0)} m", miss(e, 5.0 * s, 0.0) < 4.0)
        }
        // With no heading at all, direction still comes out of the positions themselves.
        filter.reset()
        for (s in 0..20) filter.accept(GpsSample(lat(0.0), lon(5.0 * s), 5f, s * 1000L, 5f))
        assertEquals(90.0, requireNotNull(filter.at(20_000)).bearingDeg!!, 2.0)
        assertTrue(miss(requireNotNull(filter.at(20_500)), 102.5, 0.0) < 1.0)
    }

    @Test fun oneWildFixIsIgnoredButARealMoveIsFollowed() {
        val filter = GpsMotionFilter()
        for (s in 0..5) filter.accept(GpsSample(lat(0.0), lon(0.0), 5f, s * 1000L, 0f))
        assertNull(filter.accept(GpsSample(lat(400.0), lon(0.0), 5f, 6000)))
        assertTrue(miss(requireNotNull(filter.at(6000)), 0.0, 0.0) < 1.0)
        assertNull(filter.accept(GpsSample(lat(400.0), lon(0.0), 5f, 7000)))
        assertTrue(miss(requireNotNull(filter.accept(GpsSample(lat(400.0), lon(0.0), 5f, 8000))), 0.0, 400.0) < 1.0)
    }

    @Test fun networkFixesNeverPullAGoodSatelliteTrack() {
        val filter = GpsMotionFilter()
        filter.accept(GpsSample(lat(0.0), lon(0.0), 5f, 0, 0f))
        assertNull(filter.accept(GpsSample(lat(15.0), lon(0.0), 15f, 1000, satellite = false)))
        assertNotNull(filter.accept(GpsSample(lat(15.0), lon(0.0), 15f, 9000, satellite = false)))
    }

    @Test fun lostSignalStopsPredictingInsteadOfDrifting() {
        val filter = GpsMotionFilter()
        for (s in 0..5) filter.accept(GpsSample(lat(0.0), lon(5.0 * s), 4f, s * 1000L, 5f, 90f))
        assertEquals(filter.at(7_000), filter.at(60_000))
        assertTrue(filter.isFresh(7_000))
        assertFalse(filter.isFresh(60_000))
        filter.reset()
        assertNull(filter.at(0))
    }
}
