package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

internal const val SLOW_TEMPO = "Lower or release for 3 seconds. Keep breathing."

internal fun Prescription.hasSlowEccentric(): Boolean = tempo == SLOW_TEMPO

internal fun difficultyPreset(level: Int) = listOf(2.5, 4.5, 7.0, 8.5)[level.coerceIn(0, 3)]

internal fun Profile.trainingTarget(): Double =
    (trainingScore?.takeIf(Double::isFinite) ?: (difficultyPreset(level()) + tweak.coerceIn(-1, 1) * 0.5))
        .coerceIn(0.0, 10.0)

private fun Profile.planningAge(): Int? = personal.ageYears ?: when (age) {
    AgeRange.AGE_70_PLUS -> 70
    else -> null
}

/** Age informs the starting ramp. Experience and feedback still determine the ongoing target. */
internal fun Profile.startingAgeAdjustment(): Double {
    val years = planningAge() ?: return 0.0
    if (years < 65 || experience == Experience.REGULAR || strength.reported.isNotEmpty()) return 0.0
    val adjustment = if (years >= 75) 0.75 else 0.5
    return if (experience == Experience.RETURNING) adjustment / 2 else adjustment
}

internal fun Profile.sessionTarget(): Double =
    (trainingTarget() - startingAgeAdjustment()).coerceIn(0.0, 10.0)

internal fun Profile.maxUnconfirmedLoadIncrease(): Double =
    if ((planningAge() ?: 0) >= 65 || experience != Experience.REGULAR) 0.05 else 0.10

internal fun Profile.afterTrainingFeedback(feedback: Int): Profile {
    val change = when (feedback) {
        -1 -> 0.75
        1 -> -1.0
        else -> return this
    }
    return copy(trainingScore = (trainingTarget() + change).coerceIn(0.0, 10.0), tweak = 0)
}

internal enum class ExerciseForm(val modifier: Double) {
    SUPPORTED(-0.5), ASSISTED(-1.0), STANDARD(0.0), UNILATERAL(0.5), DEFICIT_OR_EXPLOSIVE(1.0),
}

internal fun ExerciseRating.effectiveDifficulty(
    relativeLoad: Double? = null,
    bandResistance: BandStrength? = null,
    perceivedEffort: Double? = null,
    target: Int = 0,
    unit: TargetUnit = TargetUnit.REPS,
    slowEccentric: Boolean = false,
    intensityTechnique: Boolean = false,
    form: ExerciseForm = ExerciseForm.STANDARD,
    externallyLoaded: Boolean = false,
): Double {
    val loadModifier = if (type == ScalingType.WEIGHTED || (type == ScalingType.BODYWEIGHT && externallyLoaded)) {
        when {
            relativeLoad != null -> when {
                relativeLoad < 0.50 -> -1.5
                relativeLoad <= 0.60 -> -0.5
                relativeLoad <= 0.75 -> 0.0
                relativeLoad < 0.83 -> 1.0
                relativeLoad < 0.90 -> 1.5
                else -> 2.0
            }
            bandResistance != null -> when (bandResistance.ordinal) {
                0 -> -1.0
                1 -> -0.5
                2 -> 0.0
                else -> 0.5
            }
            perceivedEffort != null -> when {
                perceivedEffort < 5 -> -1.5
                perceivedEffort < 6 -> -0.5
                perceivedEffort < 8 -> 0.0
                perceivedEffort < 9 -> 1.0
                perceivedEffort < 9.5 -> 1.5
                else -> 2.0
            }
            else -> 0.0
        }
    } else 0.0
    val highVolume = slowEccentric || when (unit) {
        TargetUnit.REPS -> target >= 13
        TargetUnit.SECONDS -> target >= 60
    }
    val volumeModifier = if (intensityTechnique) 1.0 else if (highVolume) 0.5 else 0.0
    return (base + loadModifier + volumeModifier + form.modifier).coerceIn(minimum, maximum)
}

internal fun Profile.exerciseDifficulty(
    exerciseId: String,
    load: Load,
    target: Int = 0,
    unit: TargetUnit = TargetUnit.REPS,
    effort: Int? = null,
    slowEccentric: Boolean = false,
): Double {
    val rating = ExerciseDifficultyCatalog.find(exerciseId) ?: return 0.0
    val form = when (exerciseId) {
        "wall-press", "seated-balance", "scapular-set" -> ExerciseForm.ASSISTED
        "incline-push", "seated-knee", "seated-heel", "seated-march", "overhead-press",
        "tandem", "single-leg-reach", "dumbbell-row", "one-arm-standing-row" -> ExerciseForm.SUPPORTED
        "split-squat", "bulgarian-split-squat", "single-leg-bridge", "dumbbell-floor", "side-plank" ->
            ExerciseForm.UNILATERAL
        else -> ExerciseForm.STANDARD
    }
    return rating.effectiveDifficulty(
        relativeLoad = relativeLoad(exerciseId, load),
        bandResistance = load.band,
        perceivedEffort = effort?.toDouble(),
        target = target,
        unit = unit,
        slowEccentric = slowEccentric,
        form = form,
        externallyLoaded = load.kind != LoadKind.BODYWEIGHT,
    )
}

// Without a max or measured effort, score the intended effort of a planned set.
private fun Profile.intendedEffort(): Int = when {
    sessionTarget() < 3.5 -> 4
    sessionTarget() < 5.5 -> 5
    sessionTarget() < 8.0 -> 6
    else -> 7
}

internal fun Profile.planningDifficulty(exerciseId: String, load: Load): Double =
    exerciseDifficulty(exerciseId, load, effort = intendedEffort())

internal fun Profile.exerciseDifficulty(rx: Prescription): Double = (exerciseDifficulty(
    rx.exercise.id, rx.load, rx.target(), rx.exercise.targetUnit,
    effort = intendedEffort(), slowEccentric = rx.hasSlowEccentric(),
) + rx.loadDifficultyAdjustment).coerceIn(0.0, 10.0)

/** Set-weighted average of work, independent of time spent warming up or cooling down. */
internal fun SessionPlan.averageDifficulty(profile: Profile = Profile()): Double {
    val work = exercises.filter { it.exercise.countsAsTraining() }
    if (work.isEmpty()) return 0.0
    return work.sumOf { profile.exerciseDifficulty(it) * it.sets } / work.sumOf(Prescription::sets).coerceAtLeast(1)
}

internal fun Workout.averageRecordedDifficulty(): Double? =
    sets.filter { it.exercise.countsAsTraining() }.mapNotNull(SetLog::effectiveDifficulty)
        .average().takeIf(Double::isFinite)

internal fun Workout.hasTrainingSets(): Boolean = sets.any { it.exercise.countsAsTraining() }

private fun Exercise.countsAsTraining(): Boolean =
    movementById(id)?.role == MovementRole.MAIN && (ExerciseDifficultyCatalog.find(id)?.base ?: 0.0) >= 1.5
