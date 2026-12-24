package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

/** How a workout's time is split: 20% warm-up, 70% exercise, 10% cool-down. */
internal const val WARM_UP_SHARE = 0.2
internal const val MAIN_SHARE = 0.7
internal const val COOL_DOWN_SHARE = 0.1

internal const val USUAL_REST_SECONDS = 60
/** Warm-ups and stretches flow on after a short pause to change position. */
internal const val EASY_REST_SECONDS = 10
private const val SHORTEST_REST_SECONDS = 15
private const val SECONDS_PER_REP = 3
private const val LONGEST_CARDIO_SECONDS = 600
/** Workout history only counts up to four sets towards progress. */
private const val MOST_SETS = 4

private val strengthFocus = setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL)
private val bothSides = listOf("per side", "both sides", "on one side, then switch")

/** Seconds of work in one set, counting both sides for one-sided moves. */
internal fun Prescription.workSeconds(): Int = when {
    exercise.targetUnit == TargetUnit.SECONDS -> target()
    bothSides.any { it in exercise.directions } -> target() * SECONDS_PER_REP * 2
    else -> target() * SECONDS_PER_REP
}

/** Seconds this exercise takes with its rests. */
internal fun Prescription.plannedSeconds(): Int = sets * (workSeconds() + (restSeconds ?: USUAL_REST_SECONDS))

/** Sets that were deliberately kept low (easier day, last time was hard, or an older beginner) are never added to. */
private fun Prescription.setLimit(profile: Profile, lighter: Boolean): Int = when {
    exercise.focus == Focus.CARDIO -> 1
    exercise.focus in strengthFocus && (lighter || sets == 1 && maximum <= 6 || profile.startingAgeAdjustment() > 0.0) -> sets
    lighter -> 2
    exercise.focus !in strengthFocus || profile.sessionTarget() < 5.5 -> 3
    else -> MOST_SETS
}.coerceAtLeast(sets)

/**
 * Fits the main exercises into 70% of [minutes], then sizes the warm-up and cool-down from the time the main part
 * really takes, so the 20/70/10 split holds even when set limits keep a long workout shorter than asked.
 */
internal fun splitByTime(
    warmUps: List<Prescription>,
    main: List<Prescription>,
    coolDowns: List<Prescription>,
    minutes: Int,
    profile: Profile,
    lighter: Boolean,
    cardioFirst: Boolean,
): List<Prescription> {
    if (main.isEmpty()) return warmUps + coolDowns
    val fitted = fitMain(main, minutes * 60 * MAIN_SHARE, profile, lighter, cardioFirst)
    val mainSeconds = fitted.sumOf { it.plannedSeconds() }
    return spread(warmUps, mainSeconds * WARM_UP_SHARE / MAIN_SHARE) + fitted +
        spread(coolDowns, mainSeconds * COOL_DOWN_SHARE / MAIN_SHARE)
}

private fun fitMain(
    main: List<Prescription>, seconds: Double, profile: Profile, lighter: Boolean, cardioFirst: Boolean,
): List<Prescription> {
    val share = seconds / main.size * (if (cardioFirst) 2 else 1)
    val result = main.map {
        if (it.exercise.focus == Focus.CARDIO) it.withSeconds(1, (share - USUAL_REST_SECONDS).toInt().coerceIn(30, 300)) else it
    }.toMutableList()
    val limits = main.map { it.setLimit(profile, lighter) }
    fun total() = result.sumOf { it.plannedSeconds() }

    // Too long: take sets off the later exercises first, then shorten the rests. The opening lift keeps one set more.
    while (total() > seconds && result.any { it.sets > 1 }) {
        val counts = result.mapIndexed { index, rx -> if (index == 0 && rx.sets > 1) rx.sets - 1 else rx.sets }
        val most = counts.max()
        val slot = if (most == 1) 0 else counts.lastIndexOf(most)
        result[slot] = result[slot].copy(sets = result[slot].sets - 1)
    }
    if (total() > seconds) {
        val rest = ((seconds - result.sumOf { it.workSeconds() }) / result.size).toInt()
            .coerceIn(SHORTEST_REST_SECONDS, USUAL_REST_SECONDS)
        return result.map { it.copy(restSeconds = rest) }
    }

    // Too short: add sets to the exercises that have the fewest, then let cardio use what is left.
    while (true) {
        val slot = result.indices.filter { slot ->
            result[slot].sets < limits[slot] && total() + result[slot].plannedSeconds() / result[slot].sets <= seconds
        }.minByOrNull { result[it].sets } ?: break
        result[slot] = result[slot].copy(sets = result[slot].sets + 1)
    }
    val cardio = result.indexOfFirst { it.exercise.focus == Focus.CARDIO }
    if (cardio >= 0 && !lighter) {
        val longer = result[cardio].workSeconds() + (seconds - total()).toInt()
        result[cardio] = result[cardio].withSeconds(1, longer.coerceAtMost(LONGEST_CARDIO_SECONDS))
    }
    return result
}

/** Shares [seconds] evenly between timed moves, in rounds of about a minute. */
private fun spread(moves: List<Prescription>, seconds: Double): List<Prescription> {
    if (moves.isEmpty()) return moves
    val each = seconds / moves.size
    val rounds = kotlin.math.ceil(each / 75).toInt().coerceIn(1, 12)
    return moves.map { it.withSeconds(rounds, (each / rounds).toInt() - EASY_REST_SECONDS).copy(restSeconds = EASY_REST_SECONDS) }
}

private fun Prescription.withSeconds(sets: Int, seconds: Int): Prescription {
    val rounded = ((seconds + 2) / 5 * 5).coerceAtLeast(15)
    return copy(sets = sets, minimum = rounded, maximum = rounded)
}
