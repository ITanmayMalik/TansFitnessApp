package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RestRulesTest {
    private val profile = Profile(experience = Experience.REGULAR)

    private fun rx(id: String, sets: Int = 3, minimum: Int = 8, maximum: Int = 10, load: Load = Load()): Prescription {
        val exercise = requireNotNull(plannableMovementById(id)) { id }.exercise
        return Prescription(exercise, load, listOf(load), sets, minimum, maximum)
    }

    @Test
    fun effortLevelsCoverOneToFive() {
        assertEquals(listOf(1, 1, 2, 3, 4, 5), listOf(0.0, 1.5, 2.0, 4.0, 5.0, 7.0).map(::effortLevel))
        assertEquals(1, profile.effortFor(rx("cooldown-stretch", minimum = 30, maximum = 30)))
        val bar = Load(LoadKind.BARBELL, 40_000)
        assertEquals(5, profile.effortFor(rx("barbell-deadlift", load = bar)))
    }

    @Test
    fun restDependsOnTheMovement() {
        val bar = Load(LoadKind.BARBELL, 40_000)
        assertEquals(120, profile.restSecondsFor(rx("barbell-deadlift", load = bar)))
        assertEquals(90, profile.restSecondsFor(rx("pushup")))
        assertEquals(60, profile.restSecondsFor(rx("dumbbell-curl", load = Load(LoadKind.DUMBBELL, 5_000, 2))))
        assertTrue(profile.restSecondsFor(rx("plank", minimum = 30, maximum = 30)) in 30..60)
        assertEquals(10, profile.restSecondsFor(rx("cooldown-stretch")))
        assertTrue(profile.restSecondsFor(rx("warmup-march")) in 10..15)
        assertTrue(profile.restSecondsFor(rx("walk", minimum = 300, maximum = 300)) in 30..90)
        // Strength never drops below a minute, even for light, high-rep work.
        assertEquals(60, Profile().restSecondsFor(rx("wall-press", minimum = 15, maximum = 15)))
    }

    @Test
    fun plannedTimeCountsRestsBetweenSetsAndOneChangeover() {
        val squat = rx("chair-stand").copy(restSeconds = 90)
        val work = squat.workSeconds()
        assertEquals(3 * work + 2 * 90 + CHANGEOVER_SECONDS, squat.plannedSeconds())
        assertEquals(squat.plannedSeconds() * 2 - CHANGEOVER_SECONDS, listOf(squat, squat).plannedSeconds())
    }

    @Test
    fun everyScreenScalesRestByThePreferenceTheSameWay() {
        val squat = rx("chair-stand").copy(restSeconds = 90)
        assertEquals(90, squat.restAfterSet(60))
        assertEquals(60, squat.restAfterSet(30))
        assertEquals(LONGEST_REST_SECONDS, squat.restAfterSet(120))
        assertEquals(45, rx("plank", minimum = 30, maximum = 30).copy(restSeconds = 45).restAfterSet(60))
        assertEquals(listOf(squat).plannedSeconds(), listOf(squat).plannedSeconds(60))
        assertEquals(listOf(squat).plannedSeconds() - 60, listOf(squat).plannedSeconds(30))
    }

    @Test
    fun shortSessionsDropSetsInsteadOfCuttingRest() {
        val exercises = AlderPlanEngine().weekly(
            Profile(experience = Experience.REGULAR, minutesPerSession = 5), emptyList(),
        ).days.flatMap { it.exercises }
        val strength = exercises.filter { it.exercise.focus in setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL) }
        assertTrue(strength.isNotEmpty())
        assertTrue(strength.all { it.sets == 1 && requireNotNull(it.restSeconds) >= 60 })
    }

    @Test
    fun homeGymHasADefaultWeightStack() {
        assertEquals(15, defaultHomeGymStack.size)
        assertEquals(WeightUnit.LB.toGrams(150.0), defaultHomeGymStack.last())
    }
}
