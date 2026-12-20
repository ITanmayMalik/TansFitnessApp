package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import kotlin.math.min

/** Proposed starting values. Loading and prescription volume also contribute to the hidden score. */
internal val movementDifficulty = mapOf(
    "warmup-march" to 0.5, "warmup-rolls" to 0.0, "leg-press" to 5.0,
    "goblet-stand" to 2.5, "dumbbell-stand" to 2.5, "chair-stand" to 2.0,
    "glute-bridge" to 1.0, "seated-knee" to 1.0, "seated-heel" to 0.5,
    "machine-press" to 4.5, "dumbbell-bench" to 4.5, "dumbbell-floor" to 3.5,
    "wall-press" to 1.5, "incline-push" to 3.0, "machine-row" to 4.5,
    "band-pull" to 2.5, "band-row" to 3.0, "dumbbell-row" to 4.5,
    "barbell-curl" to 5.0, "scapular-set" to 0.5, "tandem" to 1.5,
    "seated-balance" to 0.5, "ankle-mobility" to 0.0, "hand-mobility" to 0.0,
    "breath" to 0.0, "bike" to 2.5, "walk" to 2.0, "seated-march" to 1.0,
    "cooldown-stretch" to 0.0, "reverse-lunge" to 3.0, "dumbbell-rdl" to 5.5,
    "overhead-press" to 3.5, "band-press" to 3.0, "one-arm-standing-row" to 4.0,
    "single-leg-reach" to 3.5, "bodyweight-squat" to 3.5,
    "dumbbell-goblet-squat" to 4.5, "kettlebell-goblet-squat" to 5.0,
    "split-squat" to 5.5, "single-leg-bridge" to 4.5, "hip-thrust" to 4.5,
    "barbell-deadlift" to 8.0, "pushup" to 5.5, "standing-press" to 5.5,
    "barbell-bench" to 7.5, "dumbbell-curl" to 3.5, "superman" to 3.5,
    "plank" to 4.5, "bird-dog" to 2.5, "arm-circles" to 0.5,
    "standing-calf-raise" to 2.5, "prone-w" to 2.5, "standing-ankle-rock" to 1.0,
    "bulgarian-split-squat" to 7.0, "dumbbell-lateral-raise" to 3.5,
    "dumbbell-triceps-extension" to 4.0, "dumbbell-reverse-fly" to 4.5,
    "hammer-curl" to 3.5, "side-plank" to 5.0, "dead-bug" to 2.5,
)

internal fun difficultyPreset(level: Int) = listOf(2.5, 4.5, 7.0, 8.5)[level.coerceIn(0, 3)]

internal fun Profile.trainingTarget(): Double =
    (trainingScore?.takeIf(Double::isFinite) ?: (difficultyPreset(level()) + tweak.coerceIn(-1, 1) * 0.5))
        .coerceIn(0.0, 10.0)

internal fun Profile.afterTrainingFeedback(feedback: Int): Profile {
    val change = when (feedback) {
        -1 -> 0.75
        1 -> -1.0
        else -> return this
    }
    return copy(trainingScore = (trainingTarget() + change).coerceIn(0.0, 10.0), tweak = 0)
}

internal fun exerciseDifficulty(exerciseId: String, load: Load): Double {
    val base = movementDifficulty[exerciseId] ?: return 0.0
    val kg = (load.grams ?: 0).toDouble() * load.pieces / 1000.0
    val extra = when (load.kind) {
        LoadKind.BODYWEIGHT -> 0.0
        LoadKind.BAND -> (load.band?.ordinal ?: 0) * 0.35
        LoadKind.DUMBBELL, LoadKind.KETTLEBELL -> ((kg - 4.0) / 12.0).coerceIn(0.0, 3.0)
        LoadKind.BARBELL, LoadKind.MACHINE -> ((kg - 20.0) / 20.0).coerceIn(0.0, 3.0)
    }
    return (base + extra).coerceAtMost(10.0)
}

/** Set-weighted average of work, independent of time spent warming up or cooling down. */
internal fun SessionPlan.averageDifficulty(): Double {
    val work = exercises.filter { it.exercise.countsAsTraining() }
    if (work.isEmpty()) return 0.0
    return work.sumOf {
        val volume = (it.sets - 1).coerceIn(0, 3) * 0.25
        min(10.0, exerciseDifficulty(it.exercise.id, it.load) + volume) * it.sets
    } / work.sumOf(Prescription::sets).coerceAtLeast(1)
}

internal fun Workout.hasTrainingSets(): Boolean = sets.any { it.exercise.countsAsTraining() }

private fun Exercise.countsAsTraining(): Boolean =
    movementById(id)?.role == MovementRole.MAIN && movementDifficulty.getValue(id) >= 1.5

internal fun Profile.needsConservativeVolume(): Boolean =
    (personal.ageYears ?: if (age == AgeRange.AGE_70_PLUS) 70 else 0) >= 70 && experience != Experience.REGULAR

internal fun Profile.startingLoadLimit(): Int? {
    val weight = personal.bodyWeightGrams ?: return null
    val ratio = when (experience) {
        Experience.NEW -> 0.25
        Experience.RETURNING -> 0.50
        Experience.REGULAR -> 0.90
    }
    return (weight * ratio).toInt()
}
