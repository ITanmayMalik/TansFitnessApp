package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

/** One deliberate step, relative to the current prescription. Never rewrites completed work. */
fun Workout.adjusted(profile: Profile, adjustment: WorkoutAdjustment): Workout =
    copy(plan = plan.adjusted(profile, adjustment, checkIn, sets, skippedSlots))

private fun SessionPlan.adjusted(
    profile: Profile, adjustment: WorkoutAdjustment, checkIn: CheckIn,
    logs: List<SetLog>, skippedSlots: Set<Int>,
): SessionPlan {
    val harder = adjustment == WorkoutAdjustment.HARDER || adjustment == WorkoutAdjustment.HEAVIER_FEWER_REPS
    if (profile.health.requiresCardiovascularClearance() || checkIn.jointPain == Severity.HIGH) return this
    if (harder && (lighter || profile.health.pelvicFloorSymptoms || profile.health.cardiovascularConcern ||
            checkIn.jointPain != Severity.NONE || checkIn.needsLighterSession(profile))) return this
    val counts = logs.groupingBy { it.slot }.eachCount()
    var spare = minutes * 60 - exercises.plannedSeconds()
    val revised = exercises.mapIndexed { slot, rx ->
        val done = counts[slot] ?: 0
        if (slot in skippedSlots || done >= rx.sets) return@mapIndexed rx
        var next = rx.adjust(profile, adjustment, done)
        if (customMuscles.isNotEmpty()) {
            if (next.plannedSeconds() - rx.plannedSeconds() > spare) next = next.copy(sets = rx.sets)
            if (next.plannedSeconds() - rx.plannedSeconds() > spare) return@mapIndexed rx
            spare -= next.plannedSeconds() - rx.plannedSeconds()
        }
        next
    }
    return revised(profile, revised)
}

internal fun CheckIn.needsLighterSession(profile: Profile): Boolean =
    jointPain >= Severity.MODERATE || listOf(sleep, lowEnergy, hotFlashes).any { it >= Severity.MODERATE } ||
        (profile.stage == MenopauseStage.PERIMENOPAUSE && hotFlashes == Severity.MILD && lowEnergy >= Severity.MILD)

internal fun SessionPlan.revised(profile: Profile, items: List<Prescription>): SessionPlan {
    val updated = copy(exercises = items)
    return updated.copy(plannedDifficulty = updated.averageDifficulty(profile))
}

internal fun SessionPlan.applyCheckIn(profile: Profile, checkIn: CheckIn): SessionPlan {
    val request = checkIn.adjustment
    val configured = copy(initialCheckIn = checkIn)
    if (request == null) return configured
    return configured.adjusted(profile, request, checkIn, emptyList(), emptySet())
}

private fun Prescription.adjust(profile: Profile, change: WorkoutAdjustment, done: Int): Prescription {
    if (plannableMovementById(exercise.id)?.role != MovementRole.MAIN) return this
    val timed = exercise.targetUnit == TargetUnit.SECONDS
    val index = loadOptions.indexOf(load)
    val down = loadOptions.getOrNull(index - 1)
    val up = loadOptions.getOrNull(index + 1)?.takeIf {
        profile.relativeLoadAllowed(exercise.id, it, false) &&
            // Asked for by name, so the next owned weight will do, unless the jump is a very big one.
            (if (load.grams != null && it.grams != null)
                it.grams > load.grams && (it.grams <= load.grams * 1.5 || it.grams - load.grams <= 5_000)
            else load.band != null && it.band?.ordinal == load.band.ordinal + 1)
    }
    val step = if (timed) 5 else 1
    val minTarget = if (timed) 5 else 4
    val maxTarget = if (timed) 600 else 15
    fun shift(delta: Int, weight: Load, count: Int = sets): Prescription {
        val next = copy(load = weight, sets = count,
            minimum = (minimum + delta).coerceIn(minOf(minimum, minTarget), maxOf(minimum, maxTarget)),
            maximum = (maximum + delta).coerceIn(minOf(maximum, minTarget), maxOf(maximum, maxTarget)))
        return profile.withRest(next)
    }
    return when (change) {
        WorkoutAdjustment.EASIER -> shift(-step, down ?: load, maxOf(done + 1, sets - 1))
        WorkoutAdjustment.HARDER -> {
            if (sets == 1 && maximum <= 6 && !timed) return this
            val limit = setLimit(profile, false)
            shift(step, load, minOf(sets + 1, limit))
        }
        WorkoutAdjustment.LIGHTER_MORE_REPS ->
            if (down == null || timed || maximum >= maxTarget) this else shift(1, down)
        WorkoutAdjustment.HEAVIER_FEWER_REPS ->
            if (up == null || timed || minimum <= minTarget) this else {
                // A step bigger than the usual progression takes two reps off instead of one.
                val small = load.grams != null && up.grams != null &&
                    up.grams <= load.grams * (1 + profile.maxUnconfirmedLoadIncrease())
                shift(if (small) -1 else -2, up)
            }
    }
}
