package com.alderrhythm.app.ui

import com.alderrhythm.app.domain.*
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarStatusTest {
    private val date = LocalDate.of(2027, 1, 2)
    private val noon = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun workout(exerciseId: String, endedEarly: Boolean): Workout {
        val exercise = Exercise(exerciseId, "Move", Focus.MOBILITY, "Move.")
        return Workout(
            "w", noon, SessionPlan(0, "Some session", 10, listOf(Prescription(exercise, Load(), listOf(Load()), 1, 5, 5))),
            CheckIn(), sets = listOf(SetLog(0, exercise, Load(), 5, 5, noon)), finishedAt = noon, endedEarly = endedEarly,
        )
    }

    @Test
    fun anyTrainingMarksTheDay() {
        assertNull(trainedStatus(emptyList(), date))
        assertEquals("Partly done", trainedStatus(listOf(workout("squat", true)), date))
        assertEquals("Done", trainedStatus(listOf(workout("squat", false)), date))
        assertNull(trainedStatus(listOf(workout("squat", false)), date.minusDays(1)))
    }

    @Test
    fun anActivityAddedByHandDoesNotCompleteAPlannedSession() {
        val yoga = workout(PAST_ACTIVITY_PREFIX + "yoga", false)
        assertEquals(emptySet<Int>(), completedPlanDays(listOf(yoga), date))
        assertEquals("Done", trainedStatus(listOf(yoga), date))
        assertEquals(setOf(0), completedPlanDays(listOf(workout("squat", false)), date))
    }
}
