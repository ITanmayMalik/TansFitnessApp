package com.alderrhythm.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import kotlinx.coroutines.delay
import com.alderrhythm.app.domain.PAST_ACTIVITY_PREFIX
import com.alderrhythm.app.domain.Profile
import com.alderrhythm.app.domain.RESTORATIVE_TITLE
import com.alderrhythm.app.domain.Prescription
import com.alderrhythm.app.domain.SessionPhase
import com.alderrhythm.app.domain.SessionPlan
import com.alderrhythm.app.domain.Workout
import com.alderrhythm.app.engine.guidedQuickWorkouts
import com.alderrhythm.app.engine.plannedSeconds
import com.alderrhythm.app.engine.sessionPhase
import java.time.Instant
import java.time.ZoneId

/** Only completed scheduled sessions fulfil a calendar slot; quick workouts do not. */
internal fun completedPlanDays(history: List<Workout>, date: LocalDate): Set<Int> {
    val zone = ZoneId.systemDefault()
    val guidedTitles = guidedQuickWorkouts.mapTo(mutableSetOf(RESTORATIVE_TITLE)) { it.title }
    return history.filter { workout ->
        val finished = workout.finishedAt
        finished != null && !workout.endedEarly && workout.sets.isNotEmpty() &&
            workout.plan.guidedId == null && workout.plan.customMuscles.isEmpty() &&
            workout.plan.title !in guidedTitles &&
            workout.plan.exercises.none { it.exercise.id.startsWith(PAST_ACTIVITY_PREFIX) } &&
            Instant.ofEpochMilli(finished).atZone(zone).toLocalDate() == date
    }.mapTo(mutableSetOf()) { it.plan.dayIndex }
}

/** What the calendar says about any training on [date], planned or not: "Done", "Partly done" or null. */
internal fun trainedStatus(history: List<Workout>, date: LocalDate): String? {
    val zone = ZoneId.systemDefault()
    val trained = history.filter { workout ->
        val finished = workout.finishedAt
        finished != null && workout.sets.isNotEmpty() &&
            Instant.ofEpochMilli(finished).atZone(zone).toLocalDate() == date
    }
    return when {
        trained.isEmpty() -> null
        trained.any { !it.endedEarly } -> "Done"
        else -> "Partly done"
    }
}

/** The first day the calendar reports on: the setup date, or for older profiles the first record. */
internal fun statusSince(profile: Profile, history: List<Workout>, today: LocalDate): LocalDate =
    profile.setupDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?: history.minOfOrNull { it.startedAt }?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        ?: today

/** The user's rest preference in seconds, so every screen plans with the rests the player will run. */
internal val LocalRestPreference = compositionLocalOf { 60 }

/** Display the actual prescription length, including rests, rounded up to a minute. */
internal fun SessionPlan.overviewMinutes(restPreference: Int = 60): Int =
    ((exercises.plannedSeconds(restPreference).coerceAtLeast(0) + 59) / 60)
        .coerceAtLeast(if (exercises.isEmpty()) 0 else 1)

/** The movement pictured for a session: its first main exercise rather than a warm-up. */
internal fun SessionPlan.heroExercise(): Prescription? =
    exercises.firstOrNull { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        ?: exercises.firstOrNull()

/** Today's date. It moves on at midnight, and when the app is reopened on a later day. */
@Composable
internal fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                today = LocalDate.now()
                delay(20_000)
            }
        }
    }
    return today
}
