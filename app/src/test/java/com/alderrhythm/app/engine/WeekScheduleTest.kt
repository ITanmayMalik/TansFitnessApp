package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekScheduleTest {
    private val engine = AlderPlanEngine()
    private val monday = LocalDate.of(2026, 12, 21)

    private fun week(profile: Profile) =
        WeekSchedule.week(profile, engine.weekly(profile, emptyList()).days, monday)

    @Test fun chosenDaysGetOneWorkoutEachAndOtherDaysAreRest() {
        val profile = Profile(daysPerWeek = 3, trainingDays = setOf(1, 3, 6))
        val days = week(profile)
        assertEquals(listOf(1, 0, 1, 0, 0, 1, 0), days.map { it.sessions.size })
        assertEquals(listOf(0, 1, 2), days.flatMap { it.sessions }.map { it.dayIndex })
    }

    @Test fun fourteenWorkoutsMeanTwoOnEveryDay() {
        val days = week(Profile(daysPerWeek = 14))
        assertEquals(List(7) { 2 }, days.map { it.sessions.size })
        days.forEach { assertTrue(it.sessions[0].title != it.sessions[1].title || it.sessions[0].exercises != it.sessions[1].exercises) }
    }

    @Test fun moreThanFourteenIsCappedAndNeedsEnoughDays() {
        assertEquals(14, WeekSchedule.clampSessions(30))
        assertEquals(7, WeekSchedule.minDaysFor(14))
        assertEquals(4, WeekSchedule.minDaysFor(7))
        // Too few picked days are topped up so every session still has a place.
        assertEquals(4, WeekSchedule.effectiveDays(Profile(daysPerWeek = 8, trainingDays = setOf(1, 2))).size)
        // Too many picked days are trimmed to the number of workouts.
        assertEquals(2, WeekSchedule.effectiveDays(Profile(daysPerWeek = 2, trainingDays = setOf(1, 2, 3, 4, 5))).size)
    }

    @Test fun challengingLevelBuildsRealGymSessionsThatVaryByDay() {
        val profile = Profile(
            experience = Experience.REGULAR, daysPerWeek = 4, minutesPerSession = 45, difficulty = 2,
            equipment = Equipment(
                dumbbells = listOf(WeightStock(8_000, 2), WeightStock(12_000, 2), WeightStock(16_000, 2)),
                bench = true, bands = setOf(BandStrength.MEDIUM),
            ),
        )
        val plan = engine.weekly(profile, emptyList()).days
        assertEquals(4, plan.size)
        val strength = plan.map { day -> day.exercises.filter { it.exercise.focus in setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL) } }
        strength.forEach { assertTrue("expected 3+ strength moves, got ${it.map { p -> p.exercise.id }}", it.size >= 3) }
        // Heavier, multi-set work than the gentle plan.
        assertTrue(strength.flatten().any { it.sets >= 3 })
        assertTrue(strength.flatten().any { it.load.grams != null && it.load.grams!! >= 12_000 })
        // Different days bring different movements.
        assertTrue(plan.map { d -> d.exercises.map { it.exercise.id } }.distinct().size == 4)
        // Not just the easiest beginner exercises.
        val ids = plan.flatMap { d -> d.exercises.map { it.exercise.id } }.toSet()
        assertTrue(ids.any { it in setOf("pushup", "split-squat", "dumbbell-bench", "dumbbell-rdl", "standing-press", "dumbbell-goblet-squat") })
    }

    @Test fun boneAndPelvicFlagsStillKeepSpinalBendingAndImpactOut() {
        val owned = Equipment(barbellGrams = 20_000, bench = true, dumbbells = listOf(WeightStock(10_000, 2)))
        val bone = Profile(experience = Experience.REGULAR, difficulty = 3, daysPerWeek = 3, health = HealthFlags(boneDensityConcern = true), equipment = owned)
        val ids = engine.weekly(bone, emptyList()).days.flatMap { d -> d.exercises.map { it.exercise.id } }
        assertTrue("barbell-deadlift" !in ids && "dumbbell-rdl" !in ids && "dumbbell-row" !in ids)
        val pelvic = bone.copy(health = HealthFlags(pelvicFloorSymptoms = true))
        assertTrue(engine.weekly(pelvic, emptyList()).days.flatMap { d -> d.exercises }.none { it.load.kind == LoadKind.BARBELL })
    }
}
