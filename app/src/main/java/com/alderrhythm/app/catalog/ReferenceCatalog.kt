package com.alderrhythm.app.catalog

import android.content.Context
import java.io.InputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
internal data class ReferenceExercise(
    val id: String,
    val name: String,
    val category: String,
    val equipment: String,
    val level: String,
    val mechanic: String,
    val force: String,
    val primaryMuscles: List<String>,
    val secondaryMuscles: List<String>,
    val instructions: List<String>,
) {
    val steps: List<String> get() = instructions.map { it.replace(8212.toChar(), '-').trim() }.filter(String::isNotBlank)
}

internal enum class CatalogOrder(val title: String) {
    CATEGORY("By category"),
    NAME_ASC("Name A–Z"),
    NAME_DESC("Name Z–A"),
}

internal data class CatalogGroup(
    val category: String?,
    val exercises: List<ReferenceExercise>,
)

internal class ReferenceCatalog private constructor(private val exercises: List<ReferenceExercise>) {
    private val byId = exercises.associateBy(ReferenceExercise::id)
    private val alphabetic = exercises.sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, { it.id }))
    private val searchText = exercises.associate { exercise ->
        exercise.id to normalizedSearch(
            (listOf(exercise.name, exercise.category, exercise.equipment,
                catalogLabel(exercise.equipment), exercise.level, exercise.mechanic, exercise.force) +
                exercise.primaryMuscles + exercise.secondaryMuscles).joinToString(" "),
        )
    }

    val size get() = exercises.size
    val categories = exercises.map(ReferenceExercise::category).distinct().sorted()
    val equipment = exercises.map(ReferenceExercise::equipment).distinct().sortedBy { catalogLabel(it).lowercase(Locale.ROOT) }
    val muscles = exercises.flatMap { it.primaryMuscles + it.secondaryMuscles }.distinct().sorted()

    init {
        require(exercises.isNotEmpty()) { "The exercise catalog is empty." }
        require(byId.size == exercises.size) { "The exercise catalog contains duplicate IDs." }
    }

    fun find(id: String) = byId[id]

    fun browse(
        query: String = "",
        category: String? = null,
        muscle: String? = null,
        gear: String? = null,
        order: CatalogOrder = CatalogOrder.CATEGORY,
    ): List<CatalogGroup> {
        val terms = normalizedSearch(query).split(' ').filter(String::isNotBlank)
        val matches = alphabetic.filter { exercise ->
            (category == null || category == exercise.category) &&
                (muscle == null || muscle in exercise.primaryMuscles || muscle in exercise.secondaryMuscles) &&
                (gear == null || gear == exercise.equipment) &&
                terms.all { it in searchText.getValue(exercise.id) }
        }
        if (matches.isEmpty()) return emptyList()
        return when (order) {
            CatalogOrder.CATEGORY -> matches.groupBy(ReferenceExercise::category).toSortedMap()
                .map { (name, entries) -> CatalogGroup(name, entries) }
            CatalogOrder.NAME_ASC -> listOf(CatalogGroup(null, matches))
            CatalogOrder.NAME_DESC -> listOf(CatalogGroup(null, matches.asReversed()))
        }
    }

    companion object {
        // The bundled asset contains the reviewed home exercises used by every catalog view.
        const val ASSET_PATH = "catalog/exercises.json.gzip"
        const val SOURCE_URL = "https://github.com/yuhonas/free-exercise-db/tree/a304abf2afcf2d2e89db658431f2a1ae52b5ebf1"

        @Volatile
        private var cachedCatalog: ReferenceCatalog? = null
        private val cacheLock = Any()

        /** Process-wide cached catalog so exercises.json.gzip is parsed once off the UI thread. */
        fun loadCached(context: Context): ReferenceCatalog {
            cachedCatalog?.let { return it }
            return synchronized(cacheLock) {
                cachedCatalog ?: context.applicationContext.assets.open(ASSET_PATH).use(::read)
                    .also { cachedCatalog = it }
            }
        }

        fun read(compressed: InputStream): ReferenceCatalog {
            val data = compressed.use { input ->
                GZIPInputStream(input).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            return ReferenceCatalog(Json.decodeFromString<List<ReferenceExercise>>(data))
        }
    }
}

internal fun catalogLabel(value: String): String = when (value) {
    "body only" -> "Bodyweight"
    "e-z curl bar" -> "EZ curl bar"
    "foam roll" -> "Foam roller"
    else -> value.replaceFirstChar { it.titlecase(Locale.ROOT) }
}

private val combiningMarks = Regex("""\p{M}+""")
private val otherCharacters = Regex("""[^\p{L}\p{N}]+""")

private fun normalizedSearch(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .replace(otherCharacters, " ")
        .trim()
