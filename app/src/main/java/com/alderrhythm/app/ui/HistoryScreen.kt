package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import java.text.DateFormat
import java.util.Date

@Composable
internal fun HistoryScreen(history: List<Workout>, unit: WeightUnit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val exercises = history.flatMap { it.sets }.map { it.exercise }.distinctBy { it.id }.sortedBy { it.name }
    if (selected == null) {
        Text("Your history", style = MaterialTheme.typography.headlineLarge)
        Text("See your workouts and how each movement is progressing.")
        if (history.isEmpty()) Text("Your completed workouts will appear here.")
        if (exercises.isNotEmpty()) {
            Text("Exercise progress", style = MaterialTheme.typography.titleLarge)
            exercises.forEach { exercise ->
                OutlinedButton(onClick = { selected = exercise.id }, modifier = Modifier.fillMaxWidth()) {
                    Text("${exercise.name}  →")
                }
            }
        }
        Text("Workouts", style = MaterialTheme.typography.titleLarge)
        history.sortedByDescending { it.startedAt }.forEach { workout ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(workout.plan.title + if (workout.endedEarly) " · Partial workout" else "", style = MaterialTheme.typography.titleMedium)
                    Text(DateFormat.getDateInstance().format(Date(workout.startedAt)))
                    workout.sets.groupBy { it.exercise.name }.forEach { (name, sets) ->
                        Text("$name · ${sets.size} sets")
                        sets.forEach { Text("${it.amount} ${label(it.exercise.targetUnit).lowercase()} · ${loadLabel(it.load, unit)} · effort ${it.effort}/10", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    } else {
        val id = selected
        val sessions = history.sortedBy { it.startedAt }.mapNotNull { workout ->
            val sets = workout.sets.filter { it.exercise.id == id }
            if (sets.isEmpty()) null else workout to sets
        }
        TextButton(onClick = { selected = null }) { Text("← All history") }
        Text(sessions.firstOrNull()?.second?.firstOrNull()?.exercise?.name ?: "Exercise", style = MaterialTheme.typography.headlineLarge)
        Text("Your sessions", style = MaterialTheme.typography.titleLarge)
        if (sessions.size >= 2) {
            val first = sessions.first().second
            val last = sessions.last().second
            Text("First to latest: ${first.size} sets → ${last.size} sets · best amount ${first.maxOf { it.amount }} → ${last.maxOf { it.amount }}")
        }
        sessions.forEach { (workout, sets) ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(DateFormat.getDateInstance().format(Date(workout.startedAt)), style = MaterialTheme.typography.titleMedium)
                    sets.forEachIndexed { index, set ->
                        Text("Set ${index + 1} · ${set.amount} ${label(set.exercise.targetUnit).lowercase()} · ${loadLabel(set.load, unit)} · effort ${set.effort}/10")
                    }
                }
            }
        }
    }
}
