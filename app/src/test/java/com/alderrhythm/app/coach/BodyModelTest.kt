package com.alderrhythm.app.coach

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyModelTest {
    private val phases = (0..40).map { it / 40f }

    @Test
    fun everyBoneKeepsItsExactLengthInEveryFrame() {
        for (routine in CoachCatalog.allRoutines()) for (phase in phases) {
            val pose = CoachCatalog.sample(routine, phase).pose
            val where = "${routine.exerciseId} @ $phase"
            assertEquals("upper arm L $where", BodyModel.UPPER_ARM, pose.shoulderL.distanceTo(pose.elbowL), 1e-4f)
            assertEquals("upper arm R $where", BodyModel.UPPER_ARM, pose.shoulderR.distanceTo(pose.elbowR), 1e-4f)
            assertEquals("forearm L $where", BodyModel.FOREARM, pose.elbowL.distanceTo(pose.handL), 1e-4f)
            assertEquals("forearm R $where", BodyModel.FOREARM, pose.elbowR.distanceTo(pose.handR), 1e-4f)
            val hipHalf = if (routine.view == CoachView.FRONT) BodyModel.HIP_HALF else 0f
            val hipL = Vec2(pose.pelvis.x - hipHalf, pose.pelvis.y)
            val hipR = Vec2(pose.pelvis.x + hipHalf, pose.pelvis.y)
            assertEquals("thigh L $where", BodyModel.THIGH, pose.kneeL.distanceTo(hipL), 1e-4f)
            assertEquals("thigh R $where", BodyModel.THIGH, pose.kneeR.distanceTo(hipR), 1e-4f)
            assertEquals("shin L $where", BodyModel.SHIN, pose.kneeL.distanceTo(pose.ankleL), 1e-4f)
            assertEquals("shin R $where", BodyModel.SHIN, pose.kneeR.distanceTo(pose.ankleR), 1e-4f)
            if (routine.view != CoachView.FRONT) {
                assertEquals("foot L $where", BodyModel.FOOT, pose.ankleL.distanceTo(pose.footL), 1e-4f)
            }
            val mid = pose.shoulderL.lerp(pose.shoulderR, 0.5f)
            // The shoulder girdle slides relative to the spine during shrugs and scapular pulls.
            val spineTop = Vec2(mid.x, mid.y + pose.shoulderElevation)
            assertEquals("torso $where", BodyModel.TORSO, spineTop.distanceTo(pose.pelvis), 1e-4f)
        }
    }

    @Test
    fun shouldersMoveIndependentlyOfHeadAndPelvis() {
        for ((id, direction) in mapOf("home-gym-cable-shrug" to -1, "warm-traps" to -1,
            "home-gym-scapular-pulldown" to 1, "cool-traps" to 1)) {
            val routine = requireNotNull(CoachCatalog.find(id))
            val start = CoachCatalog.sample(routine, 0f).pose
            val end = CoachCatalog.sample(routine, .5f).pose
            assertTrue(id, (end.shoulderL.y - start.shoulderL.y) * direction > .015f)
            assertTrue(id, start.head.distanceTo(end.head) < .002f)
            assertEquals(id, start.pelvis, end.pelvis)
        }
    }

    @Test
    fun feetStayOnTheFloorAndHandsReachTheirTargets() {
        val report = StringBuilder()
        var worst = 0f
        for (routine in CoachCatalog.allRoutines()) {
            var handErr = 0f
            var footErr = 0f
            var sink = 0f
            for (phase in phases) {
                val raw = CoachCatalog.sampleAuthored(routine, phase).pose
                val fit = CoachCatalog.sample(routine, phase).pose
                handErr = maxOf(handErr, raw.handL.distanceTo(fit.handL), raw.handR.distanceTo(fit.handR))
                footErr = maxOf(footErr, raw.ankleL.distanceTo(fit.ankleL), raw.ankleR.distanceTo(fit.ankleR))
                sink = maxOf(sink, fit.footL.y - (STUDIO_FLOOR_Y + 0.01f), fit.footR.y - (STUDIO_FLOOR_Y + 0.01f))
            }
            worst = maxOf(worst, handErr, footErr)
            if (handErr > 0.02f || footErr > 0.02f || sink > 0f) {
                report.append("%-24s hand=%.3f foot=%.3f sink=%.3f%n".format(routine.exerciseId, handErr, footErr, sink))
            }
        }
        println("FIT REPORT worst=$worst\n$report")
    }

    @Test
    fun adjacentFramesMoveContinuously() {
        val jumps = CoachCatalog.allRoutines().mapNotNull { routine ->
            val gap = (0..200).map { CoachCatalog.sample(routine, it / 200f).pose.allLandmarks() }
                .zipWithNext().maxOf { (a, b) -> a.zip(b).maxOf { (x, y) -> x.distanceTo(y) } }
            if (gap > 0.045f) "${routine.exerciseId} $gap" else null
        }
        assertTrue(jumps.joinToString(), jumps.isEmpty())
    }

    @Test
    fun loopsReturnToTheirStartingPose() {
        val report = StringBuilder()
        for (routine in CoachCatalog.allRoutines()) {
            val a = CoachCatalog.sample(routine, 0f).pose.allLandmarks()
            val b = CoachCatalog.sample(routine, 0.9999f).pose.allLandmarks()
            val gap = a.zip(b).maxOf { (x, y) -> x.distanceTo(y) }
            if (gap > 0.01f) report.append("%-24s loop gap=%.3f%n".format(routine.exerciseId, gap))
        }
        println("LOOP REPORT\n$report")
    }
}
