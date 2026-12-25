package com.alderrhythm.app.ui

import com.alderrhythm.app.i18n.AppLanguage
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.WeekSchedule
import com.alderrhythm.app.engine.guidedQuickWorkouts
import java.time.Instant
import java.time.ZoneId

import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.targetMusclesLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun TodayScreen(
    plan: WeeklyPlan,
    previewPlan: WeeklyPlan,
    state: FitnessState,
    reducedMotion: Boolean,
    onSession: (Int) -> Unit,
    onResume: () -> Unit,
    onOpenTrack: () -> Unit,
    stepAccess: StepAccess,
    onSetSteps: (String, Int) -> Unit,
) {
    val profile = state.profile ?: return
    val today = rememberToday()
    val todayIso = remember(today) { today.toString() }
    val dateLabel = remember(today) { today.format(DateTimeFormatter.ofPattern("EEE, d MMM", AppLanguage.locale)) }
    val points = remember(state, today) { GamificationEngine.pointsSummary(state, today) }
    val todayLog = state.dailyLogs[todayIso] ?: DailyWellnessLog(todayIso, stepGoal = state.stepGoal)
    val stepGoal = state.stepGoal.coerceAtLeast(1)

    val isClearancePending = plan.days.isEmpty() && profile.health.cardiovascularConcern && !profile.health.cardiovascularCleared
    val displayPlan = if (plan.days.isNotEmpty()) plan else previewPlan
    val week = remember(profile, displayPlan) { WeekSchedule.week(profile, displayPlan.days, today) }
    val todayDay = week.first()
    val doneToday = remember(state.history, todayIso) {
        val zone = ZoneId.systemDefault()
        val guidedTitles = guidedQuickWorkouts.mapTo(mutableSetOf()) { it.title }
        state.history.filter {
            it.sets.isNotEmpty() && it.plan.guidedId == null && it.plan.title !in guidedTitles &&
                it.finishedAt != null && Instant.ofEpochMilli(it.finishedAt).atZone(zone).toLocalDate() == today
        }
            .map { it.plan.dayIndex }.toSet()
    }
    val nextToday = todayDay.sessions.firstOrNull { it.dayIndex !in doneToday }
    val nextWorkoutDay = week.drop(1).firstOrNull { !it.isRest }

    var showStepsDialog by rememberSaveable { mutableStateOf(false) }
    var stepsInput by rememberSaveable { mutableStateOf(todayLog.steps.toString()) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }

    if (showGuidance) GuidanceBottomSheet(onDismiss = { showGuidance = false })
    if (showStepsDialog) {
        ManualNumberDialog(
            title = "Set today's steps",
            label = "Steps",
            value = stepsInput,
            onValueChange = { stepsInput = it.filter(Char::isDigit).take(6) },
            onDismiss = { showStepsDialog = false },
            onConfirm = {
                stepsInput.toIntOrNull()?.let { onSetSteps(todayIso, it) }
                showStepsDialog = false
            },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(profile.personal.photoJpegBase64, Modifier.size(46.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Tan's Fitness App", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Today, $dateLabel · ${profile.daysPerWeek} workouts a week · ${profile.minutesPerSession}m",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    RhythmIcon(RhythmSymbol.STAR, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("${points.totalPoints} pts · Lv ${points.level}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
        }

        if (isClearancePending) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Preview mode · Clinician clearance pending", style = MaterialTheme.typography.titleMedium)
                    Text("You can review your tailored home plan below. When your clinician clears exercise, update that toggle in the Profile tab.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { showGuidance = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) { Text("View medical guidance") }
                }
            }
        }

        // Hero: only today's workout can be started. Rest days and finished days show what comes next.
        val activeDraft = state.draft
        val heroTitle = when {
            activeDraft != null -> activeDraft.plan.title
            nextToday != null -> nextToday.title
            todayDay.isRest -> "Rest day"
            else -> "Done for today"
        }
        val heroMeta = when {
            activeDraft != null -> "${activeDraft.sets.size} ${if (activeDraft.sets.size == 1) "set" else "sets"} logged · Ready to resume"
            nextToday != null -> "${nextToday.minutes} min · ${nextToday.exercises.size} exercises" +
                if (todayDay.sessions.size > 1) " · session ${todayDay.sessions.indexOf(nextToday) + 1} of ${todayDay.sessions.size}" else ""
            todayDay.isRest -> nextWorkoutDay?.let { "Recover well. Next workout: ${it.date.format(DateTimeFormatter.ofPattern("EEEE", AppLanguage.locale))}" } ?: "Recover well"
            else -> "Great work. Your next workout is ${nextWorkoutDay?.date?.format(DateTimeFormatter.ofPattern("EEEE", AppLanguage.locale)) ?: "coming up"}."
        }
        val heroExercise = (activeDraft?.plan ?: nextToday ?: nextWorkoutDay?.sessions?.firstOrNull())?.exercises?.getOrNull(1)
            ?: (activeDraft?.plan ?: nextToday ?: nextWorkoutDay?.sessions?.firstOrNull())?.exercises?.firstOrNull()

        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(pumpHeroGradient()).padding(18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        when {
                            activeDraft != null -> "ACTIVE WORKOUT"
                            nextToday != null -> "TODAY'S WORKOUT"
                            else -> "TODAY"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    Text(
                        heroTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(heroMeta, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.92f))
                    if (activeDraft != null || nextToday != null) {
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = {
                                when {
                                    activeDraft != null -> onResume()
                                    nextToday != null && !isClearancePending -> onSession(nextToday.dayIndex)
                                }
                            },
                            enabled = activeDraft != null || !isClearancePending,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = PumpCoralDeep,
                                disabledContainerColor = Color.White.copy(alpha = 0.65f),
                                disabledContentColor = PumpInk.copy(alpha = 0.65f),
                            ),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                when {
                                    activeDraft != null -> "Resume workout"
                                    isClearancePending -> "Clearance pending"
                                    else -> "Start workout"
                                },
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
                if (heroExercise != null) {
                    Column(
                        Modifier.width(104.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AnimatedCoachThumbnail(
                            exerciseId = heroExercise.exercise.id,
                            exerciseName = heroExercise.exercise.name,
                            reducedMotion = reducedMotion,
                            modifier = Modifier.size(104.dp),
                        )
                        Text(
                            heroExercise.exercise.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Weekly plan
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Your week", style = MaterialTheme.typography.titleLarge)
            val dark = LocalIsDark.current
            val restCardFill = if (dark) Color(0xFF1A202E) else Color(0xFFEEF3F8)
            val restCardBorder = if (dark) Color(0xFF333D54) else Color(0xFFCBD6E4)
            val restAccent = if (dark) Color(0xFF93A3BD) else Color(0xFF53637C)
            week.forEachIndexed { index, day ->
                val isToday = index == 0
                val isRest = day.isRest
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = when {
                        isToday -> MaterialTheme.colorScheme.primaryContainer
                        isRest -> restCardFill
                        else -> MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    border = if (!isToday && isRest) BorderStroke(1.dp, restCardBorder) else null,
                    shadowElevation = if (isToday || isRest) 0.dp else 1.dp,
                ) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.width(54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                day.date.format(DateTimeFormatter.ofPattern("EEE", AppLanguage.locale)),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (!isToday && isRest) restAccent else MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "${day.date.dayOfMonth}",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (!isToday && isRest) restAccent else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isRest) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Rest day", style = MaterialTheme.typography.titleMedium, color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer else restAccent)
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (dark) Color(0xFF252E42) else Color(0xFFDFE8F2),
                                    ) {
                                        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            RhythmIcon(RhythmSymbol.MOON, Modifier.size(11.dp), tint = restAccent)
                                            Text("Rest", style = MaterialTheme.typography.labelSmall, color = restAccent)
                                        }
                                    }
                                }
                                Text("Walk, stretch or just recover.", style = MaterialTheme.typography.bodySmall, color = if (isToday) MaterialTheme.colorScheme.onSurfaceVariant else restAccent)
                            } else {
                                day.sessions.forEachIndexed { sIndex, session ->
                                    val done = isToday && session.dayIndex in doneToday
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        val slot = if (day.sessions.size > 1) (if (sIndex == 0) "Morning · " else "Evening · ") else ""
                                        Text(
                                            "$slot${session.title}${if (done) " · done" else ""}",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            "${session.minutes} min · " + session.exercises
                                                .filter { sessionPhase(it.exercise) == SessionPhase.STRENGTH }
                                                .take(3).joinToString(", ") { it.exercise.name }
                                                .ifBlank { session.exercises.take(3).joinToString(", ") { it.exercise.name } },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Today's exercises
        val lineup = activeDraft?.plan ?: nextToday
        if (lineup != null) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Today's exercises (${lineup.exercises.size})", style = MaterialTheme.typography.titleLarge)
                    Text("${lineup.minutes} min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                lineup.exercises.forEachIndexed { index, rx ->
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 1.dp) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AnimatedCoachThumbnail(
                                exerciseId = rx.exercise.id,
                                exerciseName = rx.exercise.name,
                                reducedMotion = reducedMotion,
                                animate = index < 2,
                                modifier = Modifier.size(62.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    "${sessionPhase(rx.exercise).title} · ${targetMusclesLabel(rx.exercise)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text("${index + 1}. ${rx.exercise.name}", style = MaterialTheme.typography.titleMedium)
                                val setsText = if (rx.sets == 1) "1 set" else "${rx.sets} sets"
                                val unitText = if (rx.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
                                Text(
                                    "$setsText · ${rx.target()} $unitText · ${loadLabel(rx.load, profile.unit)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Steps, counted by the phone's step sensor
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 1.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                            RhythmIcon(RhythmSymbol.SHOE, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Column {
                            Text("Steps", style = MaterialTheme.typography.titleMedium)
                            Text("%,d / %,d".format(todayLog.steps, stepGoal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextButton(onClick = { stepsInput = todayLog.steps.takeIf { it > 0 }?.toString().orEmpty(); showStepsDialog = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Edit") }
                }
                LinearProgressIndicator(
                    progress = { (todayLog.steps.toFloat() / stepGoal.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                    color = PumpCoral,
                    trackColor = MaterialTheme.colorScheme.primaryContainer,
                )
                Text(
                    when (stepAccess.status) {
                        StepStatus.COUNTING -> "Counted automatically by your phone."
                        StepStatus.NOT_ALLOWED -> "Allow physical activity and your phone counts steps for you."
                        StepStatus.NO_SENSOR -> "This phone has no step sensor. Tap Edit to add your steps."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (stepAccess.status == StepStatus.NOT_ALLOWED) {
                    Button(onClick = stepAccess.allow, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Count my steps") }
                }
                FilledTonalButton(onClick = onOpenTrack, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Track a walk or ride on the map") }
            }
        }

        TextButton(onClick = { showGuidance = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Research & medical guidance (WHC/BMS & NHS)")
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun KpiMini(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun badgeSymbol(id: BadgeId): RhythmSymbol = when (id) {
    BadgeId.FIRST_RHYTHM -> RhythmSymbol.STAR
    BadgeId.STRENGTH_BUILDER -> RhythmSymbol.BOLT
    BadgeId.STEP_EXPLORER -> RhythmSymbol.SHOE
    BadgeId.OUTDOOR_RIDER -> RhythmSymbol.PIN
    BadgeId.SEVEN_SESSION_MILESTONE -> RhythmSymbol.CALENDAR
    BadgeId.BALANCED_WEEK -> RhythmSymbol.HEART
    BadgeId.FIVE_MIN_SPARK -> RhythmSymbol.FLAME
    BadgeId.THOUSAND_POINT_CLUB -> RhythmSymbol.TROPHY
}

@Composable
private fun ManualNumberDialog(
    title: String,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        },
    )
}
