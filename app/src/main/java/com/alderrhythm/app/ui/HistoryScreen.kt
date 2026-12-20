package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import java.text.DateFormat
import java.util.Date

private enum class HistoryView(val title: String) { WORKOUTS("Workouts"), MOVEMENTS("By exercise") }

@Composable
internal fun HistoryScreen(history: List<Workout>, unit: WeightUnit) {
    var view by rememberSaveable { mutableStateOf(HistoryView.WORKOUTS) }
    var exerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    var workoutId by rememberSaveable { mutableStateOf<String?>(null) }
    val workouts = remember(history) { history.sortedByDescending { it.startedAt } }
    val exercises = remember(history) {
        history.asSequence().flatMap { it.sets.asSequence() }.map { it.exercise }.distinctBy { it.id }.sortedBy { it.name }.toList()
    }
    val selection = exerciseId ?: workoutId
    fun closeDetails() { exerciseId = null; workoutId = null }
    BackHandler(enabled = selection != null, onBack = ::closeDetails)

    AnimatedContent(
        targetState = selection,
        label = "Activity details",
        transitionSpec = { fadeIn() togetherWith fadeOut() },
    ) { selected ->
        if (selected == null) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Activity", style = MaterialTheme.typography.displaySmall)
                    Text(
                        "${workouts.size} ${if (workouts.size == 1) "session" else "sessions"} · ${workouts.sumOf { it.sets.size }} sets logged",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PrimaryTabRow(view.ordinal, containerColor = MaterialTheme.colorScheme.background) {
                    HistoryView.entries.forEach { option ->
                        Tab(option == view, onClick = { view = option }, text = { Text(option.title) })
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (workouts.isEmpty() || (view == HistoryView.MOVEMENTS && exercises.isEmpty())) {
                        item {
                            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Your first workout awaits", style = MaterialTheme.typography.titleLarge)
                                    Text("Completed sessions and logged sets will appear here.")
                                }
                            }
                        }
                    } else if (view == HistoryView.WORKOUTS) {
                        items(workouts, key = { it.id }) { workout ->
                            HistoryRow(workout.plan.title, historyDate(workout.startedAt) + " · ${workout.sets.size} sets", workout.endedEarly) {
                                workoutId = workout.id
                            }
                        }
                    } else {
                        items(exercises, key = { it.id }) { exercise ->
                            val appearances = workouts.count { workout -> workout.sets.any { it.exercise.id == exercise.id } }
                            HistoryRow(exercise.name, "$appearances ${if (appearances == 1) "session" else "sessions"}") { exerciseId = exercise.id }
                        }
                    }
                }
            }
        } else {
            val exercise = exercises.firstOrNull { it.id == selected }
            val workout = workouts.firstOrNull { it.id == selected }
            ScreenColumn {
                SectionBack("All activity", ::closeDetails)
                Text(exercise?.name ?: workout?.plan?.title ?: "Session", style = MaterialTheme.typography.headlineLarge)
                if (exercise != null) {
                    val sessions = workouts.mapNotNull { session ->
                        val sets = session.sets.filter { it.exercise.id == exercise.id }
                        if (sets.isEmpty()) null else session to sets
                    }
                    if (sessions.size >= 2) {
                        val first = sessions.last().second.maxOf { it.amount }
                        val latest = sessions.first().second.maxOf { it.amount }
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Best ${label(exercise.targetUnit).lowercase()} in your first and latest sessions", style = MaterialTheme.typography.labelLarge)
                                Text("$first → $latest", style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                    }
                    sessions.forEach { (session, sets) -> SetSummary(historyDate(session.startedAt), sets, unit) }
                } else if (workout != null) {
                    Text(historyDate(workout.startedAt) + if (workout.endedEarly) " · Partial session" else "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    workout.sets.groupBy { it.slot }.values.forEach { sets -> SetSummary(sets.first().exercise.name, sets, unit) }
                    if (workout.sets.isEmpty()) Text("No sets logged.")
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(title: String, detail: String, partial: Boolean = false, onClick: () -> Unit) {
    Card(
        onClick, Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Row(
            Modifier.padding(15.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail + if (partial) " · Partial" else "", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RhythmIcon(RhythmSymbol.NEXT)
        }
    }
}

@Composable
private fun SetSummary(title: String, sets: List<SetLog>, unit: WeightUnit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            sets.forEachIndexed { index, set ->
                val amount = "${set.amount} ${label(set.exercise.targetUnit).lowercase()}"
                Text("Set ${index + 1} · $amount · ${loadLabel(set.load, unit)} · effort ${set.effort}/10")
            }
        }
    }
}

private fun historyDate(epoch: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(epoch))
