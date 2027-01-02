package com.alderrhythm.app.i18n

import com.alderrhythm.app.catalog.CuratedExerciseLibrary
import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.engine.*
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HinglishTest {
    private val lines = File("src/main/assets/i18n/hinglish.tsv").readLines()
    private val entries = lines.associate { it.substringBefore('\t') to it.substringAfter('\t') }
    private val hinglish = Translator.parse(lines.joinToString("\n"))
    private val catalog = ReferenceCatalog.read(File("src/main/assets/catalog/exercises.json.gzip").inputStream())

    @Test
    fun `every line is complete and in English letters`() {
        assertEquals(lines.size, entries.size)
        entries.forEach { (english, translated) ->
            assertTrue(english, translated.isNotBlank() && '—' !in translated && '\t' !in translated)
            assertTrue(translated, translated.none { it in '\u0900'..'\u097F' })
            assertEquals(english, english.split("{}").size, translated.split(Regex("""\{\d?\}""")).size)
        }
    }

    @Test
    fun `every exercise instruction is in Hinglish and every name stays English`() {
        val guided = (movements + swapPool).map { it.exercise }
        val references = (CuratedExerciseLibrary.referenceIds + CuratedExerciseLibrary.variations.values.flatten()).map { requireNotNull(catalog.find(it)) }
        val sentences = guided.map { it.directions } +
            guided.flatMap { CoachCatalog.find(it.id)?.formChecklist.orEmpty().take(3) } + references.flatMap { it.steps }
        assertTrue(sentences.size > 700)
        assertEquals(emptyList<String>(), sentences.distinct().filter { it.replace("\n", "\\n") !in entries })

        val names = guided.flatMap { listOf(it.name, targetMusclesLabel(it)) } + references.map { it.name } + guidedQuickWorkouts.map { it.title }
        assertEquals(emptyList<String>(), names.filter { hinglish.translate(it) != it })
    }

    @Test
    fun `every sentence on a screen is in Hinglish`() {
        val literal = Regex(""""([^"\\$\n]*[a-z]{2}[.?])"""")
        val keep = setOf("Tan's Fitness App.", "American Heart Association.")
        val sentences = File("src/main/java/com/alderrhythm/app/ui").listFiles().orEmpty().flatMap { file ->
            val source = file.readText()
            assertTrue(file.name, file.name == "Text.kt" || !Regex("""material3\.Text\s""").containsMatchIn(source))
            literal.findAll(source).map { it.groupValues[1] }.filter { ' ' in it && it !in keep }.toList()
        }
        assertTrue(sentences.size > 100)
        assertEquals(emptyList<String>(), sentences.distinct().filter { hinglish.translate(it) == it })
    }

    @Test
    fun `every spoken cue is in Hinglish`() {
        listOf(
            "Warm-up time", "Cool-down time", "Next up: {}", "Rep {}", "Rest ends in 5 seconds", "Set done",
            "Switch sides",
            "Change direction", "Tap Start when you are ready", "Get ready. Set {}", "Set {}, start",
        ).forEach { assertTrue(it, it in entries) }
        assertEquals("Agla: Squat", hinglish.translate("Next up: Squat"))
        assertEquals("Rep 3", hinglish.translate("Rep 3"))
    }

    @Test
    fun `changing parts keep their place in the sentence`() {
        mapOf(
            "Set 2 of 3 · 12 reps" to "Set 2 of 3 · 12 reps",
            "Pick 3 days for 4 workouts a week." to "Hafte mein 4 workouts ke liye 3 days chunein.",
            "• Look at the floor." to "• Floor ki taraf dekhein.",
            "CHEST · 35 MIN" to "CHEST · 35 MIN",
            "3 a week · Mon, Wed" to "Hafte mein 3 · Mon, Wed",
            "Live GPS · Recording outdoor walk" to "Live GPS · outdoor walk record ho rahi hai",
            "Top 5 alternatives targeting Chest, Shoulders & Arms (using your owned equipment)." to
                "Chest, Shoulders & Arms ke liye top 5 alternatives (aapke equipment ke saath).",
            "Hi, Rest" to "Namaste, Rest",
            "Weekly hike with Sam" to "Weekly hike with Sam",
        ).forEach { (english, expected) -> assertEquals(english, expected, hinglish.translate(english)) }
        val push = movements.first { it.exercise.id == "incline-push" }.exercise.directions
        val tall = hinglish.translate("$push A fixed support around 90 cm is a starting point for your height.")
        assertTrue(tall, tall.startsWith(entries.getValue(push)) && "90 cm" in tall)
    }
}
