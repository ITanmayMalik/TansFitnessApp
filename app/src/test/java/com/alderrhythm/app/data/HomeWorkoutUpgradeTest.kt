package com.alderrhythm.app.data

import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.AlderPlanEngine
import org.junit.Assert.*
import org.junit.Test

class HomeWorkoutUpgradeTest {
    private val homePlan = AlderPlanEngine().weekly(Profile(), emptyList()).days.first()

    @Test
    fun gymDraftBecomesPartialHistoryWithoutLosingLoggedSets() {
        val gymExercise = homePlan.exercises.first().copy(
            exercise = homePlan.exercises.first().exercise.copy(id = "machine-press"),
        )
        val plan = homePlan.copy(exercises = listOf(gymExercise) + homePlan.exercises.drop(1))
        val log = SetLog(0, gymExercise.exercise, gymExercise.load, 6, 5, 110)
        val draft = Workout("legacy", 100, plan, CheckIn(), listOf(log))
        val updated = archiveGymWorkout(draft, 120)

        assertEquals(draft.sets, updated.sets)
        assertEquals(draft.plan, updated.plan)
        assertEquals(120L, updated.finishedAt)
        assertTrue(updated.endedEarly)
        assertEquals(updated, archiveGymWorkout(updated, 130))
    }

    @Test
    fun homeDraftContinuesAndCompletedHistoryIsPreserved() {
        val draft = Workout("home", 100, homePlan, CheckIn())
        assertEquals(draft, archiveGymWorkout(draft, 120))
        val history = draft.copy(finishedAt = 110)
        assertEquals(history, archiveGymWorkout(history, 130))
    }
}
