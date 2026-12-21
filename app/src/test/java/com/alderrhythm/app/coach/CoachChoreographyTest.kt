package com.alderrhythm.app.coach

import com.alderrhythm.app.domain.Machine
import com.alderrhythm.app.engine.Gear
import com.alderrhythm.app.engine.movements
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachChoreographyTest {

    @Test
    fun counterPushupKeepsStraightLegsAndPlantedHands() {
        val routine = requireNotNull(CoachCatalog.find("incline-push"))
        val first = CoachCatalog.sample(routine, 0f).pose
        (0..20).forEach { step ->
            val pose = CoachCatalog.sample(routine, step / 20f).pose
            assertTrue(pose.pelvis.distanceTo(pose.ankleL) >= BodyModel.LEG_REACH - 0.005f)
            assertTrue(first.ankleL.distanceTo(pose.ankleL) < 0.005f)
            assertTrue(first.handL.distanceTo(pose.handL) < 0.005f)
        }
    }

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
    fun referencePreviewsRequireTheSameExercise() {
        assertEquals("pushup", CoachCatalog.findExact("reference-1", "Push-up")?.exerciseId)
        assertNull(CoachCatalog.findExact("reference-2", "Suspended push-up with feet on a ball"))
    }

    @Test
    fun referenceOnlyRoutinesHaveDistinctMotion() {
        val ids = listOf("Air_Bike", "Shoulder_Raise", "Ankle_Circles")
        val samples = ids.map { id ->
            val routine = requireNotNull(CoachCatalog.findExact(id, id))
            (0..20).map { CoachCatalog.sample(routine, it / 20f).pose.allLandmarks() }
        }
        assertEquals(ids.size, samples.distinct().size)
        assertTrue(samples.all { frames -> frames.distinct().size >= 4 })
        assertTrue(samples.flatten().flatten().all { it.x in 0f..1f && it.y in 0f..1f })
    }

    @Test
    fun progressiveRoutinesKeepTheRightPointsOfContact() {
        fun sample(id: String, phase: Float) = CoachCatalog.sample(requireNotNull(CoachCatalog.find(id)), phase).pose
        val splitStart = sample("split-squat", 0f)
        val splitBottom = sample("split-squat", 0.5f)
        assertEquals(CoachProp.NONE, CoachCatalog.find("split-squat")?.prop)
        assertTrue(splitStart.ankleL.distanceTo(splitBottom.ankleL) < 0.005f)
        assertTrue(splitStart.ankleR.distanceTo(splitBottom.ankleR) < 0.005f)
        assertTrue(splitBottom.kneeR.y > splitStart.kneeR.y + 0.06f)

        val bridge = sample("single-leg-bridge", 0.5f)
        assertTrue(bridge.ankleR.y < bridge.ankleL.y - 0.15f)
        val press = sample("standing-press", 0.5f)
        assertEquals(CoachProp.NONE, CoachCatalog.find("standing-press")?.prop)
        assertTrue(press.handL.y < press.head.y && press.handR.y < press.head.y)
        assertTrue(sample("barbell-deadlift", 0.5f).handL.y < sample("barbell-deadlift", 0f).handL.y - 0.20f)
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
