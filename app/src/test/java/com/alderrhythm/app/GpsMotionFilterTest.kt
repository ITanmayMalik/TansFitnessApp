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

    /** Walks a block with a right-angle turn while the GPS error drifts, as it does between buildings. */
    private fun walk(seed: Long): Triple<List<Pair<Double, Double>>, List<Pair<Double, Double>>, List<Pair<Double, Double>>> {
        val random = Random(seed)
        val filter = GpsMotionFilter()
        val raw = mutableListOf<Pair<Double, Double>>()
        val road = mutableListOf<Pair<Double, Double>>()
        val best = sortedMapOf<Long, GpsEstimate>()
        var driftE = 0.0
        var driftN = 0.0
        for (s in 0..200) {
            val heading = if (s < 100) 90.0 else 0.0
            val at = if (s < 100) 1.4 * s to 0.0 else 140.0 to 1.4 * (s - 100)
            driftE = driftE * 0.935 + random.nextGaussian() * 0.9
            driftN = driftN * 0.935 + random.nextGaussian() * 0.9
            val seen = at.first + driftE + random.nextGaussian() * 1.2 to at.second + driftN + random.nextGaussian() * 1.2
            road += at
            raw += seen
            filter.accept(GpsSample(lat(seen.second), lon(seen.first), 5f, s * 1000L, (1.4 + random.nextGaussian() * 0.25).toFloat(),
                ((heading + random.nextGaussian() * 20 + 360) % 360).toFloat(), 20f, 0.4f))
            best.putAll(filter.smoothed())
        }
        return Triple(road, raw, best.values.map { (it.lon + 113.5) * metersPerDegree * cos(53.5 * PI / 180) to (it.lat - 53.5) * metersPerDegree })
    }

    private fun turning(path: List<Pair<Double, Double>>): Double {
        val kept = path.fold(listOf(path[0])) { k, p -> if (hypot(p.first - k.last().first, p.second - k.last().second) >= 3) k + p else k }
        val headings = kept.zipWithNext { a, b -> kotlin.math.atan2(b.first - a.first, b.second - a.second) }
        return headings.zipWithNext { a, b -> kotlin.math.abs(Math.IEEEremainder(b - a, 2 * PI)) }.sum() * 180 / PI
    }

    @Test fun aDriftingSignalIsDrawnAsAWalkNotAZigzag() {
        var rawTurn = 0.0
        var smoothTurn = 0.0
        for (seed in 1L..8L) {
            val (road, raw, smooth) = walk(seed)
            assertEquals(raw.size, smooth.size)
            rawTurn += turning(raw) / 8
            smoothTurn += turning(smooth) / 8
            val worst = smooth.maxOf { p -> road.minOf { hypot(it.first - p.first, it.second - p.second) } }
            assertTrue("strayed $worst m from the road", worst < 8)
        }
        println("turning raw $rawTurn smooth $smoothTurn")
        assertTrue("raw $rawTurn smooth $smoothTurn", smoothTurn < rawTurn * 0.25)
    }

    @Test fun aCorrectionSlidesTheDotInsteadOfHopping() {
        val filter = GpsMotionFilter()
        for (s in 0..10) filter.accept(GpsSample(lat(0.0), lon(5.0 * s), 4f, s * 1000L, 5f, 90f))
        val before = requireNotNull(filter.shown(11_000))
        filter.accept(GpsSample(lat(6.0), lon(55.0), 4f, 11_000, 5f, 90f))
        val after = requireNotNull(filter.shown(11_000))
        assertTrue((after.lat - before.lat) * metersPerDegree < 0.05)
        assertEquals(requireNotNull(filter.at(16_000)).lat, requireNotNull(filter.shown(16_000)).lat, 1e-7)
    }

    @Test fun theFirstSatelliteFixReplacesARoughNetworkPosition() {
        val filter = GpsMotionFilter()
        filter.accept(GpsSample(lat(15.0), lon(0.0), 15f, 0, satellite = false))
        assertTrue(miss(requireNotNull(filter.accept(GpsSample(lat(0.0), lon(0.0), 5f, 1000, 1f))), 0.0, 0.0) < 0.01)
        assertEquals(setOf(1000L), filter.smoothed().keys)
    }
}
