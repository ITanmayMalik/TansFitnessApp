package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.WeekSchedule
import java.time.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

@Composable
internal fun HistoryScreen(
    state: FitnessState, unit: WeightUnit,
    onOpenRoute: (GpsSession) -> Unit,
    onToggleActivityCheer: (String) -> Unit,
    onEnableFollowers: (Boolean) -> Unit,
    onAddBuddy: (String, String) -> Unit,
    onRemoveBuddy: (String) -> Unit,
    onToggleBuddyCheer: (String) -> Unit,
) {
    var view by rememberSaveable { mutableStateOf("Summary") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf(false) }
    val points = GamificationEngine.pointsSummary(state)
    val awards = GamificationEngine.activityAwards(state).values.associate { it.key to it.points }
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
            val days = GamificationEngine.lastSevenDays(state)
            Text("Past 7 days · ${days.sumOf { it.minutes }} active min · ${days.sumOf { it.steps }} steps")
            MonthlyCalendar(state)
            if (state.gpsSessions.isNotEmpty()) {
                Text("Routes", style = MaterialTheme.typography.titleLarge)
                state.gpsSessions.take(10).forEach { route ->
                    OutlinedButton(onClick = { onOpenRoute(route) }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                        Text("${route.title} · ${"%.2f".format(route.distanceMeters / 1000)} km")
                    }
                }
            }
            if (state.history.isNotEmpty()) Text("Workout summaries", style = MaterialTheme.typography.titleLarge)
            state.history.take(10).forEach { workout ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(workout.plan.title, style = MaterialTheme.typography.titleMedium)
                        Text("${workout.activeMinutes()} min · ${workout.sets.size} sets · ${awards["w-${workout.id}"] ?: 0} points")
                        OutlinedButton(enabled = !sharing, onClick = {
                            sharing = true
                            scope.launch {
                                try { shareWorkoutImage(context, workout, awards["w-${workout.id}"] ?: 0) }
                                catch (cancelled: CancellationException) { throw cancelled }
                                catch (_: Exception) { shareError = true }
                                finally { sharing = false }
                            }
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Share summary") }
                    }
                }
            }
            if (shareError) Text("The image could not be shared.", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun MonthlyCalendar(state: FitnessState) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val month = YearMonth.from(today).plusMonths(offset.toLong())
    val training = state.profile?.let(WeekSchedule::effectiveDays).orEmpty()
    val completed = state.history.mapNotNull { it.finishedAt }.map {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
    }.toSet() + state.gpsSessions.map {
        Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { offset-- }, modifier = Modifier.heightIn(min = 48.dp)) { Text("‹") }
            Text("${month.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${month.year}", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { offset++ }, modifier = Modifier.heightIn(min = 48.dp)) { Text("›") }
        }
        Row { listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, Modifier.weight(1f)) } }
        val blank = month.atDay(1).dayOfWeek.value - 1
        val slots = (List(blank) { 0 } + (1..month.lengthOfMonth()).toList()).toMutableList()
        while (slots.size % 7 != 0) slots.add(0)
        slots.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { day ->
                    val date = if (day == 0) null else month.atDay(day)
                    val done = date in completed
                    val planned = date?.dayOfWeek?.value in training
                    Surface(Modifier.weight(1f).heightIn(min = 54.dp), shape = MaterialTheme.shapes.small,
                        color = when {
                            done -> MaterialTheme.colorScheme.primary
                            planned -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        contentColor = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            if (date != null) {
                                Text(day.toString())
                                Text(if (done) "✓" else if (planned) "•" else "–")
                            }
                        }
                    }
                }
            }
        }
        Text("✓ Completed   • Workout   – Rest", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TieredBadges(state: FitnessState) {
    val zone = ZoneId.systemDefault()
    val activeDates = (state.history.mapNotNull { it.finishedAt } + state.gpsSessions.map { it.startedAt })
        .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.distinct()
    val records = listOf(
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
    val tiers = listOf("Bronze", "Silver", "Gold", "Diamond", "Platinum")
    records.forEach { (name, count, thresholds) ->
        val achieved = thresholds.count { count >= it }
        val next = thresholds.getOrNull(achieved)
        Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(if (achieved == 0) "Working toward Bronze" else tiers[achieved - 1])
                Text(if (next == null) "Platinum earned · $count" else "$count / $next · Next ${tiers[achieved]}")
                LinearProgressIndicator(progress = { if (next == null) 1f else (count.toFloat() / next).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
