package com.alderrhythm.app.coach

import com.alderrhythm.app.catalog.ReferenceCatalog
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceBodyweightRoutinesTest {
    @Test
    fun authoredMotionsResolveByCatalogIdAndHaveDistinctSeamlessCycles() {
        val assets = listOf(File("src/main/assets"), File("app/src/main/assets")).first(File::isDirectory)
        val catalog = File(assets, ReferenceCatalog.ASSET_PATH).inputStream().use(ReferenceCatalog::read)
        val authored = extendedBodyweightRoutines()
        assertEquals(authored.size, authored.map { it.exerciseId }.toSet().size)

        val paths = authored.map { routine ->
            val id = routine.exerciseId
            val exercise = catalog.find(id)
            assertNotNull("Unknown exercise $id", exercise)
            assertEquals(routine, CoachCatalog.findExact(id, requireNotNull(exercise).name))
            assertTrue("$id has unordered keyframes",
                routine.keyframes.zipWithNext().all { (a, b) -> a.progress < b.progress })

            val frames = (0..44).map { CoachCatalog.sample(routine, it / 44f).pose.allLandmarks() }
            assertTrue("$id has no visible movement", frames.distinct().size > 8)
            assertTrue("$id moves out of frame",
                frames.flatten().all { it.x in 0.01f..0.99f && it.y in 0.01f..0.99f })
            assertTrue("$id has a visible loop seam",
                frames.first().zip(frames.last()).all { (a, b) -> a.distanceTo(b) < 0.001f })
            frames
        }
        assertEquals("Two exercises use the same motion", authored.size, paths.distinct().size)
    }
}
