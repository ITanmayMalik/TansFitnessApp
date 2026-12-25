package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.ratedExerciseIds
import java.time.*

@Composable
internal fun HistoryScreen(
    saved: FitnessState,
    busy: Boolean,
    onRateWorkout: (String, ExerciseReaction?) -> Unit,
) {
    // Older versions also saved workouts that ended before the first set. They are not activity.
    val state = remember(saved) { saved.copy(history = saved.history.filter { it.sets.isNotEmpty() }) }
    var view by rememberSaveable { mutableStateOf("Summary") }
    val today = rememberToday()
    val points = remember(state) { GamificationEngine.pointsSummary(state) }
    val awards = remember(state) { GamificationEngine.activityAwards(state).values.associate { it.key to it.points } }
    val days = remember(state, today) { GamificationEngine.lastSevenDays(state, today) }
    val recentMinutes = remember(days) { days.sumOf { it.minutes } }
    val recentSteps = remember(days) { days.sumOf { it.steps } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Activity", style = MaterialTheme.typography.headlineLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Summary", "Badges").forEach { option ->
                SelectionChip(selected = view == option, onClick = { view = option }, label = { Text(option) })
            }
        }
        if (view == "Badges") {
            TieredBadges(state)
        } else {
            Text("${points.totalPoints} points", style = MaterialTheme.typography.headlineMedium)
            Text("Past 7 days · $recentMinutes active min · $recentSteps steps")
            TrainingCalendar(state)
            if (state.gpsSessions.isNotEmpty()) {
                Text("Outdoor workouts", style = MaterialTheme.typography.titleLarge)
                state.gpsSessions.take(10).forEach { workout ->
                    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.large) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(workout.title, style = MaterialTheme.typography.titleMedium, translate = workout.title == workout.kind.label)
                            Text("${formatClock(workout.durationSeconds)} · ${"%.2f".format(workout.distanceMeters / 1000)} km")
                        }
                    }
                }
            }
            if (state.history.isNotEmpty()) Text("Workout summaries", style = MaterialTheme.typography.titleLarge)
            state.history.take(10).forEach { workout ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(workout.plan.title, style = MaterialTheme.typography.titleMedium)
                        Text("${workout.activeMinutes()} min · ${workout.sets.size} sets · ${awards["w-${workout.id}"] ?: 0} points")
                        if (workout.ratedExerciseIds().isNotEmpty()) {
                            Text("More or less of these exercises?", style = MaterialTheme.typography.labelLarge)
                            ExerciseReactionButtons(workout.exerciseReaction,
                                onReaction = { onRateWorkout(workout.id, it) },
                                subject = "these exercises", enabled = !busy)
                        }

                    }
                }
            }
        }
    }
}

@Composable
private fun TieredBadges(state: FitnessState) {
    val records = remember(state.history, state.gpsSessions, state.dailyLogs) {
        val zone = ZoneId.systemDefault()
        val activeDates = (state.history.mapNotNull { it.finishedAt } + state.gpsSessions.map { it.startedAt })
            .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.distinct()
        listOf(
            Triple("Active days", activeDates.size, listOf(7, 14, 30, 60, 90)),
            Triple("Training sessions", state.history.size, listOf(1, 10, 30, 75, 150)),
            Triple("Strength sets", state.history.sumOf { it.sets.size }, listOf(20, 100, 300, 750, 1500)),
            Triple("Points", GamificationEngine.pointsSummary(state).totalPoints, listOf(1000, 5000, 10000, 25000, 50000)),
            Triple("Routes", state.gpsSessions.size, listOf(1, 10, 30, 75, 150)),
            Triple("Distance (km)", (state.gpsSessions.sumOf { it.distanceMeters } / 1000).toInt(), listOf(5, 25, 100, 250, 1000)),
            Triple("Steps", state.dailyLogs.values.sumOf { it.steps }, listOf(10000, 50000, 150000, 500000, 1000000)),
            Triple("Active minutes", state.history.sumOf { it.activeMinutes() } + state.gpsSessions.sumOf { it.durationSeconds / 60 },
                listOf(30, 150, 500, 1500, 5000)),
            Triple("Step goal days", state.dailyLogs.values.count { it.steps >= it.stepGoal }, listOf(1, 7, 30, 90, 180)),
            Triple("Three-day weeks", activeDates.groupBy { it.with(java.time.DayOfWeek.MONDAY) }.count { it.value.size >= 3 }, listOf(1, 4, 12, 26, 52)),
        )
    }
    BadgeGrid(records)
}
