package com.alderrhythm.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetEditTest {
    private val squat = Exercise("squat", "Squat", Focus.LOWER_BODY, "Bend and stand.")
    private fun log(slot: Int, amount: Int) = SetLog(slot, squat, Load(), amount, 5, amount.toLong())
    private val workout = Workout(
        "w", 1L, SessionPlan(0, "Test", 10, emptyList()), CheckIn(),
        sets = listOf(log(0, 8), log(1, 9), log(0, 10)),
    )

    @Test
    fun removesOnlyTheChosenSetOfAnExercise() {
        assertEquals(listOf(8, 9), workout.withoutSet(0, 1).sets.map { it.amount })
        assertEquals(listOf(9, 10), workout.withoutSet(0, 0).sets.map { it.amount })
        assertEquals(workout, workout.withoutSet(0, 2))
        assertEquals(workout, workout.withoutSet(0, -1))
    }

    @Test
    fun correctsASetInPlace() {
        assertEquals(listOf(8, 9, 12), workout.withSet(0, 1) { it.copy(amount = 12) }.sets.map { it.amount })
        assertEquals(10, workout.loggedSet(0, 1)?.amount)
        assertNull(workout.loggedSet(2, 0))
    }

    @Test
    fun blankNoteRemovesIt() {
        val noted = Profile().withExerciseNote("squat", "  Seat on 3  ")
        assertEquals("Seat on 3", noted.exerciseNotes["squat"])
        assertNull(noted.withExerciseNote("squat", " ").exerciseNotes["squat"])
        assertEquals(MAX_NOTE_CHARS, Profile().withExerciseNote("squat", "a".repeat(900)).exerciseNotes["squat"]?.length)
    }
}
