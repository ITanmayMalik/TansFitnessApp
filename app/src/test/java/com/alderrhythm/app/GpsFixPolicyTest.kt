package com.alderrhythm.app

import org.junit.Assert.*
import org.junit.Test

class GpsFixPolicyTest {
    @Test fun aCoarseFixPositionsTheMapWhileDistanceWaitsForAccuracy() {
        assertTrue(GpsFixPolicy.canShow(1000, 41.3f))
        assertFalse(GpsFixPolicy.canRecord(1000, 41.3f, true))
        assertTrue(GpsFixPolicy.canRecord(1000, 12f, true))
    }

    @Test fun standingStillNeedsABiggerStepThanMoving() {
        assertEquals(3f, GpsFixPolicy.minimumStepMeters(4f, 5f), 0f)
        assertEquals(8f, GpsFixPolicy.minimumStepMeters(8f, 0.1f), 0f)
        assertEquals(15f, GpsFixPolicy.minimumStepMeters(15f, null), 0f)
    }

    @Test fun networkPositionsAreOnlyRecordedWithoutASatelliteReceiver() {
        assertTrue(GpsFixPolicy.trusts(satellite = true, satellitesAvailable = true))
        assertFalse(GpsFixPolicy.trusts(satellite = false, satellitesAvailable = true))
        assertTrue(GpsFixPolicy.trusts(satellite = false, satellitesAvailable = false))
    }

    @Test fun cachedFixesCanPositionTheMapWithoutAddingOldRoutePoints() {
        assertTrue(GpsFixPolicy.canShow(30_000, 10f))
        assertFalse(GpsFixPolicy.canRecord(30_000, 10f, true))
        assertFalse(GpsFixPolicy.canRecord(1000, 10f, false))
        assertFalse(GpsFixPolicy.canShow(61_000, 10f))
        assertFalse(GpsFixPolicy.canShow(-1, 10f))
        assertFalse(GpsFixPolicy.canShow(0, Float.NaN))
        assertFalse(GpsFixPolicy.canShow(0, null))
    }
}
