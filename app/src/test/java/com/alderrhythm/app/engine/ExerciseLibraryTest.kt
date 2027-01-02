package com.alderrhythm.app.engine

import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.domain.*
import org.junit.Assert.*
import org.junit.Test

class ExerciseLibraryTest {
    @Test fun everyStationHasWeightedRepsAndAnExactDemo() {
        val ids = homeGymMovements.map { it.exercise.id }
        assertEquals(ids.size, ids.distinct().size)
        for (station in listOf("lat-pulldown", "chest-press", "butterfly", "seated-row", "preacher-curl", "leg-extension", "leg-curl")) {
            assertTrue(station, "home-gym-$station" in ids)
        }
        for (move in homeGymMovements) {
            val id = move.exercise.id
            assertEquals(id, Machine.HOME_GYM, move.machine)
            assertEquals(id, Gear.MACHINE, move.gear)
            assertEquals(id, MovementRole.MAIN, move.role)
            assertEquals(id, TargetUnit.REPS, move.exercise.targetUnit)
            checkEntry(move, ScalingType.WEIGHTED)
        }
        for (suffix in listOf("side-bend", "seated-crunch", "rope-crunch", "wood-chop", "high-chop")) {
            val move = homeGymMovements.single { it.exercise.id == "home-gym-$suffix" }
            assertTrue(suffix, move.spinalBending && Joint.BACK in move.joints)
        }
    }

    @Test fun bothPhasesCoverTheWholeBodyWithoutWeights() {
        val groups = setOf("chest", "back", "lats", "shoulders", "biceps", "triceps", "wrists",
            "core", "glutes", "quads", "hamstrings", "hips", "adductors", "calves",
            "neck", "traps", "obliques", "lower-back", "abductors")
        for ((prefix, phase) in listOf("warm" to SessionPhase.WARM_UP, "cool" to SessionPhase.COOL_DOWN)) {
            for (group in groups) {
                val id = "$prefix-$group"
                val move = mobilityDrills.single { it.exercise.id == id }
                assertEquals(id, phase, sessionPhase(move.exercise))
                assertEquals(id, TargetUnit.SECONDS, move.exercise.targetUnit)
                assertEquals(id, Gear.NONE, move.gear)
                assertTrue(id, move.machine == null && !move.requiresBench && !move.impact && move.beginnerFriendly)
                assertNotEquals(id, "Joints & Mobility", targetMusclesLabel(move.exercise))
                checkEntry(move, ScalingType.MOBILITY)
            }
        }
    }

    private fun checkEntry(move: Movement, scaling: ScalingType) {
        val id = move.exercise.id
        assertTrue(id, move in planPool && HomeTraining.canPlan(id))
        assertEquals(id, move, plannableMovementById(id))
        assertTrue(id, move.joints.isNotEmpty() && move.exercise.directions.isNotBlank())
        val rating = requireNotNull(ExerciseDifficultyCatalog.find(id)) { id }
        assertEquals(id, scaling, rating.type)
        assertTrue(id, rating.base in rating.minimum..rating.maximum)
        assertEquals(id, move.exercise.name, CoachCatalog.find(id)?.title)
    }
}
