package com.alderrhythm.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.*
import com.alderrhythm.app.i18n.AppLanguage
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Read-only schedule: opening a day never starts or changes a workout. */
@Composable
internal fun PlanScreen(
    plan: WeeklyPlan,
    profile: Profile,
    history: List<Workout>,
    reducedMotion: Boolean,
    onBack: () -> Unit,
    onWorkout: (SessionPlan, LocalDate) -> Unit,
    startDate: LocalDate = LocalDate.now(),
    scrollState: ScrollState = rememberScrollState(),
) {
    val today = rememberToday()
    val days = WeekSchedule.week(profile, plan.days, startDate)
    Column(
        Modifier.fillMaxSize().verticalScroll(scrollState).padding(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        SectionBack("Today", onBack)
        ScreenHeader("Your plan", "Open a workout to see the movements and prepare your equipment.")
        var showNotices by rememberSaveable { mutableStateOf(false) }
        if (plan.notices.isNotEmpty()) {
            TextButton(onClick = { showNotices = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Plan guidance") }
        }
        if (showNotices) AlertDialog(
            onDismissRequest = { showNotices = false },
            title = { Text("Plan guidance") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    plan.notices.forEach { Text(it) }
                }
            },
            confirmButton = { TextButton(onClick = { showNotices = false }) { Text("Close") } },
        )
        if (plan.days.isEmpty()) {
            AppCard {
                Text("No workouts planned", style = MaterialTheme.typography.titleMedium)
                Text("Review your profile and exercise guidance to see which workouts are available.")
            }
        }
        days.forEach { day ->
            ScheduledDayCard(day, history, today, reducedMotion, statusSince(profile, history, today)) { onWorkout(it, day.date) }
        }
    }
}

@Composable
internal fun WeekCalendar(
    days: List<ScheduledDay>,
    history: List<Workout>,
    today: LocalDate,
    /** No training status is shown before this day. */
    since: LocalDate,
    onDay: (LocalDate) -> Unit,
) {
    // Scroll rather than shrinking the seven touch targets on narrow screens or at large font sizes.
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        days.forEach { day ->
            val done = completedPlanDays(history, day.date)
            val trained = trainedStatus(history, day.date)
            val status = when {
                day.sessions.isNotEmpty() && day.sessions.all { it.dayIndex in done } -> "Done"
                day.sessions.any { it.dayIndex in done } ->
                    "${day.sessions.count { it.dayIndex in done }} of ${day.sessions.size} done"
                done.isNotEmpty() -> "Done"
                trained != null -> trained
                day.date < since -> ""
                day.isRest -> "Rest"
                day.date < today -> "Not logged"
                else -> "Planned"
            }
            Surface(
                onClick = { onDay(day.date) },
                modifier = Modifier.widthIn(min = 64.dp).heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.small,
                color = if (day.date == today) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                contentColor = if (day.date == today) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
            ) {
                Column(Modifier.padding(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(day.date.format(DateTimeFormatter.ofPattern("EEE", AppLanguage.locale)))
                    Text(day.date.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
                    if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.labelSmall)
                    if (day.sessions.size > 1) Text("${day.sessions.size} sessions", style = MaterialTheme.typography.labelSmall)
                    if (day.date == today) Text("Today", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun ScheduledDayCard(
    day: ScheduledDay,
    history: List<Workout>,
    today: LocalDate,
    reducedMotion: Boolean,
    since: LocalDate,
    onWorkout: (SessionPlan) -> Unit,
) {
    val completed = completedPlanDays(history, day.date)
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(
            day.date.format(DateTimeFormatter.ofPattern("EEEE, d MMM", AppLanguage.locale)),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (day.isRest) {
            AppCard {
                Text("Rest day", style = MaterialTheme.typography.titleMedium)
                Text("Walk, stretch or just recover.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            day.sessions.forEach { session ->
                AppCard(onClick = { onWorkout(session) }) {
                    if (session.dayIndex in completed) InfoPill("Done")
                    else if (day.date < today) (trainedStatus(history, day.date) ?: "Not logged".takeIf { day.date >= since })
                        ?.let { InfoPill(it) }
                    session.heroExercise()?.let { rx ->
                        AnimatedCoachThumbnail(rx.exercise.id, rx.exercise.name, reducedMotion, Modifier.size(80.dp), animate = false)
                    }
                    Text(session.title, style = MaterialTheme.typography.titleLarge)
                    Text("${session.overviewMinutes(LocalRestPreference.current)} min · ${session.exercises.size} exercises")
                    WorkoutMuscles(session)
                    TextButton(onClick = { onWorkout(session) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("View workout")
                    }
                }
            }
        }
    }
}

@Composable
internal fun WorkoutMuscles(plan: SessionPlan) {
    val muscles = plan.muscles()
    if (muscles.primary.isNotEmpty()) {
        Text("Primary: ${muscles.primary.joinToString { it.label }}", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (muscles.secondary.isNotEmpty()) {
        Text("Secondary: ${muscles.secondary.joinToString { it.label }}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
