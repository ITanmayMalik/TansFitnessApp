package com.alderrhythm.app.coach

import com.alderrhythm.app.catalog.ReferenceCatalog
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ReferenceEquipmentRoutinesTest {
    @Test fun everyAuthoredEntryResolvesAndHasItsOwnVisibleSeamlessDemo() {
        val assets=listOf(File("src/main/assets"),File("app/src/main/assets")).first(File::isDirectory)
        val catalog=File(assets,ReferenceCatalog.ASSET_PATH).inputStream().use(ReferenceCatalog::read)
        val authored=referenceEquipmentRoutines()
        assertEquals(authored.size,authored.map { it.exerciseId }.toSet().size)
        val signatures=authored.map { routine ->
            val entry=requireNotNull(catalog.find(routine.exerciseId)) { routine.exerciseId }
            assertEquals(routine,CoachCatalog.findExact(entry.id,entry.name))
            assertTrue(routine.keyframes.zipWithNext().all { (a,b)->a.progress<b.progress })
            val samples=(0..80).map { CoachCatalog.sample(routine,it/80f).pose }
            assertTrue(routine.exerciseId,samples.distinct().size>12)
            assertTrue(routine.exerciseId,samples.flatMap { it.allLandmarks() }.all { it.x in .01f.. .99f&&it.y in .01f.. .99f })
            assertTrue(routine.exerciseId,samples.first().allLandmarks().zip(samples.last().allLandmarks())
                .all { (a,b)->a.distanceTo(b)<.0001f })
            assertEquals(routine.exerciseId,samples.first().gripAngleL,samples.last().gripAngleL,.0001f)
            assertEquals(routine.exerciseId,samples.first().gripAngleR,samples.last().gripAngleR,.0001f)
            samples.forEach { pose ->
                assertEquals(routine.exerciseId,BodyModel.UPPER_ARM*pose.upperArmProjectionL,pose.shoulderL.distanceTo(pose.elbowL),.0001f)
                assertEquals(routine.exerciseId,BodyModel.FOREARM*pose.forearmProjectionL,pose.elbowL.distanceTo(pose.handL),.0001f)
                assertEquals(routine.exerciseId,BodyModel.UPPER_ARM*pose.upperArmProjectionR,pose.shoulderR.distanceTo(pose.elbowR),.0001f)
                assertEquals(routine.exerciseId,BodyModel.FOREARM*pose.forearmProjectionR,pose.elbowR.distanceTo(pose.handR),.0001f)
            }
            listOf(routine.view,routine.equipment,routine.support,routine.bandAnchor,routine.anchorPoint,samples)
        }
        assertEquals("Visually identical demos",authored.size,signatures.distinct().size)
    }

    @Test fun forwardAndReverseLungesStepInOppositeDirections() {
        fun frames(id:String):Pair<CoachPose,CoachPose> {
            val routine=requireNotNull(CoachCatalog.find(id))
            return CoachCatalog.sample(routine,0f).pose to CoachCatalog.sample(routine,1f/3f).pose
        }
        val forward=frames("Dumbbell_Lunges")
        val reverse=frames("Dumbbell_Rear_Lunge")
        assertTrue(forward.second.ankleL.x>forward.first.ankleL.x+.10f)
        assertTrue(reverse.second.ankleR.x<reverse.first.ankleR.x-.10f)
        assertTrue(reverse.second.pelvis.x<reverse.first.pelvis.x)
    }

    @Test fun zottmanCurlTurnsAtTheTopAndLowersPronated() {
        val routine=requireNotNull(CoachCatalog.find("Zottman_Curl"))
        val curled=CoachCatalog.sample(routine,.25f).pose
        val turned=CoachCatalog.sample(routine,.50f).pose
        val lowered=CoachCatalog.sample(routine,.75f).pose
        assertEquals(0f,curled.gripAngleL,.001f)
        assertEquals(180f,turned.gripAngleL,.001f)
        assertEquals(180f,lowered.gripAngleL,.001f)
        assertTrue(curled.handL.distanceTo(turned.handL)<.001f)
        assertTrue(lowered.handL.y>turned.handL.y+.10f)
    }

    @Test fun shrugRaisesShouldersWithoutBendingArmsOrMovingTheHead() {
        listOf("Dumbbell_Shrug","Barbell_Shrug","Shoulder_Raise").forEach { id ->
            val routine=requireNotNull(CoachCatalog.find(id))
            val rest=CoachCatalog.sample(routine,0f).pose
            val raised=CoachCatalog.sample(routine,.5f).pose
            assertTrue(id,raised.shoulderL.y<rest.shoulderL.y-.025f)
            assertTrue(id,raised.head.distanceTo(rest.head)<.001f)
            assertEquals(id,rest.shoulderL.distanceTo(rest.handL),raised.shoulderL.distanceTo(raised.handL),.003f)
        }
    }

    @Test fun bandShoulderRotationsKeepTheElbowStill() {
        listOf("External_Rotation_with_Band","Internal_Rotation_with_Band").forEach { id ->
            val routine=requireNotNull(CoachCatalog.find(id))
            val elbow=CoachCatalog.sample(routine,0f).pose.elbowL
            (0..160).forEach { frame ->
                assertTrue(id+" at "+frame,elbow.distanceTo(CoachCatalog.sample(routine,frame/160f).pose.elbowL)<.004f)
            }
        }
    }

    @Test fun bandAdductionMovesTowardTheStandingLeg() {
        val routine=requireNotNull(CoachCatalog.find("Band_Hip_Adductions"))
        val open=CoachCatalog.sample(routine,0f).pose
        val closed=CoachCatalog.sample(routine,.4f).pose
        assertTrue(closed.ankleL.distanceTo(closed.ankleR)<open.ankleL.distanceTo(open.ankleR))
        assertEquals(CoachBandAnchor.POST_ANKLE,routine.bandAnchor)
    }

    @Test fun inclineAndDeclineBenchesSupportOppositeAngles() {
        val incline=requireNotNull(CoachCatalog.find("Incline_Dumbbell_Press")?.support)
        val decline=requireNotNull(CoachCatalog.find("Decline_Dumbbell_Bench_Press")?.support)
        assertTrue(incline.from.y<incline.to.y)
        assertTrue(decline.from.y>decline.to.y)
    }
}
