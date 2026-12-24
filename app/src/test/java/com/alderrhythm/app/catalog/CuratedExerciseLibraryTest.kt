package com.alderrhythm.app.catalog

import com.alderrhythm.app.engine.ExerciseDifficultyCatalog
import com.alderrhythm.app.engine.exercisePreferenceId
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CuratedExerciseLibraryTest {
    private val catalog by lazy {
        val relative = "src/main/assets/${ReferenceCatalog.ASSET_PATH}"
        ReferenceCatalog.read(listOf(File(relative), File("app", relative)).first(File::isFile).inputStream())
    }

    @Test fun publicLibraryHas205UniqueRatedEntriesWithoutGuidedDuplicates() {
        assertEquals(205, CuratedExerciseLibrary.size)
        assertEquals(132, CuratedExerciseLibrary.referenceIds.size)
        assertTrue(CuratedExerciseLibrary.referenceIds.none { exercisePreferenceId(it) in CuratedExerciseLibrary.guidedIds })
        (CuratedExerciseLibrary.guidedIds + CuratedExerciseLibrary.referenceIds).forEach {
            assertNotNull("Missing difficulty: $it", ExerciseDifficultyCatalog.find(it))
        }
        val entries = CuratedExerciseLibrary.referenceIds.map { requireNotNull(catalog.find(it)) }
        assertEquals(entries.size, entries.map { it.name.lowercase() }.toSet().size)
        assertEquals(entries.size, entries.map { it.instructions }.toSet().size)
        assertTrue(entries.none { it.category == "olympic weightlifting" })
    }

    @Test fun warmupsAndStretchesStayOutOfMainExerciseSection() {
        assertEquals(LibrarySection.WARM_UPS, CuratedExerciseLibrary.section("arm-circles"))
        assertEquals(LibrarySection.WARM_UPS, CuratedExerciseLibrary.section("glute-bridge"))
        assertEquals(LibrarySection.WARM_UPS, CuratedExerciseLibrary.section("Inchworm", "stretching"))
        assertEquals(LibrarySection.STRETCHES, CuratedExerciseLibrary.section("Childs_Pose", "stretching"))
        assertEquals(LibrarySection.EXERCISES, CuratedExerciseLibrary.section("Side_Leg_Raises", "stretching"))
        assertEquals(LibrarySection.EXERCISES, CuratedExerciseLibrary.section("pushup"))
        val sections = CuratedExerciseLibrary.referenceIds.groupBy { id ->
            val entry = requireNotNull(catalog.find(id))
            CuratedExerciseLibrary.section(id, entry.category)
        }
        val combinedSections = (CuratedExerciseLibrary.guidedIds + CuratedExerciseLibrary.referenceIds).groupingBy { id ->
            CuratedExerciseLibrary.section(id, catalog.find(id)?.category)
        }.eachCount()
        assertEquals(mapOf(LibrarySection.EXERCISES to 171, LibrarySection.WARM_UPS to 14, LibrarySection.STRETCHES to 20), combinedSections)
        assertTrue(sections.getValue(LibrarySection.STRETCHES).size in 15..25)
        assertTrue(sections.getValue(LibrarySection.WARM_UPS).size in 5..15)
    }

    @Test fun optionalVariationsAreValidButDoNotBecomeRepeatedCatalogRows() {
        val primary = CuratedExerciseLibrary.guidedIds + CuratedExerciseLibrary.referenceIds
        val variants = CuratedExerciseLibrary.variations.values.flatten().toSet()
        assertEquals(20, variants.size)
        assertTrue((primary + variants).size in 150..225)
        CuratedExerciseLibrary.variations.forEach { (id, variants) ->
            assertTrue(id, id in primary)
            assertEquals(variants.size, variants.toSet().size)
            variants.forEach {
                assertNotNull(it, catalog.find(it))
                assertFalse("Variation repeated as a main row: $it", it in primary)
            }
        }
        assertFalse("Incline_Dumbbell_Bench_With_Palms_Facing_In" in primary)
        assertFalse("Seated_Flat_Bench_Leg_Pull-In" in primary)
    }

    @Test fun catalogContainsStrictlyThe152CuratedReferenceAndVariationEntries() {
        assertEquals(152, catalog.size)
        listOf("Snatch", "Seated_Flat_Bench_Leg_Pull-In", "Incline_Dumbbell_Bench_With_Palms_Facing_In").forEach {
            assertNull(it, catalog.find(it))
            assertNull(it, ExerciseDifficultyCatalog.find(it))
            assertFalse(it in CuratedExerciseLibrary.referenceIds)
        }
    }
}
