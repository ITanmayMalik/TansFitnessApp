package com.alderrhythm.app.coach

import com.alderrhythm.app.catalog.ReferenceCatalog
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ReferenceSupportRoutinesTest {
    @Test fun supportedAndCardioDemosResolveAndLoopWithinTheFrame() {
        val assets=listOf(File("src/main/assets"),File("app/src/main/assets")).first(File::isDirectory)
        val catalog=File(assets,ReferenceCatalog.ASSET_PATH).inputStream().use(ReferenceCatalog::read)
        val routines=referenceHangingRoutines()+referencePushupRoutines()+referenceCardioRoutines()
        val signatures=routines.map { routine ->
            val entry=requireNotNull(catalog.find(routine.exerciseId))
            assertEquals(routine,CoachCatalog.findExact(entry.id,entry.name))
            val poses=(0..120).map { CoachCatalog.sample(routine,it/120f).pose }
            assertTrue(routine.exerciseId,poses.distinct().size>15)
            assertTrue(routine.exerciseId,poses.flatMap { it.allLandmarks() }.all { it.x in .01f.. .99f && it.y in .01f.. .99f })
            assertTrue(routine.exerciseId,poses.first().allLandmarks().zip(poses.last().allLandmarks()).all { (a,b)->a.distanceTo(b)<.0001f })
            listOf(routine.prop,routine.support,routine.view,poses)
        }
        assertEquals(routines.size,signatures.distinct().size)
    }

    @Test fun everyCardioCatalogEntryHasACoachDemo() {
        val assets=listOf(File("src/main/assets"),File("app/src/main/assets")).first(File::isDirectory)
        val catalog=File(assets,ReferenceCatalog.ASSET_PATH).inputStream().use(ReferenceCatalog::read)
        val entries=catalog.browse().flatMap { it.exercises }.filter { it.category=="cardio" }
        assertEquals(14,entries.size)
        entries.forEach { assertNotNull(it.id,CoachCatalog.findExact(it.id,it.name)) }
    }

    @Test fun rowerDrivesLegsBeforePullingTheHandle() {
        val routine=requireNotNull(CoachCatalog.find("Rowing_Stationary"))
        val catch=CoachCatalog.sample(routine,0f).pose
        val drive=CoachCatalog.sample(routine,.18f).pose
        val finish=CoachCatalog.sample(routine,.40f).pose
        assertTrue(catch.kneeL.y<catch.ankleL.y-.10f)
        assertTrue(drive.pelvis.x<catch.pelvis.x-.10f)
        assertTrue(drive.shoulderL.distanceTo(drive.handL)>.25f)
        assertTrue(finish.shoulderL.distanceTo(finish.handL)<.23f)
    }

    @Test fun runningRecoversTheFootForwardAndIncludesAFlightPhase() {
        val routine=requireNotNull(CoachCatalog.find("Running_Treadmill"))
        val stance=CoachCatalog.sample(routine,.25f).pose
        val recovery=CoachCatalog.sample(routine,.75f).pose
        val flight=CoachCatalog.sample(routine,0f).pose
        assertTrue(stance.footL.y>recovery.footL.y+.10f)
        assertTrue(flight.footL.y<STUDIO_FLOOR_Y-.04f)
        assertTrue(flight.footR.y<STUDIO_FLOOR_Y-.04f)
    }

    @Test fun fanBikeMovesBothHandlesInOppositeDirections() {
        val routine=requireNotNull(CoachCatalog.find("Fan_Bike"))
        val first=CoachCatalog.sample(routine,0f).pose
        val second=CoachCatalog.sample(routine,.5f).pose
        assertTrue(first.handL.x>second.handL.x+.10f)
        assertTrue(first.handR.x<second.handR.x-.10f)
    }

    @Test fun hangingHandsStayOnTheBar() {
        referenceHangingRoutines().forEach { routine ->
            (0..120).forEach { frame ->
                val pose=CoachCatalog.sample(routine,frame/120f).pose
                assertEquals(routine.exerciseId,routine.anchorPoint.y,pose.handL.y,.004f)
                if(routine.exerciseId!="One_Handed_Hang")assertEquals(routine.exerciseId,routine.anchorPoint.y,pose.handR.y,.004f)
            }
        }
    }

    @Test fun handstandHeadStaysClearOfTheFloor() {
        val routine=requireNotNull(CoachCatalog.find("Handstand_Push-Ups"))
        (0..120).forEach { frame ->
            val pose=CoachCatalog.sample(routine,frame/120f).pose
            assertTrue("Head crosses floor",pose.head.y+BodyModel.HEAD_RADIUS<STUDIO_FLOOR_Y+.002f)
        }
    }

    @Test fun bodyUpBeginsOnTheForearmsAndPressesToStraightArms() {
        val routine=requireNotNull(CoachCatalog.find("Body-Up"))
        val start=CoachCatalog.sample(routine,0f).pose
        val finish=CoachCatalog.sample(routine,1f/3f).pose
        assertEquals(.837f,start.elbowL.y,.008f)
        assertEquals(.837f,start.handL.y,.004f)
        assertTrue(finish.shoulderL.y<start.shoulderL.y-.05f)
        assertTrue(finish.shoulderL.distanceTo(finish.handL)>.25f)
    }
}
