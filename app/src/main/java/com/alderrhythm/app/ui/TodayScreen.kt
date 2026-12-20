package com.alderrhythm.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.R
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.gradualWeeklyMinutesGoal
import com.alderrhythm.app.engine.movementById
import com.alderrhythm.app.engine.sessionPhase
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayScreen(
    plan: WeeklyPlan,
    state: FitnessState,
    onSession: (Int) -> Unit,
    onResume: () -> Unit,
    onProfile: () -> Unit,
    onLogQuickActivity: (String, Exercise, Int) -> Unit,
    onRestDay: (String?) -> Unit,
    onStartRestorative: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val todayIso = today.toString()
    val isRestDay = state.restDayDate == todayIso
    val weekStart = today.minusDays(6)

    val recentWorkouts = state.history.filter { workout ->
        val completed = workout.finishedAt ?: return@filter false
        !Instant.ofEpochMilli(completed).atZone(zone).toLocalDate().isBefore(weekStart)
    }
    val strengthDays = recentWorkouts
        .filter { w -> !w.endedEarly && w.sets.any { it.exercise.focus in setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL) } }
        .mapNotNull { w -> w.finishedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } }
        .distinct()
        .size
    val activeMinutes = recentWorkouts.sumOf { w ->
        val timedSecs = w.sets.filter { it.exercise.targetUnit == TargetUnit.SECONDS && it.exercise.focus == Focus.CARDIO }.sumOf { it.amount }
        when {
            timedSecs >= 60 -> timedSecs / 60
            w.sets.isNotEmpty() && !w.endedEarly -> w.plan.minutes
            w.sets.isNotEmpty() -> (w.sets.size * 3).coerceAtMost(w.plan.minutes)
            else -> 0
        }
    }
    val weeklyGoal = gradualWeeklyMinutesGoal(state.profile?.experience ?: Experience.NEW)

    val lastDay = state.history.firstOrNull { !it.endedEarly && it.sets.any { s -> s.exercise.focus in setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL) } }?.plan?.dayIndex
    val next = if (lastDay == null) plan.days.firstOrNull()
    else plan.days.firstOrNull { it.dayIndex > lastDay } ?: plan.days.firstOrNull()
    val draft = state.draft

    var showQuickLog by remember { mutableStateOf(false) }
    var showGuidance by remember { mutableStateOf(false) }

    ScreenColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { RhythmIcon(RhythmSymbol.MARK) }
            }
            Column {
                Text("SteadyRise", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Strength, walking & restorative movement",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d")), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text("Your home plan", style = MaterialTheme.typography.displaySmall)
        }
        if (isRestDay && draft == null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rest day noted", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Recovery helps your body adapt. Come back whenever you’re ready — no streak pressure.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onStartRestorative,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Try gentle breathing") }
                        TextButton(
                            onClick = { onRestDay(null) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Clear rest day") }
                    }
                }
            }
        }
        if (draft != null || next != null) {
            val shown = draft?.plan ?: requireNotNull(next)
            TrainingHero(
                title = if (draft == null) "Session ${shown.dayIndex + 1}" else "Workout in progress",
                subtitle = if (draft == null) "Up next · ${shown.minutes} min · Warm-up to cool-down"
                else "${draft.sets.size} of ${shown.exercises.sumOf { it.sets }} sets logged",
                action = if (draft == null) "Check in" else "Resume workout",
                onStart = { if (draft == null) onSession(shown.dayIndex) else onResume() },
            )
        }
        if (plan.days.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlanMetric("$strengthDays/${plan.days.size}+", "strength days (7d)", RhythmSymbol.CALENDAR, Modifier.weight(1f))
                PlanMetric("${activeMinutes}/${weeklyGoal}m", "gradual weekly goal", RhythmSymbol.CHART, Modifier.weight(1f))
            }
            Text(
                "Toward NHS 150 min/week guidance at your own pace — not a mandatory starting rule.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (draft == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { showQuickLog = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("+ Log walk / movement") }
                    if (!isRestDay) {
                        OutlinedButton(
                            onClick = { onRestDay(todayIso) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Take a rest day") }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text("Weekly sessions", style = MaterialTheme.typography.headlineMedium)
            if (draft != null) {
                Text(
                    "Resume or finish your active workout to start another session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            plan.days.forEach { session ->
                SessionRow(session, session.dayIndex == next?.dayIndex, draft != null) { onSession(session.dayIndex) }
            }
        }
        if (plan.notices.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (plan.days.isEmpty()) "Before starting" else "Training notes", style = MaterialTheme.typography.titleMedium)
                    plan.notices.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (plan.days.isEmpty()) FilledTonalButton(onClick = onProfile) { Text("Open profile") }
                        TextButton(onClick = { showGuidance = true }) { Text("Research & medical guidance") }
                    }
                }
            }
        }
    }

    if (showQuickLog) {
        QuickActivityDialog(
            onDismiss = { showQuickLog = false },
            onLog = { title, exercise, seconds ->
                showQuickLog = false
                onLogQuickActivity(title, exercise, seconds)
            },
        )
    }
    if (showGuidance) GuidanceSourcesDialog { showGuidance = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickActivityDialog(
    onDismiss: () -> Unit,
    onLog: (String, Exercise, Int) -> Unit,
) {
    val options = remember {
        listOfNotNull(
            movementById("walk")?.exercise?.let { "Easy walking" to it },
            movementById("bike")?.exercise?.let { "Stationary cycling" to it },
            movementById("breath")?.exercise?.let { "Restorative breathing" to it },
        )
    }
    var selectedIdx by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(15) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log walk or movement") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Add easy walking, cycling, or restorative time directly to your weekly total.", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEachIndexed { idx, (labelText, _) ->
                        FilterChip(selected = selectedIdx == idx, onClick = { selectedIdx = idx }, label = { Text(labelText) })
                    }
                }
                Text("Duration", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 20, 30).forEach { m ->
                        FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") })
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(onClick = {
                val (title, ex) = options.getOrNull(selectedIdx) ?: return@TextButton
                onLog(title, ex, minutes * 60)
            }) { Text("Save") }
        },
    )
}

