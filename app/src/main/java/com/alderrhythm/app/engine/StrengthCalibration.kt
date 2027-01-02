package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val MAX_STRENGTH_ENTRY_GRAMS = 500_000
internal const val MAX_ESTIMATED_MAX_GRAMS = 1_000_000
internal const val MAX_STRENGTH_ENTRY_REPS = 20

internal data class StrengthLift(val id: String, val label: String, val pieces: Int = 1)

internal val strengthSetupLifts = listOf(
    StrengthLift("barbell-bench", "Barbell bench press"),
    StrengthLift("dumbbell-bench", "Dumbbell bench press", pieces = 2),
    StrengthLift("Barbell_Squat", "Barbell squat"),
    StrengthLift("dumbbell-goblet-squat", "Dumbbell goblet squat"),
    StrengthLift("barbell-deadlift", "Barbell deadlift"),
    StrengthLift("dumbbell-rdl", "Dumbbell hip hinge", pieces = 2),
    StrengthLift("Standing_Military_Press", "Barbell overhead press"),
    StrengthLift("standing-press", "Standing dumbbell shoulder press", pieces = 2),
    StrengthLift("overhead-press", "Seated dumbbell shoulder press"),
)

private val pressOrRow = Regex("""\b(press|row)\b""", RegexOption.IGNORE_CASE)

internal fun epleyMax(totalGrams: Int, reps: Int): Double = totalGrams * (1 + reps / 30.0)

internal fun StrengthProfile.withReports(reports: Map<String, StrengthEntry>): StrengthProfile {
    val changed = (reported.keys + reports.keys).filter { reported[it] != reports[it] }
    return copy(reported = reports, estimatedMaxGrams = estimatedMaxGrams - changed.toSet())
}

internal fun Profile.estimatedMaxGrams(exerciseId: String): Double? {
    strength.estimatedMaxGrams[exerciseId]?.let { return it.toDouble() }
    strength.reported[exerciseId]?.let { report ->
        return report.reps?.let { epleyMax(report.totalGrams, it) } ?: report.totalGrams.toDouble()
    }
    val bodyWeight = personal.bodyWeightGrams ?: return null
    if (ExerciseDifficultyCatalog.find(exerciseId)?.type != ScalingType.WEIGHTED) return null
    val movement = plannableMovementById(exerciseId)
    val station = movement?.machine == Machine.HOME_GYM
    val lowerCompound = exerciseId == "Barbell_Squat" || (movement?.exercise?.focus == Focus.LOWER_BODY &&
        exerciseId != "standing-calf-raise" && !(station && movement.exercise.isIsolation()))
    val horizontalPress = exerciseId.contains("bench", ignoreCase = true) ||
        exerciseId == "dumbbell-floor" || exerciseId in setOf("home-gym-chest-press", "home-gym-paused-press")
    val upperCompound = horizontalPress || exerciseId in setOf(
        "home-gym-lat-pulldown", "home-gym-close-grip-pulldown", "home-gym-underhand-pulldown",
        "home-gym-seated-row", "home-gym-wide-row", "home-gym-underhand-row", "home-gym-high-row",
        "Standing_Military_Press", "overhead-press", "standing-press",
        "dumbbell-row", "one-arm-standing-row", "band-row", "band-press",
        "Arnold_Dumbbell_Press", "Close-Grip_Dumbbell_Press", "Bent_Over_Two-Dumbbell_Row", "Bent_Over_Barbell_Row",
    )
    val ratio = when {
        lowerCompound -> when (experience) {
            Experience.NEW -> 0.50
            Experience.RETURNING -> 0.70
            Experience.REGULAR -> 1.25
        }
        upperCompound -> when (experience) {
            Experience.NEW -> if (horizontalPress) 0.45 else 0.35
            Experience.RETURNING -> if (horizontalPress) 0.70 else 0.50
            Experience.REGULAR -> if (horizontalPress) 1.00 else 0.85
        }
        else -> when (experience) {
            Experience.NEW -> 0.075
            Experience.RETURNING -> 0.125
            Experience.REGULAR -> 0.20
        }
    }
    // Presses and rows done with one bell are lifted by one hand, so it gets half of what two hands would move.
    val oneHand = movement != null && (movement.gear == Gear.DUMBBELL || movement.gear == Gear.KETTLEBELL) &&
        movement.pieces == 1 && !lowerCompound && "goblet" !in exerciseId.lowercase() &&
        (upperCompound || pressOrRow.containsMatchIn(movement.exercise.name))
    // One leg does most of the work here, so the first weight is far below a two-legged lift.
    val singleLeg = exerciseId in setOf("Dumbbell_Lunges", "bulgarian-split-squat", "home-gym-front-lunge",
        "home-gym-split-squat", "home-gym-side-lunge")
    return bodyWeight * ratio * (if (singleLeg) 0.3 else 1.0) * (if (oneHand) 0.5 else 1.0)
}

