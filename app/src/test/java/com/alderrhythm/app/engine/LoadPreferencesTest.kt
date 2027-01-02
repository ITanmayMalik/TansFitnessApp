package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LoadPreferencesTest {
    private val light = Load(LoadKind.DUMBBELL, 6804)
    private val heavy = Load(LoadKind.DUMBBELL, 11340)
    private val rx = Prescription(Exercise("overhead-press", "Press", Focus.PUSH, "Press"),
        heavy, listOf(light, heavy), 3, 8, 10)
    @Test fun weightChoicePersistsAcrossSerialization() {
        val profile = Profile(trainingScore = 7.0).rememberLoad(rx.exercise.id, heavy, light)
        val restored = Json.decodeFromString<Profile>(Json.encodeToString(profile))
        assertEquals(light, rx.withPreferredLoad(restored).load)
    }
    @Test fun compatibleNextExerciseKeepsSelectedWeight() {
        val profile = Profile().rememberLoad(rx.exercise.id, heavy, light)
        val next = rx.copy(exercise = rx.exercise.copy(id = "dumbbell-row"))
        assertEquals(light, next.withPreferredLoad(profile).load)
    }
    @Test fun aSavedWeightDoesNotUndoADeloadOrSpreadUpwards() {
        val profile = Profile().rememberLoad(rx.exercise.id, light, heavy)
        val eased = rx.copy(load = light, easedOff = true)
        assertEquals(light, eased.withPreferredLoad(profile).load)
        val other = rx.copy(exercise = rx.exercise.copy(id = "dumbbell-row"), load = light)
        assertEquals(light, other.withPreferredLoad(profile).load)
        assertEquals(heavy, rx.copy(load = light).withPreferredLoad(profile).load)
    }
    @Test fun singleAndPairChoicesDoNotCross() {
        val profile = Profile().rememberLoad(rx.exercise.id, heavy, light)
        val pair = heavy.copy(pieces = 2)
        val next = rx.copy(exercise = rx.exercise.copy(id = "other"), load = pair, loadOptions = listOf(pair, light.copy(pieces = 2)))
        assertEquals(pair, next.withPreferredLoad(profile).load)
    }
    @Test fun unavailableOrIncompatibleLoadsNeverReplaceThePrescription() {
        val profile = Profile().rememberLoad(rx.exercise.id, heavy, light)
        assertEquals(heavy, rx.copy(loadOptions = listOf(heavy)).withPreferredLoad(profile).load)
        val kb = Load(LoadKind.KETTLEBELL, 8000)
        val next = rx.copy(exercise = rx.exercise.copy(id = "swing"), load = kb, loadOptions = listOf(kb))
        assertEquals(kb, next.withPreferredLoad(profile).load)
    }
    @Test fun lighterAndHeavierChoicesChangeHiddenDifficultyAndTarget() {
        val profile = Profile(trainingScore = 7.0)
        val lower = profile.rememberLoad(rx.exercise.id, heavy, light)
        assertTrue(lower.trainingTarget() < profile.trainingTarget())
        assertTrue(profile.exerciseDifficulty(rx.withPreferredLoad(lower)) < profile.exerciseDifficulty(rx))
        val higher = lower.rememberLoad(rx.exercise.id, light, heavy)
        assertEquals(7.0, higher.trainingTarget(), 0.001)
    }
    @Test fun workoutAverageTracksChosenWeights() {
        val profile = Profile(trainingScore = 7.0)
        val plan = SessionPlan(0, "Upper", 30, listOf(rx))
        val lower = profile.rememberLoad(rx.exercise.id, heavy, light)
        assertTrue(plan.copy(exercises = listOf(rx.withPreferredLoad(lower))).averageDifficulty(profile) < plan.averageDifficulty(profile))
    }
    @Test fun oldProfilesStillDecodeWithoutPreferences() {
        assertTrue(Json.decodeFromString<Profile>("{}").preferredLoads.isEmpty())
    }
    @Test fun previousExplicitExerciseChoiceRemainsUntilChangedAgain() {
        val profile = Profile().rememberLoad("dumbbell-row", heavy, light)
            .rememberLoad("overhead-press", light, heavy)
        val row = rx.copy(exercise = rx.exercise.copy(id = "dumbbell-row"))
        assertEquals(light, row.withPreferredLoad(profile).load)
    }
    @Test fun optionalBodyweightCanBeSavedWithoutAffectingUnrelatedLoads() {
        val body = Load()
        val weighted = rx.copy(loadOptions = listOf(body, light, heavy))
        val profile = Profile().rememberLoad(rx.exercise.id, heavy, body)
        assertEquals(body, weighted.withPreferredLoad(profile).load)
        assertTrue(profile.trainingTarget() < Profile().trainingTarget())
    }
}
