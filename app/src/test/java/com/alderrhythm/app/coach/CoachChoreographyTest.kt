package com.alderrhythm.app.coach

import com.alderrhythm.app.domain.Machine
import com.alderrhythm.app.engine.Gear
import com.alderrhythm.app.engine.movements
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachChoreographyTest {

    @Test
    fun everyHomeAndHistoricalMovementHasAnAnimatedCoachRoutine() {
        assertEquals(movements.size, CoachCatalog.allRoutines().size)
        for (movement in movements) {
            val routine = CoachCatalog.find(movement.exercise.id)
            assertNotNull("Missing coach routine for ${movement.exercise.id}", routine)
        }
        assertEquals(movements.size, CoachCatalog.allRoutines().size)
    }

    @Test
    fun all586ReferenceExercisesResolveToValidAnimatedCoachRoutines() {
        val assets = listOf(java.io.File("src/main/assets"), java.io.File("app/src/main/assets"))
            .first(java.io.File::isDirectory)
        val catalog = com.alderrhythm.app.catalog.ReferenceCatalog.read(
            java.io.File(assets, com.alderrhythm.app.catalog.ReferenceCatalog.ASSET_PATH).inputStream(),
        )
        assertEquals(586, catalog.size)
        val all = catalog.browse().flatMap { it.exercises }
        assertEquals(586, all.size)
        for (ex in all) {
            val routine = CoachCatalog.resolveForAnyExercise(ex.id, ex.name, ex.primaryMuscles, ex.equipment, ex.category)
            assertTrue("Missing keyframes for ${ex.id}", routine.keyframes.size >= 2)
            assertTrue("Missing title for ${ex.id}", routine.title.isNotBlank())
            val samples = (0 until 10).map { CoachCatalog.sample(routine, it / 10f).pose }
            val first = samples.first().allLandmarks()
            val maxMove = samples.maxOf { pose -> first.zip(pose.allLandmarks()).maxOf { (a, b) -> a.distanceTo(b) } }
            val breathDelta = samples.maxOf { it.chestExpansion } - samples.minOf { it.chestExpansion }
            assertTrue("${ex.id} animation must move (move=$maxMove, breath=$breathDelta)", maxMove > 0.012f || breathDelta > 0.015f)
        }
    }

    @Test
    fun everyRoutineHasValidKeyframesNonStaticMotionAndAccessibleCues() {
        val samplePhases = (0 until 20).map { it / 20f }
        for (routine in CoachCatalog.allRoutines()) {
            val id = routine.exerciseId
            assertTrue("$id should have >= 2 keyframes", routine.keyframes.size >= 2)
            assertTrue("$id cycleSeconds out of range: ${routine.cycleSeconds}", routine.cycleSeconds in 1.5f..8.0f)
            assertTrue("$id should have >= 2 form checklist cues", routine.formChecklist.size >= 2)
            assertTrue("$id should have non-blank a11y description", routine.accessibilityDescription.isNotBlank())
            routine.keyframes.forEach { kf ->
                assertTrue("$id has blank keyframe label", kf.label.isNotBlank())
                assertTrue("$id has blank keyframe cue", kf.cue.isNotBlank())
            }

            val samples = samplePhases.map { CoachCatalog.sample(routine, it) }
            samples.forEachIndexed { idx, sample ->
                assertTrue("$id stepIndex out of range", sample.stepIndex in 0 until sample.stepCount)
                sample.pose.allLandmarks().forEach { pt ->
                    assertTrue("$id landmark out of horizontal bounds at sample $idx: $pt", pt.x in 0.02f..0.98f)
                    assertTrue("$id landmark out of vertical bounds at sample $idx: $pt", pt.y in 0.02f..0.98f)
                }
            }

            // Ensure meaningful motion (not a static placeholder)
            val first = samples.first().pose.allLandmarks()
            val maxDisplacement = samples.maxOf { sample ->
                first.zip(sample.pose.allLandmarks()).maxOf { (a, b) ->
                    hypot(b.x - a.x, b.y - a.y)
                }
            }
            val minBreath = samples.minOf { it.pose.chestExpansion }
            val maxBreath = samples.maxOf { it.pose.chestExpansion }
            assertTrue(
                "$id must animate meaningfully (maxDisplacement=$maxDisplacement, breathDelta=${maxBreath - minBreath})",
                maxDisplacement > 0.012f || (maxBreath - minBreath) > 0.015f,
            )
        }
    }

    @Test
    fun coachEquipmentAndPropsMatchExerciseDefinitions() {
        for (movement in movements) {
            val routine = requireNotNull(CoachCatalog.find(movement.exercise.id))
            when (movement.gear) {
                Gear.DUMBBELL -> assertTrue(
                    movement.exercise.id,
                    routine.equipment == CoachEquipment.DUMBBELL_PAIR || routine.equipment == CoachEquipment.DUMBBELL_SINGLE,
                )
                Gear.KETTLEBELL -> assertEquals(movement.exercise.id, CoachEquipment.KETTLEBELL, routine.equipment)
                Gear.BARBELL -> assertEquals(movement.exercise.id, CoachEquipment.BARBELL, routine.equipment)
                Gear.BAND -> assertEquals(movement.exercise.id, CoachEquipment.RESISTANCE_BAND, routine.equipment)
                else -> Unit
            }
            if (movement.requiresBench) {
                assertEquals(movement.exercise.id, CoachProp.BENCH, routine.prop)
            }
            if (movement.machine == Machine.STATIONARY_BIKE) {
                assertEquals(CoachProp.STATIONARY_BIKE, routine.prop)
                val p0 = CoachCatalog.sample(routine, 0.0f).pose
                val p1 = CoachCatalog.sample(routine, 0.25f).pose
                val p2 = CoachCatalog.sample(routine, 0.5f).pose
                assertNotNull(p0.pedalAngleDeg)
                assertNotNull(p1.pedalAngleDeg)
                assertNotNull(p2.pedalAngleDeg)
                assertTrue(p0.ankleL.distanceTo(p2.ankleL) > 0.14f)
            }
        }
    }
}
