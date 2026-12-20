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
            val exercise = exerciseId?.let { id -> exercises.firstOrNull { it.id == id } }
            val workout = if (exercise == null) workoutId?.let { id -> workouts.firstOrNull { it.id == id } } else null
            ScreenColumn {
                SectionBack("All activity", ::closeDetails)
                Text(exercise?.name ?: workout?.plan?.title ?: "Session", style = MaterialTheme.typography.headlineLarge)
                if (exercise != null) {
                    val sessions = workouts.mapNotNull { session ->
                        val sets = session.sets.filter { it.exercise.id == exercise.id }
                        if (sets.isEmpty()) null else session to sets
                    }
                    if (sessions.size >= 2) {
                        val (firstSession, firstSets) = sessions.last()
                        val (latestSession, latestSets) = sessions.first()
                        val firstBest = firstSets.maxWith(compareBy<SetLog>({ it.load.grams ?: it.load.band?.ordinal ?: 0 }, { it.amount }))
                        val latestBest = latestSets.maxWith(compareBy<SetLog>({ it.load.grams ?: it.load.band?.ordinal ?: 0 }, { it.amount }))
                        val unitText = label(exercise.targetUnit).lowercase()
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Best set comparison", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "First (${historyDate(firstSession.startedAt)}): ${firstBest.amount} $unitText · ${loadLabel(firstBest.load, unit)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    "Latest (${historyDate(latestSession.startedAt)}): ${latestBest.amount} $unitText · ${loadLabel(latestBest.load, unit)}",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                        }
                    }
                    sessions.forEach { (session, sets) -> SetSummary(historyDate(session.startedAt), sets, unit) }
                } else if (workout != null) {
                    val meta = buildList {
                        add(historyDate(workout.startedAt))
                        if (workout.plan.lighter) add("Lighter session")
                        if (workout.endedEarly) add("Partial session")
                    }.joinToString(" · ")
                    Text(meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val checkInNotes = listOfNotNull(
                        workout.checkIn.sleep.takeIf { it > Severity.NONE }?.let { "Poor sleep: ${label(it)}" },
                        workout.checkIn.lowEnergy.takeIf { it > Severity.NONE }?.let { "Low energy: ${label(it)}" },
                        workout.checkIn.hotFlashes.takeIf { it > Severity.NONE }?.let { "Hot flashes: ${label(it)}" },
                        workout.checkIn.jointPain.takeIf { it > Severity.NONE }?.let { "Joint pain: ${label(it)}" },
                    )
                    if (checkInNotes.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Check-in", style = MaterialTheme.typography.labelLarge)
                                Text(checkInNotes.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    workout.sets.groupBy { it.slot }.toSortedMap().values.forEach { sets ->
                        SetSummary(sets.first().exercise.name, sets, unit)
                    }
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
