package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import kotlin.math.roundToInt

internal const val HEAVY_REST_SECONDS = 120
internal const val COMPOUND_REST_SECONDS = 90
internal const val ACCESSORY_REST_SECONDS = 60
internal const val CORE_REST_SECONDS = 45
/** No strength movement ever rests less than this between sets. */
internal const val SHORTEST_STRENGTH_REST_SECONDS = 60
/** Time to move on to the next exercise. Warm-ups and stretches use their shorter transition instead. */
internal const val CHANGEOVER_SECONDS = 30

private val isolationWords = listOf(
    "curl", "raise", "extension", "fly", "flye", "pullover", "shrug", "kickback", "lateral", "rotation", "pronation",
    "supination", "adduct", "abduct", "band-pull", "skull", "triceps-press", "pushdown", "press-down", "butterfly",
    "pec-deck", "calf", "clamshell", "squeeze", "prone-", "wall-angel", "hip-flexion", "monster-walk",
)

/** Single-joint moves, told apart by their stable id. */
internal fun Exercise.isIsolation(): Boolean {
    val key = id.lowercase().replace('_', '-')
    return "step-up" !in key && isolationWords.any { it in key }
}

/** Seconds to rest between sets of [rx]: by movement, then adjusted for the rep range and effort level. */
internal fun Profile.restSecondsFor(rx: Prescription): Int {
    val rating = ExerciseDifficultyCatalog.find(rx.exercise.id)?.base ?: 0.0
    val role = plannableMovementById(rx.exercise.id)?.role ?: MovementRole.MAIN
    if (role != MovementRole.MAIN) return if (rating < 2.0) 10 else 15
    return when (rx.exercise.focus) {
        // Intervals rest about half as long as they work.
        Focus.CARDIO -> ((rx.workSeconds() / 2 + 2) / 5 * 5).coerceIn(30, 90)
        Focus.CORE, Focus.BALANCE, Focus.MOBILITY -> (CORE_REST_SECONDS + restAdjustment(rx)).coerceIn(30, 60)
        Focus.LOWER_BODY, Focus.PUSH, Focus.PULL -> {
            val isolation = rx.exercise.isIsolation()
            val usual = when {
                isolation || rating < 4.0 -> ACCESSORY_REST_SECONDS
                rating < 6.0 -> COMPOUND_REST_SECONDS
                else -> HEAVY_REST_SECONDS
            }
            val longest = if (isolation) COMPOUND_REST_SECONDS else HEAVY_REST_SECONDS
            (usual + restAdjustment(rx)).coerceIn(SHORTEST_STRENGTH_REST_SECONDS, longest)
        }
    }
}

private fun Profile.restAdjustment(rx: Prescription): Int {
    val effort = effortFor(rx)
    val reps = rx.exercise.targetUnit == TargetUnit.REPS
    val byReps = when {
        reps && rx.maximum <= 6 && effort >= 4 -> 15
        reps && rx.minimum >= 12 -> -15
        else -> 0
    }
    val byEffort = when {
        effort >= 5 -> 15
        effort <= 2 -> -15
        else -> 0
    }
    return byReps + byEffort
}

internal fun Profile.withRest(rx: Prescription): Prescription = rx.copy(restSeconds = restSecondsFor(rx))

/** The longest rest the rest timer service can run. */
internal const val LONGEST_REST_SECONDS = 170

/**
 * Rest after a set: the exercise's own rest, scaled by the user's rest preference (60 leaves it as prescribed).
 * A shorter preference never takes a strength movement below a minute. Every screen uses this.
 */
internal fun Prescription.restAfterSet(preference: Int): Int {
    val prescribed = restSeconds ?: return preference.coerceIn(5, LONGEST_REST_SECONDS)
    val scaled = (prescribed * preference / USUAL_REST_SECONDS.toFloat()).roundToInt()
    val floor = if (sessionPhase(exercise) == SessionPhase.STRENGTH) {
        minOf(SHORTEST_STRENGTH_REST_SECONDS, prescribed)
    } else 5
    return scaled.coerceIn(floor, LONGEST_REST_SECONDS)
}

/** Seconds a whole workout takes with the user's rest preference. */
internal fun List<Prescription>.plannedSeconds(restPreference: Int): Int = plannedSeconds() +
    sumOf { (it.sets - 1) * (it.restAfterSet(restPreference) - (it.restSeconds ?: USUAL_REST_SECONDS)) }

/** The pause after the last set of an exercise, before the next one. */
internal fun Prescription.changeoverSeconds(): Int = minOf(restSeconds ?: CHANGEOVER_SECONDS, CHANGEOVER_SECONDS)
