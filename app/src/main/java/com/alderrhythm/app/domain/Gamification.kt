package com.alderrhythm.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** User's original Mapbox Faded style (never Faded-copy). */
const val MAPBOX_FADED_STYLE_URI = "mapbox://styles/tanmaymalik/cmwn3afx4002m01sr80u4bzdl"

enum class BadgeId {
    FIRST_RHYTHM,
    STRENGTH_BUILDER,
    STEP_EXPLORER,
    OUTDOOR_RIDER,
    SEVEN_SESSION_MILESTONE,
    BALANCED_WEEK,
    FIVE_MIN_SPARK,
    THOUSAND_POINT_CLUB,
}

data class BadgeProgress(
    val id: BadgeId,
    val title: String,
    val subtitle: String,
    val unlocked: Boolean,
    val current: Int,
    val target: Int,
)

data class PointsSummary(
    val totalPoints: Int,
    val weeklyPoints: Int,
    val weeklyTarget: Int,
    val level: Int,
    val levelTitle: String,
    val nextLevelPoints: Int,
    val levelFloorPoints: Int,
)

data class DayActivityBar(
    val isoDate: String,
    val dayNumber: String,
    val label: String,
    val caloriesBurned: Int,
    val steps: Int,
    val minutes: Int,
    val active: Boolean,
)

object GamificationEngine {
    const val POINTS_PER_SET = 15
    const val POINTS_PER_WORKOUT = 60
    const val POINTS_PER_GPS = 50
    const val POINTS_HALF_STEP_GOAL = 25
    const val POINTS_FULL_STEP_GOAL = 50
    const val WEEKLY_POINTS_TARGET = 250

    fun defaultLocalCircle(): List<FollowerBuddy> = listOf(
        FollowerBuddy("buddy-sarah", "Sarah Jay", "Walking partner", "SJ", weeklyWorkouts = 4, weeklyCalories = 860),
        FollowerBuddy("buddy-maya", "Maya Patel", "Strength buddy", "MP", weeklyWorkouts = 3, weeklyCalories = 720),
        FollowerBuddy("buddy-lin", "Linnea Brooks", "Morning cyclist", "LB", weeklyWorkouts = 5, weeklyCalories = 1_120),
    )

    fun estimateWorkoutCalories(workout: Workout): Int {
        if (workout.sets.isEmpty()) return 0
        val setMinutes = (workout.sets.size * 1.4).coerceAtLeast(if (workout.finishedAt != null) 3.0 else 0.0)
        val minutes = if (workout.endedEarly && workout.sets.isNotEmpty()) {
            minOf(workout.plan.minutes.toDouble(), setMinutes)
        } else {
            workout.plan.minutes.toDouble()
        }
        val perMinute = if (workout.plan.lighter) 3.5 else 5.2
        return (minutes * perMinute).roundToInt().coerceAtLeast(0)
    }

    fun estimateGpsCalories(kind: GpsActivityKind, durationSeconds: Int, distanceMeters: Double): Int {
        val hours = durationSeconds.coerceAtLeast(0) / 3600.0
        val base = kind.met * 68.0 * hours
        val distanceBoost = (distanceMeters / 1000.0) * if (kind == GpsActivityKind.BIKE) 18.0 else 38.0
        return maxOf(base, distanceBoost).roundToInt().coerceAtLeast(0)
    }

    fun estimateStepCalories(steps: Int): Int = (steps.coerceAtLeast(0) * 0.038).roundToInt()

    fun haversineMeters(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(bLat - aLat)
        val dLon = Math.toRadians(bLon - aLon)
        val lat1 = Math.toRadians(aLat)
        val lat2 = Math.toRadians(bLat)
        val h = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(lat1) * cos(lat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        return 2.0 * r * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    }

    fun totalRouteMeters(points: List<GpsPoint>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until points.size) {
            if (points[i].startsSegment) continue
            sum += haversineMeters(points[i - 1].lat, points[i - 1].lon, points[i].lat, points[i].lon)
        }
        return sum
    }

