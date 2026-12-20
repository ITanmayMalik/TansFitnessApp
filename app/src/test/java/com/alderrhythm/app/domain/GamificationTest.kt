package com.alderrhythm.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamificationTest {

    @Test
    fun routeDistanceSkipsTheGapBetweenPausedSegments() {
        val start = GpsPoint(41.0, -87.0, 1_000L)
        val pause = GpsPoint(41.001, -87.0, 60_000L)
        val resume = GpsPoint(42.0, -87.0, 120_000L, startsSegment = true)
        val finish = GpsPoint(42.001, -87.0, 180_000L)
        val recorded = GamificationEngine.totalRouteMeters(listOf(start, pause)) +
            GamificationEngine.totalRouteMeters(listOf(resume, finish))
        assertEquals(recorded, GamificationEngine.totalRouteMeters(listOf(start, pause, resume, finish)), 0.01)
    }

    @Test
    fun mapboxStyleUsesOriginalFadedAndNeverFadedCopy() {
        assertEquals("mapbox://styles/tanmaymalik/cmwn3afx4002m01sr80u4bzdl", MAPBOX_FADED_STYLE_URI)
        assertFalse(MAPBOX_FADED_STYLE_URI.contains("copy", ignoreCase = true))
    }

    @Test
    fun pointsBadgesCaloriesAndHaversineDistanceCalculateCorrectly() {
        val today = LocalDate.now()
        val p1 = GpsPoint(41.8827, -87.6233, 1_000L)
        val p2 = GpsPoint(41.8917, -87.6233, 60_000L) // ~1.00 km north
        val meters = GamificationEngine.totalRouteMeters(listOf(p1, p2))
        assertTrue("Expected ~1000m, got $meters", meters in 950.0..1050.0)

        val ride = GpsSession(
            id = "ride-1",
            kind = GpsActivityKind.BIKE,
            title = "Bike ride",
            startedAt = System.currentTimeMillis(),
            durationSeconds = 1_200,
            distanceMeters = meters * 4.0,
            caloriesBurned = GamificationEngine.estimateGpsCalories(GpsActivityKind.BIKE, 1_200, meters * 4.0),
            points = listOf(p1, p2),
        )
        val state = FitnessState(
            profile = Profile(),
            gpsSessions = listOf(ride),
            dailyLogs = mapOf(today.toString() to DailyWellnessLog(today.toString(), steps = 6_000, stepGoal = 5_000)),
        )
        val summary = GamificationEngine.pointsSummary(state, today)
        assertEquals(100, summary.totalPoints) // 50 GPS + 50 full step goal
        assertEquals(1, summary.level)

        val badges = GamificationEngine.badges(state, today).associateBy { it.id }
        assertTrue(badges.getValue(BadgeId.FIRST_RHYTHM).unlocked)
        assertTrue(badges.getValue(BadgeId.OUTDOOR_RIDER).unlocked)
        assertTrue(badges.getValue(BadgeId.STEP_EXPLORER).unlocked)
        assertFalse(badges.getValue(BadgeId.THOUSAND_POINT_CLUB).unlocked)
        assertTrue(GamificationEngine.caloriesBurnedOnDate(state, today.toString()) > ride.caloriesBurned)
    }
}
