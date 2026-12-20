package com.alderrhythm.app.catalog

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceCatalogTest {
    private val catalog by lazy {
        val asset = "src/main/assets/${ReferenceCatalog.ASSET_PATH}"
        val file = listOf(File(asset), File("app", asset)).first(File::isFile)
        ReferenceCatalog.read(file.inputStream())
    }

    @Test
    fun bundledAssetContainsEveryExpectedCategoryAndUniqueEntry() {
        val groups = catalog.browse()
        val records = groups.flatMap(CatalogGroup::exercises)
        assertEquals(
            mapOf(
                "cardio" to 35,
                "olympic weightlifting" to 35,
                "plyometrics" to 63,
                "powerlifting" to 38,
                "strength" to 584,
                "stretching" to 121,
                "strongman" to 21,
            ),
            groups.associate { it.category to it.exercises.size },
        )
        assertEquals(897, catalog.size)
        assertEquals(897, records.map(ReferenceExercise::id).toSet().size)
        assertEquals(12, catalog.equipment.size)
        assertEquals(17, catalog.muscles.size)
        assertEquals(
            setOf("Iron_Cross", "Side_Jackknife"),
            records.filter { it.steps.isEmpty() }.map { it.id }.toSet(),
        )
        assertTrue(records.all { it.name.isNotBlank() && it.primaryMuscles.isNotEmpty() })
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
        val result = catalog.browse("iron cross hamstrings", muscle = "hamstrings", gear = "dumbbell")
            .flatMap(CatalogGroup::exercises)
        assertTrue(result.any { it.id == "Iron_Cross" && "hamstrings" in it.secondaryMuscles })
        assertNotNull(catalog.find("Iron_Cross"))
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
