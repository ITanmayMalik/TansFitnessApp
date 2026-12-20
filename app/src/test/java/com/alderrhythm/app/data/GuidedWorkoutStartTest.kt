package com.alderrhythm.app.data

import com.alderrhythm.app.domain.Equipment
import com.alderrhythm.app.domain.FitnessState
import com.alderrhythm.app.domain.HealthFlags
import com.alderrhythm.app.domain.Profile
import com.alderrhythm.app.domain.WeightStock
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.guidedQuickWorkouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidedWorkoutStartTest {
    private val engine = AlderPlanEngine()

    @Test
    fun startingMorningSparkRequiresSavedProfileWithClearance() {
        val pendingProfile = Profile(health = HealthFlags(cardiovascularConcern = true))
        val clearedProfile = pendingProfile.copy(health = pendingProfile.health.copy(cardiovascularCleared = true))
        val quick = guidedQuickWorkouts.first { it.id == "quick-5-spark" }
        val spark = requireNotNull(engine.buildGuidedSession(quick, clearedProfile, emptyList()))

        val missing = assertThrows(IllegalStateException::class.java) {
            FitnessState().validateGuidedPlan(spark, engine)
        }
        assertTrue(missing.message.orEmpty().contains("Save your profile"))
        val pending = assertThrows(IllegalStateException::class.java) {
            FitnessState(profile = pendingProfile).validateGuidedPlan(spark, engine)
        }
        assertTrue(pending.message.orEmpty().contains("clinician clearance"))
        assertEquals(spark, FitnessState(profile = clearedProfile).validateGuidedPlan(spark, engine))
    }

    @Test
    fun startingGuidedStrengthRejectsStaleEquipmentAndArbitraryPrescriptions() {
        val equipped = Profile(equipment = Equipment(dumbbells = listOf(WeightStock(2_000, 2))))
        val quick = guidedQuickWorkouts.first { it.id == "quick-10-bone" }
        val guided = requireNotNull(engine.buildGuidedSession(quick, equipped, emptyList()))
        val current = FitnessState(profile = equipped)

        assertTrue(guided.exercises.any { it.exercise.id == "dumbbell-stand" })
        assertEquals(guided, current.validateGuidedPlan(guided, engine))
        assertThrows(IllegalArgumentException::class.java) {
            FitnessState(profile = Profile()).validateGuidedPlan(guided, engine)
        }

        val altered = guided.copy(exercises = listOf(guided.exercises.first().copy(sets = 99)))
        assertThrows(IllegalArgumentException::class.java) {
            current.validateGuidedPlan(altered, engine)
        }
    }
}