private fun Load.externalGrams(): Int? =
    grams?.takeIf { kind in setOf(LoadKind.DUMBBELL, LoadKind.KETTLEBELL, LoadKind.BARBELL, LoadKind.MACHINE) }
        ?.let { it * pieces }

internal fun Profile.relativeLoad(exerciseId: String, load: Load): Double? {
    val grams = load.externalGrams() ?: return null
    val max = estimatedMaxGrams(exerciseId)?.takeIf { it > 0 } ?: return null
    return grams / max
}

internal fun Profile.relativeLoadAllowed(exerciseId: String, load: Load, constrained: Boolean): Boolean {
    val ratio = relativeLoad(exerciseId, load) ?: return true
    val limit = when {
        constrained -> 0.65
        experience == Experience.NEW -> 0.75
        trainingTarget() >= 7.0 -> 0.85
        else -> 0.80
    }
    return ratio <= limit
}

/** One fresh, explicitly rated working set per lift can refine the next session's estimate. */
internal fun Profile.afterLoggedEffort(workout: Workout): Profile {
    val estimates = strength.estimatedMaxGrams.toMutableMap()
    val conservative = workout.plan.lighter || health.pelvicFloorSymptoms || health.cardiovascularConcern ||
        workout.checkIn.jointPain >= Severity.MODERATE || workout.checkIn.lowEnergy >= Severity.MODERATE
    val observations = workout.sets.filter { set ->
        set.effortReported && set.effort in 5..10 && set.amount in 3..12 &&
            set.exercise.targetUnit == TargetUnit.REPS && set.load.externalGrams() != null &&
            plannableMovementById(set.exercise.id)?.role == MovementRole.MAIN
    }.distinctBy { it.exercise.id }
    for (set in observations) {
        val id = set.exercise.id
        val grams = requireNotNull(set.load.externalGrams())
        val observedMax = epleyMax(grams, set.amount + 10 - set.effort)
        val current = estimatedMaxGrams(id)
        if (current == null) {
            if (!conservative) estimates[id] = observedMax.roundToInt().coerceAtMost(MAX_ESTIMATED_MAX_GRAMS)
            continue
        }
        val reserve = ((current / grams - 1.0) * 30.0 - set.amount).coerceIn(0.0, 9.0)
        val expectedEffort = 10.0 - reserve
        if (abs(expectedEffort - set.effort) < 2.0) continue
        val adjustment = ((observedMax / current - 1.0) * 0.30).coerceIn(-0.08, if (conservative) 0.0 else 0.04)
        if (adjustment != 0.0) {
            estimates[id] = (current * (1.0 + adjustment)).roundToInt().coerceIn(1, MAX_ESTIMATED_MAX_GRAMS)
        }
    }
    return if (estimates == strength.estimatedMaxGrams) this else copy(strength = strength.copy(estimatedMaxGrams = estimates))
}
