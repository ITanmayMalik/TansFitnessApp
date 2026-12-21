package com.alderrhythm.app.media

import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.engine.movements
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCatalogTest {
    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets"))
        .first(File::isDirectory)
    private val catalog by lazy { MediaCatalog.read(File(assets, MediaCatalog.ASSET_PATH).inputStream()) }

    @Test
    fun manifestCoversTheReviewedSubsetOfBothCatalogs() {
        val reference = ReferenceCatalog.read(File(assets, ReferenceCatalog.ASSET_PATH).inputStream())
        val plan = movements.associateBy { it.exercise.id }
        val coveredPlan = setOf(
            "leg-press", "seated-knee", "machine-press", "dumbbell-bench", "wall-press",
            "machine-row", "band-pull", "dumbbell-row", "barbell-curl", "bike",
        )
        assertEquals(586, reference.size)
        assertEquals(60, plan.size)
        assertEquals(127, catalog.exerciseCount)
        assertEquals(coveredPlan, catalog.exerciseIds.intersect(plan.keys))
        val referenceIds = catalog.exerciseIds - plan.keys
        assertEquals(117, referenceIds.size)
        for (id in referenceIds) {
            val exercise = reference.find(id)
            assertNotNull(id, exercise)
            assertEquals(id, exercise?.name, catalog.find(id)?.title)
        }
        for (id in coveredPlan) {
            assertEquals(id, plan.getValue(id).exercise.name, catalog.find(id)?.title)
        }
    }

    @Test
    fun referenceCoachCoverageAccountsForAllCatalogEntries() {
        val reference = ReferenceCatalog.read(File(assets, ReferenceCatalog.ASSET_PATH).inputStream())
        val entries = reference.browse().flatMap { it.exercises }
        val (coach, other) = entries.partition { CoachCatalog.findExact(it.id, it.name) != null }
        val withImages = other.count { catalog.find(it.id) != null }
        val withSequences = other.count { (catalog.find(it.id)?.frames?.size ?: 0) > 1 }
        assertTrue(coach.map { it.id }.containsAll(listOf("Air_Bike", "Shoulder_Raise", "Ankle_Circles")))
        assertEquals(reference.size, coach.size + withImages + other.count { catalog.find(it.id) == null })
        println("Reference demo coverage: ${coach.size} coach, $withSequences pose sequences, " +
            "${withImages - withSequences} single illustrations, ${other.size - withImages} written only")
    }

    @Test
    fun mismatchedMovementVariantsStayUnmapped() {
        assertNull(catalog.find("Air_Bike"))
        assertNull(catalog.find("Dead_Bug"))
        assertNull(catalog.find("Plate_Pinch"))
        assertNull(catalog.find("Preacher_Curl"))
        assertNull(catalog.find("Dumbbell_Side_Bend"))
        assertNull(catalog.find("Box_Squat"))
        assertNull(catalog.find("Goblet_Squat"))
        assertNull(catalog.find("Muscle_Up"))
        assertNull(catalog.find("chair-stand"))
        assertNull(catalog.find("dumbbell-floor"))
        assertNull(catalog.find("seated-heel"))
        assertTrue(catalog.find("Fan_Bike")!!.frames.single().contains("/air-bike/"))
        assertTrue(catalog.find("Dumbbell_Floor_Press")!!.frames.all { "/dumbbell-floor-press/" in it })
        assertNull(catalog.find("Seated_Calf_Raise"))
        assertTrue(catalog.find("leg-press")!!.frames.all { "/leg-press-moving-plate/" in it })
        // Visually rejected variant mismatches stay unmapped
        assertNull(catalog.find("Barbell_Shoulder_Press"))
        assertNull(catalog.find("Russian_Twist"))
        assertNull(catalog.find("Walking_Treadmill"))
        assertNull(catalog.find("Mountain_Climbers"))
        assertNull(catalog.find("Flutter_Kicks"))
        assertNull(catalog.find("Straight-Arm_Dumbbell_Pullover"))
        assertNull(catalog.find("Freehand_Jump_Squat"))
        assertNull(catalog.find("Arm_Circles"))
        assertNull(catalog.find("scapular-set"))
        // Spot-check newly verified home-exercise mappings
        assertTrue(catalog.find("Bicycling_Stationary")!!.frames.single().contains("/stationary-bike/"))
        assertTrue(catalog.find("One-Arm_Dumbbell_Row")!!.frames.all { "/dumbbell-row/" in it })
        assertTrue(catalog.find("Pushups")!!.frames.all { "/push-up/" in it })
        assertTrue(catalog.find("Butt_Lift_Bridge")!!.frames.all { "/glute-bridge/" in it })
        assertEquals(3, catalog.find("Burpees")!!.frames.size)
        assertTrue(catalog.find("Split_Squat_with_Dumbbells")!!.frames.all { "/bulgarian-split-squat/" in it })
        assertTrue(catalog.find("Standing_Military_Press")!!.frames.all { "/overhead-press/" in it })
    }

    @Test
    fun bundledFramesDecodeAndHavePositionLabels() {
        val distinctFrames = mutableSetOf<String>()
        for (id in catalog.exerciseIds) {
            val media = requireNotNull(catalog.find(id))
            assertTrue(media.generated)
            assertEquals("Open Exercise Illustrations", media.source)
            val dimensions = media.frames.zip(media.frameLabels).mapIndexed { index, (path, label) ->
                val file = File(assets, path)
                assertTrue(path, file.isFile)
                assertEquals(path, if (media.frames.size == 1) "Position example" else "Pose ${index + 1}", label)
                distinctFrames += path
                val bitmap = requireNotNull(ImageIO.read(file)) { "Unable to decode $path" }
                assertTrue(path, bitmap.width > 0 && bitmap.height > 0)
                bitmap.width to bitmap.height
            }
            assertEquals(id, 1, dimensions.distinct().size)
        }
        assertEquals(230, catalog.imageCount)
        assertEquals(catalog.imageCount, distinctFrames.size)
        val packagedFrames = File(assets, "media/images").walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(assets).invariantSeparatorsPath }
            .toSet()
        assertEquals(distinctFrames, packagedFrames)
        assertTrue(File(assets, "media/SOURCE.txt").readText().contains("2786aefa4b36a08faeca8114e0d1eb0af3ef6732"))
        assertTrue(File(assets, "media/LICENSE").isFile)
    }
}