@Composable
private fun TrainingHero(title: String, subtitle: String, action: String, onStart: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(Color(0xFF351429))) {
        Image(
            painterResource(R.drawable.alder_training_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    0f to Color(0xF5271023), 0.52f to Color(0xE036142C), 1f to Color(0x15301027),
                ),
            ),
        )
        CompositionLocalProvider(LocalContentColor provides Color(0xFFFFEFF7)) {
            Column(
                Modifier.fillMaxWidth(0.73f).heightIn(min = 216.dp).padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                Text(title, style = MaterialTheme.typography.headlineMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFF5D4E3))
                Button(
                    onClick = onStart,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD9E7), contentColor = Color(0xFF511435)),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(action)
                    Spacer(Modifier.width(8.dp))
                    RhythmIcon(RhythmSymbol.NEXT, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PlanMetric(value: String, caption: String, icon: RhythmSymbol, modifier: Modifier = Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                    RhythmIcon(icon, Modifier.size(19.dp))
                }
                Text(value, style = MaterialTheme.typography.headlineMedium)
            }
            Text(caption, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SessionRow(session: SessionPlan, next: Boolean, inProgress: Boolean, onClick: () -> Unit) {
    val strength = session.exercises.any { it.exercise.focus in setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL) }
    val label = if (strength) "Strength session" else "Movement session"
    val phases = session.exercises.map { sessionPhase(it.exercise).title }.distinct().joinToString(" · ")
    Card(
        onClick = onClick,
        enabled = !inProgress,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (next) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (next) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                    Text((session.dayIndex + 1).toString().padStart(2, '0'), style = MaterialTheme.typography.titleMedium)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Session ${session.dayIndex + 1} · $label", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                    if (next && !inProgress) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Text(
                                "Up next",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                Text("${session.minutes} min · ${session.exercises.size} movements", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    phases,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!inProgress) RhythmIcon(RhythmSymbol.NEXT)
        }
    }
}