    internal data class ActivityAward(val key: String, val finishedAt: Long, val points: Int)

    /** The first recorded workout or route completed on a local calendar day earns activity points. */
    internal fun activityAwards(state: FitnessState, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, ActivityAward> {
        val workouts = state.history.mapNotNull { workout ->
            workout.finishedAt?.takeIf { workout.sets.isNotEmpty() }?.let {
                ActivityAward("w-${workout.id}", it, POINTS_PER_WORKOUT + workout.sets.size * POINTS_PER_SET)
            }
        }
        val routes = state.gpsSessions.filter { it.durationSeconds > 0 || it.distanceMeters > 0 }.map {
            ActivityAward("g-${it.id}", it.savedAt ?: (it.startedAt + it.durationSeconds * 1000L), POINTS_PER_GPS)
        }
        return (workouts + routes).sortedWith(compareBy(ActivityAward::finishedAt, ActivityAward::key))
            .distinctBy { it.finishedAt.toLocalDate(zone) }.associateBy { it.finishedAt.toLocalDate(zone) }
    }

    private fun stepPoints(log: DailyWellnessLog): Int = when {
        log.steps >= log.stepGoal.coerceAtLeast(1) -> POINTS_FULL_STEP_GOAL
        log.steps >= 4_000 -> POINTS_HALF_STEP_GOAL
        else -> 0
    }

    fun pointsSummary(state: FitnessState, today: LocalDate = LocalDate.now()): PointsSummary {
        val week = today.minusDays(6)..today
        val activity = activityAwards(state)
        val total = activity.values.sumOf(ActivityAward::points) + state.dailyLogs.values.sumOf(::stepPoints)
        val weekly = activity.filterKeys { it in week }.values.sumOf(ActivityAward::points) +
            state.dailyLogs.values.filter { log -> runCatching { LocalDate.parse(log.isoDate) in week }.getOrDefault(false) }
                .sumOf(::stepPoints)

        val (level, title, floor, next) = when {
            total < 200 -> Quad(1, "Rising Starter", 0, 200)
            total < 500 -> Quad(2, "Steady Mover", 200, 500)
            total < 1_000 -> Quad(3, "Rhythm Builder", 500, 1_000)
            total < 2_000 -> Quad(4, "Strength Leader", 1_000, 2_000)
            else -> Quad(5, "Vitality Champion", 2_000, 3_500)
        }
        return PointsSummary(
            totalPoints = total,
            weeklyPoints = weekly,
            weeklyTarget = WEEKLY_POINTS_TARGET,
            level = level,
            levelTitle = title,
            nextLevelPoints = next,
            levelFloorPoints = floor,
        )
    }

    fun badges(state: FitnessState, today: LocalDate = LocalDate.now()): List<BadgeProgress> {
        val zone = ZoneId.systemDefault()
        val weekAgo = today.minusDays(6)
        val workouts = state.history.filter { it.sets.isNotEmpty() }
        val totalSessions = workouts.size + state.gpsSessions.size
        val totalStrengthSets = (state.history + listOfNotNull(state.draft)).sumOf { it.sets.size }
        val bestSteps = state.dailyLogs.values.maxOfOrNull { it.steps } ?: 0
        val points = pointsSummary(state, today).totalPoints
        val activeDaysThisWeek = (workouts.mapNotNull { it.finishedAt } + state.gpsSessions.map { it.startedAt })
            .map { it.toLocalDate(zone) }.distinct().count { !it.isBefore(weekAgo) && !it.isAfter(today) }
        val hasShortSession = workouts.any { it.plan.minutes <= 10 }

        return listOf(
            BadgeProgress(
                BadgeId.FIRST_RHYTHM,
                "First Rhythm",
                "Finish 1 workout or ride",
                unlocked = totalSessions >= 1,
                current = totalSessions.coerceAtMost(1),
                target = 1,
            ),
            BadgeProgress(
                BadgeId.STRENGTH_BUILDER,
                "Strength Builder",
                "Log 20 sets total",
                unlocked = totalStrengthSets >= 20,
                current = totalStrengthSets.coerceAtMost(20),
                target = 20,
            ),
            BadgeProgress(
                BadgeId.STEP_EXPLORER,
                "Step Explorer",
                "Reach 5,000 steps in a day",
                unlocked = bestSteps >= 5_000,
                current = bestSteps.coerceAtMost(5_000),
                target = 5_000,
            ),
            BadgeProgress(
                BadgeId.OUTDOOR_RIDER,
                "Outdoor Explorer",
                "Track 1 GPS walk or ride",
                unlocked = state.gpsSessions.isNotEmpty(),
                current = state.gpsSessions.size.coerceAtMost(1),
                target = 1,
            ),
            BadgeProgress(
                BadgeId.SEVEN_SESSION_MILESTONE,
                "7-Session Milestone",
                "Log 7 sessions total",
                unlocked = totalSessions >= 7,
                current = totalSessions.coerceAtMost(7),
                target = 7,
            ),
            BadgeProgress(
                BadgeId.BALANCED_WEEK,
                "Balanced Week",
                "3 active days in a week",
                unlocked = activeDaysThisWeek >= 3,
                current = activeDaysThisWeek.coerceAtMost(3),
                target = 3,
            ),
            BadgeProgress(
                BadgeId.FIVE_MIN_SPARK,
                "Quick Spark",
                "Complete a quick session",
                unlocked = hasShortSession,
                current = if (hasShortSession) 1 else 0,
                target = 1,
            ),
            BadgeProgress(
                BadgeId.THOUSAND_POINT_CLUB,
                "1,000-Point Club",
                "Earn 1,000 vitality pts",
                unlocked = points >= 1_000,
                current = points.coerceAtMost(1_000),
                target = 1_000,
            ),
        )
    }

    fun caloriesBurnedOnDate(state: FitnessState, isoDate: String): Int {
        val date = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return 0
        val zone = ZoneId.systemDefault()
        val workoutKcal = state.history.filter { it.finishedAt?.toLocalDate(zone) == date }
            .sumOf(::estimateWorkoutCalories)
        val draftKcal = state.draft?.takeIf { it.startedAt.toLocalDate(zone) == date && it.sets.isNotEmpty() }
            ?.let { (it.sets.size * 7) } ?: 0
        val gpsKcal = state.gpsSessions.filter { it.startedAt.toLocalDate(zone) == date }
            .sumOf { it.caloriesBurned }
        val log = state.dailyLogs[isoDate]
        val stepKcal = estimateStepCalories(log?.steps ?: 0)
        return workoutKcal + draftKcal + gpsKcal + stepKcal + (log?.manualBurnBonus ?: 0)
    }

    fun lastSevenDays(state: FitnessState, today: LocalDate = LocalDate.now()): List<DayActivityBar> {
        val zone = ZoneId.systemDefault()
        return (6 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            val iso = day.toString()
            val kcal = caloriesBurnedOnDate(state, iso)
            val steps = state.dailyLogs[iso]?.steps ?: 0
            val workoutMinutes = state.history.filter { it.finishedAt?.toLocalDate(zone) == day }
                .sumOf { it.activeMinutes() }
            val gpsMinutes = state.gpsSessions.filter { it.startedAt.toLocalDate(zone) == day }
                .sumOf { it.durationSeconds / 60 }
            val shortLabel = day.dayOfWeek.name.take(1)
            DayActivityBar(
                isoDate = iso,
                dayNumber = day.dayOfMonth.toString(),
                label = shortLabel,
                caloriesBurned = kcal,
                steps = steps,
                minutes = workoutMinutes + gpsMinutes,
                active = kcal > 0 || steps > 0 || day == today,
            )
        }
    }

    private fun Long.toLocalDate(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
