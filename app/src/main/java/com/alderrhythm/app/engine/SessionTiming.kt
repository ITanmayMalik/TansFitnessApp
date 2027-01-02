package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

/** How a workout's time is split: 20% warm-up, 70% exercise, 10% cool-down. */
internal const val WARM_UP_SHARE = 0.2
internal const val MAIN_SHARE = 0.7
internal const val COOL_DOWN_SHARE = 0.1

internal const val USUAL_REST_SECONDS = 60
private const val SECONDS_PER_REP = 3
private const val LONGEST_CARDIO_SECONDS = 600
/** Workout history only counts up to four sets towards progress. */
private const val MOST_SETS = 4

private val strengthFocus = setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL)
private val bothSides = listOf("per side", "both sides", "on one side, then switch")

private fun Exercise.sides(): Int = if (bothSides.any { it in directions }) 2 else 1

/** Seconds of work in one set, counting both sides for one-sided moves. */
internal fun Prescription.workSeconds(): Int =
    target() * exercise.sides() * if (exercise.targetUnit == TargetUnit.SECONDS) 1 else SECONDS_PER_REP

/** Seconds this exercise takes: its sets, the rests between them and the changeover to the next exercise. */
internal fun Prescription.plannedSeconds(): Int =
    sets * workSeconds() + (sets - 1) * (restSeconds ?: USUAL_REST_SECONDS) + changeoverSeconds()

/** Seconds a whole workout takes. Nothing follows the last exercise. */
internal fun List<Prescription>.plannedSeconds(): Int =
    sumOf { it.plannedSeconds() } - (lastOrNull()?.changeoverSeconds() ?: 0)

/** Sets that were deliberately kept low (easier day, last time was hard, or an older beginner) are never added to. */
internal fun Prescription.setLimit(profile: Profile, lighter: Boolean): Int = when {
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
    // Saved loads go on first, so rests and time are worked out from what will really be lifted.
    fun List<Prescription>.loaded() = map { it.withPreferredLoad(profile) }
    if (main.isEmpty()) return (warmUps.take(2) + coolDowns.take(1)).loaded().map(profile::withRest)
    val fitted = fitMain(main.loaded(), minutes * 60 * MAIN_SHARE, profile, lighter, cardioFirst, coolDowns.isEmpty())
    val mainSeconds = if (coolDowns.isEmpty()) fitted.plannedSeconds() else fitted.sumOf { it.plannedSeconds() }
    return spread(warmUps.loaded(), mainSeconds * WARM_UP_SHARE / MAIN_SHARE, profile, endsWorkout = false) + fitted +
        spread(coolDowns.loaded(), mainSeconds * COOL_DOWN_SHARE / MAIN_SHARE, profile, endsWorkout = true)
}

private fun fitMain(
    main: List<Prescription>, seconds: Double, profile: Profile, lighter: Boolean, cardioFirst: Boolean,
    endsWorkout: Boolean,
): List<Prescription> {
    val share = seconds / main.size * (if (cardioFirst) 2 else 1)
    val result = main.map {
        profile.withRest(
            if (it.exercise.focus == Focus.CARDIO) it.withSeconds(1, (share - CHANGEOVER_SECONDS).toInt().coerceIn(30, 300)) else it,
        )
    }.toMutableList()
    val limits = main.map { it.setLimit(profile, lighter) }
    fun total() = if (endsWorkout) result.plannedSeconds() else result.sumOf { it.plannedSeconds() }

    // Too long: take sets off the later exercises first. The opening lift keeps one set more. Rests are never cut.
    while (total() > seconds && result.any { it.sets > 1 }) {
        val counts = result.mapIndexed { index, rx -> if (index == 0 && rx.sets > 1) rx.sets - 1 else rx.sets }
        val most = counts.max()
        val slot = if (most == 1) 0 else counts.lastIndexOf(most)
        result[slot] = result[slot].copy(sets = result[slot].sets - 1)
    }
    val cardio = result.indexOfFirst { it.exercise.focus == Focus.CARDIO }
    if (total() > seconds) {
        // Every set that can go has gone, so only cardio can still give back time.
        if (cardio >= 0) {
            val shorter = result[cardio].workSeconds() - (total() - seconds).toInt()
            result[cardio] = profile.withRest(result[cardio].withSeconds(1, shorter.coerceAtLeast(30)))
        }
        return result
    }

    // Too short: add sets to the exercises that have the fewest, then let cardio use what is left.
    while (true) {
        val slot = result.indices.filter { slot ->
            val rx = result[slot]
            rx.sets < limits[slot] && total() + rx.workSeconds() + (rx.restSeconds ?: USUAL_REST_SECONDS) <= seconds
        }.minByOrNull { result[it].sets } ?: break
        result[slot] = result[slot].copy(sets = result[slot].sets + 1)
    }
    if (cardio >= 0 && !lighter) {
        val longer = result[cardio].workSeconds() + (seconds - total()).toInt()
        result[cardio] = profile.withRest(result[cardio].withSeconds(1, longer.coerceAtMost(LONGEST_CARDIO_SECONDS)))
    }
    return result
}

/** Longest one warm-up or cool-down move runs, both sides together. */
private const val LONGEST_SUPPORT_SECONDS = 60

/**
 * Fills [seconds] with as many of the [moves] as it takes for each to run one round of at most a minute.
 * A move repeats only when there are too few moves to fill the time.
 */
private fun spread(moves: List<Prescription>, seconds: Double, profile: Profile, endsWorkout: Boolean): List<Prescription> {
    if (moves.isEmpty()) return moves
    val used = moves.take(kotlin.math.ceil(seconds / LONGEST_SUPPORT_SECONDS).toInt().coerceAtLeast(1))
    val each = seconds / used.size
    val rounds = kotlin.math.ceil(each / 75).toInt().coerceIn(1, 12)
    return used.mapIndexed { index, move ->
        val rest = profile.restSecondsFor(move)
        // The final move of the workout has no transition after its last round.
        val pauses = if (endsWorkout && index == used.lastIndex) rounds - 1 else rounds
        val sides = move.exercise.sides()
        val work = ((each - pauses * rest) / rounds / sides).coerceAtMost((LONGEST_SUPPORT_SECONDS / sides).toDouble())
        move.withSeconds(rounds, work.toInt()).copy(restSeconds = rest)
    }
}

private fun Prescription.withSeconds(sets: Int, seconds: Int): Prescription {
    val rounded = ((seconds + 2) / 5 * 5).coerceAtLeast(15)
    return copy(sets = sets, minimum = rounded, maximum = rounded)
}
