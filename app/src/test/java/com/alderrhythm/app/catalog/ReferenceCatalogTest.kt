package com.alderrhythm.app.catalog

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceCatalogTest {
    private val catalog by lazy {
        val asset = "src/main/assets/${ReferenceCatalog.ASSET_PATH}"
        val file = listOf(File(asset), File("app", asset)).first(File::isFile)
        ReferenceCatalog.read(file.inputStream())
    }

    @Test
    fun bundledAssetContainsHomeCategoriesAndUniqueEntries() {
        val groups = catalog.browse()
        val records = groups.flatMap(CatalogGroup::exercises)
        assertEquals(
            mapOf(
                "cardio" to 14,
                "olympic weightlifting" to 30,
                "plyometrics" to 28,
                "powerlifting" to 14,
                "strength" to 379,
                "stretching" to 121,
            ),
            groups.associate { it.category to it.exercises.size },
        )
        assertEquals(586, catalog.size)
        assertEquals(catalog.size, records.map(ReferenceExercise::id).toSet().size)
        assertEquals(21, catalog.equipment.size)
        assertEquals(17, catalog.muscles.size)
        assertTrue(records.all { it.name.isNotBlank() && it.primaryMuscles.isNotEmpty() && it.steps.isNotEmpty() })
    }

    @Test
    fun searchCombinesCaseAndPunctuationInsensitiveTermsWithFilters() {
        val groups = catalog.browse(
            query = "90/90 HAMSTRING BODYWEIGHT",
            category = "stretching",
            muscle = "hamstrings",
            gear = "body only",
        )
        assertEquals("stretching", groups.single().category)
        assertEquals("90_90_Hamstring", groups.single().exercises.single().id)
        assertTrue(catalog.browse(query = "90/90 hamstring", category = "powerlifting").isEmpty())
        assertTrue(catalog.browse(query = "qqqqxxx unmatched").isEmpty())
    }

    @Test
    fun secondaryMusclesParticipateInFiltersAndSearch() {
        val result = catalog.browse("dumbbell bench press triceps", muscle = "triceps", gear = "dumbbell")
            .flatMap(CatalogGroup::exercises)
        assertTrue(result.any { it.id == "Dumbbell_Bench_Press" && "triceps" in it.secondaryMuscles })
        assertNotNull(catalog.find("Dumbbell_Bench_Press"))
    }

    @Test
    fun venueAndGymApparatusExercisesAreAbsentFromAllCatalogViews() {
        val excluded = mapOf(
            "Swimming_Freestyle" to "swimming",
            "Rowing_On_Water" to "rowing on water",
            "Running_Outdoor" to "running outdoor",
            "Hill_Sprints" to "hill sprints",
            "Trail_Running_Walking" to "trail running",
            "Hiking" to "hiking",
            "Natural_Glute_Ham_Raise" to "natural glute ham raise",
            "Dips_-_Triceps_Version" to "dips triceps version",
            "Smith_Incline_Shoulder_Raise" to "smith incline shoulder raise",
            "Cable_Crossover" to "cable crossover",
            "Body_Tricep_Press" to "body tricep press",
            "Box_Squat_with_Bands" to "box squat with bands",
        )
        for ((id, query) in excluded) {
            assertNull(id, catalog.find(id))
            assertTrue(query, catalog.browse(query).isEmpty())
        }
        assertTrue(catalog.browse(category = "strongman").isEmpty())
        assertTrue(catalog.browse(gear = "cable").isEmpty())
        assertTrue(catalog.browse(gear = "machine").isEmpty())
    }

    @Test
    fun homeEquipmentAndHouseholdOptionsRemainSearchable() {
        val exercises = mapOf(
            "Bicycling_Stationary" to "stationary bike",
            "Walking_Treadmill" to "treadmill",
            "Elliptical_Trainer" to "elliptical",
            "Rowing_Stationary" to "rowing machine",
            "Rope_Jumping" to "jump rope",
        )
        for ((id, gear) in exercises) {
            val exercise = requireNotNull(catalog.find(id))
            val results = catalog.browse(exercise.name, category = "cardio", gear = gear)
                .flatMap(CatalogGroup::exercises)
            assertTrue(id, exercise in results)
        }
        val stretches = catalog.browse("lower back", category = "stretching", gear = "chair")
            .flatMap(CatalogGroup::exercises)
        assertTrue(stretches.any { it.id == "Chair_Lower_Back_Stretch" })
    }

    @Test
    fun groupingAndNameOrdersAreStable() {
        val groups = catalog.browse()
        assertEquals(catalog.categories, groups.map(CatalogGroup::category))
        groups.forEach { group ->
            val names = group.exercises.map { it.name.lowercase(Locale.ROOT) }
            assertEquals(names.sorted(), names)
        }
        val ascending = catalog.browse(order = CatalogOrder.NAME_ASC).single()
        val descending = catalog.browse(order = CatalogOrder.NAME_DESC).single()
        assertEquals(null, ascending.category)
        assertEquals(ascending.exercises.asReversed(), descending.exercises)
        assertEquals(
            ascending.exercises.map { it.name.lowercase(Locale.ROOT) }.sorted(),
            ascending.exercises.map { it.name.lowercase(Locale.ROOT) },
        )
    }
}
