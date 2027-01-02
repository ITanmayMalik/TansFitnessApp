package com.alderrhythm.app.media

import com.alderrhythm.app.catalog.CuratedExerciseLibrary
import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.engine.HomeTraining
import com.alderrhythm.app.engine.movements
import com.alderrhythm.app.engine.swapPool
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoCoverageTest {
    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets"))
        .first(File::isDirectory)
    private val videos by lazy {
        VideoDemoCatalog.read(File(assets, VideoDemoCatalog.ASSET_PATH).inputStream())
    }
    private val reference by lazy {
        ReferenceCatalog.read(File(assets, ReferenceCatalog.ASSET_PATH).inputStream())
    }
    private val plannable by lazy {
        (movements + swapPool).filter { HomeTraining.canPlan(it.exercise.id) }
            .associate { it.exercise.id to it.exercise.name }
    }

    @Test
    fun everyPlannableExerciseIncludingSwapsHasAnExactOfflineDemo() {
        assertTrue(plannable.isNotEmpty())
        for ((id, name) in plannable) assertOfflineDemo(id, name)
    }

    @Test
    fun everyLibraryExerciseAndVariationCanFallBackWhenVideoFails() {
        val ids = CuratedExerciseLibrary.guidedIds + CuratedExerciseLibrary.referenceIds +
            CuratedExerciseLibrary.variations.values.flatten()
        for (id in ids) {
            val name = plannable[id] ?: requireNotNull(reference.find(id)) { "Unknown exercise $id" }.name
            assertOfflineDemo(id, name)
        }
        // The player must still have something to draw if the entire video catalog
        // cannot load, the device is offline, or an embed is removed or blocked.
        for (id in videos.exerciseIds) assertNotNull("Video has no offline coach: $id", CoachCatalog.find(id))
    }

    @Test
    fun exercisesWithoutVerifiedClipsAreListedAsCoachFallbacks() {
        val expected = plannable.keys - videos.exerciseIds
        val report = File(assets, "media/DEMO_COVERAGE.md").readText()
        val listed = Regex("(?m)^- `([^`]+)`:").findAll(report).map { it.groupValues[1] }.toList()
        assertEquals("Duplicate fallback IDs in the report", listed.size, listed.toSet().size)
        assertEquals("Update the fallback inventory when planner exercises or verified clips change",
            expected, listed.toSet())
    }

    private fun assertOfflineDemo(id: String, name: String) {
        // Use the same lookup as AnimatedCoachCard, but require the stable ID to
        // match: a similar name or a different equipment variant is insufficient.
        val routine = requireNotNull(CoachCatalog.findExact(id, name)) { "Missing offline demo: $id ($name)" }
        assertEquals("Wrong movement fallback for $id", id, routine.exerciseId)
        assertTrue("Empty coach sequence for $id", routine.keyframes.size >= 2)
        assertTrue("Invalid coach timing for $id", routine.cycleSeconds.isFinite() && routine.cycleSeconds > 0f)
    }
}
