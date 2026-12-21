package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import com.alderrhythm.app.data.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ExercisePreferencesTest {
    private val engine = AlderPlanEngine()
    private val profile = Profile(experience = Experience.REGULAR, difficulty = 0, daysPerWeek = 7)
    private fun fixture(): Pair<SessionPlan, Int> {
        val day = engine.weekly(profile, emptyList()).days.first()
        return day to day.exercises.indexOfFirst { it.exercise.focus == Focus.PUSH }
    }
    private fun logged(reaction: ExerciseReaction?, at: Long = 200): Workout {
        val (day, slot) = fixture()
        val rx = day.exercises[slot]
        return Workout("vote$at", 1, day, CheckIn(),
            sets = listOf(SetLog(slot, rx.exercise, rx.load, rx.target(), 5, 10)),
            finishedAt = 100, exerciseReaction = reaction, exerciseReactionAt = at)
    }

    @Test fun dislikedMovementIsReplacedBySuitableStarredAlternative() {
        val (day, slot) = fixture()
        val original = day.exercises[slot]
        val alternative = engine.alternatives(profile, Workout("draft", 1, day, CheckIn()), slot, emptyList()).first()
        val preferred = profile.copy(exercisePreferences = mapOf(
            original.exercise.id to ExercisePreference(reaction = ExerciseReaction.LESS),
            alternative.exercise.id to ExercisePreference(starred = true),
        ))
        val revised = engine.weekly(preferred, emptyList()).days.first()
        assertEquals(alternative.exercise.id, revised.exercises.first { it.exercise.focus == Focus.PUSH }.exercise.id)
        assertTrue(revised.exercises.any { !preferred.prefersExercise(it.exercise.id) })
        assertEquals(day.exercises.map { it.exercise.focus }, revised.exercises.map { it.exercise.focus })
    }

    @Test fun thumbsUpAlternativeWinsOverDislikedMovement() {
        val (day, slot) = fixture()
        val original = day.exercises[slot]
        val alternative = engine.alternatives(profile, Workout("draft", 1, day, CheckIn()), slot, emptyList()).first()
        val preferred = profile.copy(exercisePreferences = mapOf(
            original.exercise.id to ExercisePreference(reaction = ExerciseReaction.LESS),
            alternative.exercise.id to ExercisePreference(reaction = ExerciseReaction.MORE),
        ))
        assertEquals(alternative.exercise.id, engine.weekly(preferred, emptyList()).days.first()
            .exercises.first { it.exercise.focus == Focus.PUSH }.exercise.id)
    }

    @Test fun preferencesNeverBypassEquipmentOrClearance() {
        val preferred = profile.copy(exercisePreferences = mapOf(
            "dumbbell-bench" to ExercisePreference(starred = true, reaction = ExerciseReaction.MORE),
            "barbell-deadlift" to ExercisePreference(starred = true),
        ))
        assertTrue(engine.weekly(preferred, emptyList()).days.flatMap { it.exercises }
            .all { it.load.kind == LoadKind.BODYWEIGHT })
        assertTrue(engine.weekly(preferred.copy(health = HealthFlags(cardiovascularConcern = true)), emptyList()).days.isEmpty())
    }

    @Test fun allDislikedStillProducesBalancedPlanWhenNoAlternativeExists() {
        val ids = engine.weekly(profile, emptyList()).days.flatMap { it.exercises }.map { it.exercise.id }.toSet()
        val preferred = profile.copy(exercisePreferences = ids.associateWith { ExercisePreference(reaction = ExerciseReaction.LESS) })
        assertEquals(7, engine.weekly(preferred, emptyList()).days.size)
        engine.weekly(preferred, emptyList()).days.forEach { assertEquals(Focus.entries.toSet(), it.exercises.map { rx -> rx.exercise.focus }.toSet()) }
    }

    @Test fun latestWorkoutVoteWinsAndOnlyLoggedMainExercisesAreRated() {
        val older = logged(ExerciseReaction.LESS, 200)
        val newer = logged(ExerciseReaction.MORE, 300)
        val id = newer.sets.single().exercise.id
        val effective = profile.withWorkoutExerciseReactions(listOf(older, newer))
        assertEquals(ExerciseReaction.MORE, effective.preferenceFor(id).reaction)
        assertEquals(setOf(id), effective.exercisePreferences.keys)
        assertTrue(profile.withWorkoutExerciseReactions(listOf(newer.copy(finishedAt = null))).exercisePreferences.isEmpty())
        assertTrue(profile.withWorkoutExerciseReactions(listOf(newer.copy(sets = emptyList()))).exercisePreferences.isEmpty())
    }

    @Test fun directVotesAndExplicitNeutralOverrideWorkoutVotes() {
        val workout = logged(ExerciseReaction.LESS)
        val id = workout.sets.single().exercise.id
        val neutral = profile.copy(exercisePreferences = mapOf(id to ExercisePreference(starred = true, reactionOverride = true)))
            .withWorkoutExerciseReactions(listOf(workout))
        assertNull(neutral.preferenceFor(id).reaction)
        assertTrue(neutral.prefersExercise(id))
        val direct = profile.copy(exercisePreferences = mapOf(id to ExercisePreference(reaction = ExerciseReaction.MORE)))
            .withWorkoutExerciseReactions(listOf(workout))
        assertEquals(ExerciseReaction.MORE, direct.preferenceFor(id).reaction)
    }

    @Test fun equivalentLibraryVariantsSharePreferenceButDifferentEquipmentDoesNot() {
        val preferred = profile.copy(exercisePreferences = mapOf("pushup" to ExercisePreference(starred = true)))
        assertTrue(preferred.preferenceFor("Pushups").starred)
        assertEquals("Standing_Military_Press", exercisePreferenceId("Standing_Military_Press"))
        assertFalse(preferred.copy(exercisePreferences = mapOf("pushup" to ExercisePreference(true, ExerciseReaction.LESS))).prefersExercise("pushup"))
    }

    @Test fun backupsPreservePreferencesAndRejectInvalidExerciseKeys() {
        val preferred = profile.copy(exercisePreferences = mapOf("pushup" to ExercisePreference(true, ExerciseReaction.MORE, true)))
        val backup = FitnessBackup(1, preferred, listOf(logged(ExerciseReaction.LESS)), 60)
        assertEquals(backup, decodeBackup(encodeBackup(backup)))
        val invalid = preferred.copy(exercisePreferences = mapOf("unknown-exercise" to ExercisePreference(true)))
        assertTrue(runCatching { decodeBackup(encodeBackup(backup.copy(profile = invalid))) }.isFailure)
        assertTrue(runCatching { decodeBackup(encodeBackup(backup.copy(workouts = listOf(logged(ExerciseReaction.LESS).copy(exerciseReactionAt = -1))))) }.isFailure)
    }

    @Test fun oldDataDefaultsAndNewDataRoundTrip() {
        val json = Json { encodeDefaults = true }
        assertTrue(json.decodeFromString<Profile>("{}").exercisePreferences.isEmpty())
        val preferred = profile.copy(exercisePreferences = mapOf("pushup" to ExercisePreference(true, ExerciseReaction.MORE, true)))
        assertEquals(preferred, json.decodeFromString<Profile>(json.encodeToString(preferred)))
        val workout = logged(ExerciseReaction.LESS)
        assertEquals(workout, json.decodeFromString<Workout>(json.encodeToString(workout)))
        val old = json.encodeToString(workout.copy(exerciseReaction = null, exerciseReactionAt = null))
            .replace(",\"exerciseReaction\":null", "").replace(",\"exerciseReactionAt\":null", "")
        assertNull(json.decodeFromString<Workout>(old).exerciseReaction)
    }
}
