package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

internal data class CustomWorkoutResult(
    val plan: SessionPlan?,
    val uncoverable: Set<MuscleGroup>,
    val outOfTime: Set<MuscleGroup> = emptySet(),
)

/** Cheapest one-set path to each reachable primary-muscle union. An exercise that
 * adds nothing cannot improve a path, so masks only move forward. */
private fun cover(options: List<Prescription>, budget: Int): List<Prescription> {
    if (options.isEmpty()) return emptyList()
    val groups = options.flatMap { musclesFor(it.exercise)!!.primary }.distinct()
    val masks = options.map { rx ->
        musclesFor(rx.exercise)!!.primary.fold(0) { mask, muscle -> mask or (1 shl groups.indexOf(muscle)) }
    }
    val costs = options.map { it.plannedSeconds() }
    val choices = options.indices.sortedBy { costs[it] }.distinctBy { masks[it] }
    val seconds = IntArray(1 shl groups.size) { Int.MAX_VALUE }
    val previous = IntArray(seconds.size)
    val picked = IntArray(seconds.size)
    seconds[0] = 0
    var best = 0
    for (mask in seconds.indices) {
        if (seconds[mask] > budget) continue
        if (mask.countOneBits() > best.countOneBits() ||
            mask.countOneBits() == best.countOneBits() && seconds[mask] < seconds[best]) best = mask
        for (index in choices) {
            val next = mask or masks[index]
            val cost = seconds[mask] + costs[index]
            if (cost <= budget && cost < seconds[next]) {
                seconds[next] = cost
                previous[next] = mask
                picked[next] = index
            }
        }
    }
    return buildList {
        while (best != 0) {
            add(options[picked[best]])
            best = previous[best]
        }
    }.reversed()
}

internal fun fitCustom(
    profile: Profile, chosen: Set<MuscleGroup>, minutes: Int, checkIn: CheckIn,
    options: List<Prescription>, warm: List<Prescription>, cool: List<Prescription>,
): CustomWorkoutResult {
    val possible = options.flatMap { musclesFor(it.exercise)!!.primary }.toSet()
    val lighter = checkIn.needsLighterSession(profile)
    val single = options.map {
        val short = if (it.exercise.focus == Focus.CARDIO) it.copy(minimum = 30, maximum = 30) else it
        profile.withRest(short.copy(sets = 1))
    }
    val budget = minutes * 60
    val intro = warm.take(1)
    val outro = cool.take(1)
    val overhead = intro.sumOf { it.plannedSeconds() } + outro.plannedSeconds() -
        (if (outro.isEmpty()) CHANGEOVER_SECONDS else 0)
    val main = cover(single, budget - overhead).toMutableList()
    val covered = main.flatMap { musclesFor(it.exercise)!!.primary }.toSet()
    if (main.isEmpty()) return CustomWorkoutResult(null, chosen - possible, possible)

    // Add variety before adding sets. Keep the exact cover if the usual 70% share is too small.
    val used = main.mapTo(mutableSetOf()) { it.exercise.id }
    for (rx in single) {
        if (main.size >= 7) break
        if (rx.exercise.id !in used && (main + rx).sumOf { it.plannedSeconds() } <= budget * MAIN_SHARE &&
            (intro + main + rx + outro).plannedSeconds() <= budget) {
            main += rx
            used += rx.exercise.id
        }
    }
    val full = options.associateBy { it.exercise.id }
    val desired = main.map { full.getValue(it.exercise.id) }
    val fitted = splitByTime(warm, desired, cool, minutes, profile, lighter, cardioFirst = false).toMutableList()
    // Absorb five-second rounding errors in the timed support drills before dropping any work.
    for (index in fitted.indices) {
        if (fitted.plannedSeconds() <= budget) break
        if (plannableMovementById(fitted[index].exercise.id)?.role == MovementRole.MAIN) continue
        while (fitted.plannedSeconds() > budget && fitted[index].minimum > 15) {
            val seconds = fitted[index].minimum - 5
            fitted[index] = fitted[index].copy(minimum = seconds, maximum = seconds)
        }
    }
    val items = if (fitted.plannedSeconds() <= budget) fitted else {
        // Rounding, both sides and minimum support times can overrun very short sessions.
        val compact = (intro + main + outro).toMutableList()
        for (i in main.indices) {
            val slot = i + intro.size
            val rx = compact[slot]
            val extra = ((budget - compact.plannedSeconds()) / (rx.workSeconds() + requireNotNull(rx.restSeconds)))
                .coerceIn(0, desired[i].sets - 1)
            compact[slot] = rx.copy(sets = 1 + extra)
        }
        compact
    }
    val plan = SessionPlan(0, "Custom workout", minutes, items, lighter,
        difficultyTarget = profile.sessionTarget(), customMuscles = chosen.mapTo(sortedSetOf()) { it.key })
        .revised(profile, items).applyCheckIn(profile, checkIn)
    return CustomWorkoutResult(plan, chosen - possible, possible - covered)
}
