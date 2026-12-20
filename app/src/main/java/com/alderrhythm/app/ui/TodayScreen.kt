package com.alderrhythm.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.alderrhythm.app.domain.FitnessState
import com.alderrhythm.app.domain.Focus
import com.alderrhythm.app.domain.SessionPlan
import com.alderrhythm.app.domain.WeeklyPlan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun TodayScreen(
    plan: WeeklyPlan,
    state: FitnessState,
    onSession: (Int) -> Unit,
    onResume: () -> Unit,
    onProfile: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val recent = state.history.count { workout ->
        val completed = workout.finishedAt ?: return@count false
        !workout.endedEarly && !Instant.ofEpochMilli(completed).atZone(zone).toLocalDate().isBefore(today.minusDays(6))
    }
    val lastDay = state.history.firstOrNull { !it.endedEarly }?.plan?.dayIndex
    val next = if (lastDay == null) plan.days.firstOrNull()
    else plan.days.firstOrNull { it.dayIndex > lastDay } ?: plan.days.firstOrNull()
    val draft = state.draft

    ScreenColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { RhythmIcon(RhythmSymbol.MARK) }
            }
            Text("Alder Rhythm", style = MaterialTheme.typography.titleLarge)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d")), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text("Your home plan", style = MaterialTheme.typography.displaySmall)
        }
        if (draft != null || next != null) {
            val shown = draft?.plan ?: requireNotNull(next)
            TrainingHero(
                title = if (draft == null) "Session ${shown.dayIndex + 1}" else "Workout in progress",
                subtitle = if (draft == null) "Up next · ${shown.minutes} min · ${shown.exercises.size} movements"
                else "${draft.sets.size} of ${shown.exercises.sumOf { it.sets }} sets logged",
                action = if (draft == null) "Check in" else "Resume workout",
                onStart = { if (draft == null) onSession(shown.dayIndex) else onResume() },
            )
        }
        if (plan.days.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlanMetric("${plan.days.size}", "sessions planned", RhythmSymbol.CALENDAR, Modifier.weight(1f))
                PlanMetric("$recent", "logged in 7 days", RhythmSymbol.CHART, Modifier.weight(1f))
            }
            Spacer(Modifier.height(3.dp))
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
                    if (plan.days.isEmpty()) FilledTonalButton(onClick = onProfile) { Text("Open profile") }
                }
            }
        }
    }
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
                Modifier.fillMaxWidth(0.73f).heightIn(min = 220.dp).padding(horizontal = 22.dp, vertical = 20.dp),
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
                            shape = MaterialTheme.shapes.small,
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
                val names = session.exercises.take(3).map { it.exercise.name }
                val remaining = session.exercises.size - names.size
                val preview = names.joinToString(" · ") + if (remaining > 0) " · +$remaining more" else ""
                Text(
                    preview,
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
