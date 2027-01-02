package com.alderrhythm.app.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.*
import com.alderrhythm.app.i18n.AppLanguage
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun TodayScreen(
    plan: WeeklyPlan,
    previewPlan: WeeklyPlan,
    state: FitnessState,
    reducedMotion: Boolean,
    onSession: (Int) -> Unit,
    onResume: () -> Unit,
    onRestorative: () -> Unit,
    stepAccess: StepAccess,
    onSetSteps: (String, Int) -> Unit,
    onOpenCustomWorkout: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenMuscles: () -> Unit,
    onLogActivity: () -> Unit,
    onAddActivity: (String, Exercise, Int, Long?) -> Unit,
) {
    val profile = state.profile ?: return
    val today = rememberToday()
    val todayIso = today.toString()
    val dateLabel = today.format(DateTimeFormatter.ofPattern("EEEE, d MMM", AppLanguage.locale))
    val points = remember(state, today) { GamificationEngine.pointsSummary(state, today) }
    val todayLog = state.dailyLogs[todayIso] ?: DailyWellnessLog(todayIso, stepGoal = state.stepGoal)
    val stepGoal = state.stepGoal.coerceAtLeast(1)
    val clearancePending = profile.health.cardiovascularConcern && !profile.health.cardiovascularCleared
    // An empty normal plan must stay empty. Only clearance preview mode uses the preview plan.
    val displayPlan = if (clearancePending && plan.days.isEmpty()) previewPlan else plan
    val week = remember(profile, displayPlan, today) { WeekSchedule.week(profile, displayPlan.days, today) }
    val calendarStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val calendar = remember(profile, displayPlan, calendarStart) { WeekSchedule.week(profile, displayPlan.days, calendarStart) }
    val doneToday = completedPlanDays(state.history, today)
    val nextToday = week.first().sessions.firstOrNull { it.dayIndex !in doneToday }
    val nextDay = week.drop(1).firstOrNull { !it.isRest }
    val draft = state.draft
    var planDate by rememberSaveable { mutableStateOf<String?>(null) }
    var overviewIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var overviewDate by rememberSaveable { mutableStateOf<String?>(null) }
    var showStepsDialog by rememberSaveable(todayIso) { mutableStateOf(false) }
    var stepsInput by rememberSaveable(todayIso) { mutableStateOf(todayLog.steps.toString()) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }
    // Held here so each screen keeps its place while a screen opened from it is showing.
    val homeScroll = rememberScrollState()
    val planScroll = key(planDate) { rememberScrollState() }

    var showActivityChoice by rememberSaveable { mutableStateOf(false) }
    var showPastActivity by rememberSaveable { mutableStateOf(false) }
    // Back from the check-in returns to the overview; once a workout is running the overview is finished with.
    LaunchedEffect(draft?.id) { if (draft != null) overviewIndex = null }

    if (overviewIndex != null) {
        val selected = displayPlan.days.firstOrNull { it.dayIndex == overviewIndex }
        val selectedDate = overviewDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val canStart = selected != null && selectedDate == today && !clearancePending &&
            selected.dayIndex !in doneToday && selected.exercises.isNotEmpty()
        BackHandler { overviewIndex = null }
        WorkoutOverviewScreen(
            plan = selected, profile = profile, reducedMotion = reducedMotion,
            onBack = { overviewIndex = null },
            onStart = {
                if (canStart && selected != null) {
                    if (draft != null) {
                        overviewIndex = null
                        onResume()
                    } else onSession(selected.dayIndex)
                }
            },
            startEnabled = canStart,
            startLabel = when {
                clearancePending -> "Clearance pending"
                selected?.dayIndex in doneToday -> "Workout complete"
                draft != null -> "Resume active workout"
                else -> "Start workout"
            },
        )
        return
    }
    if (planDate != null) {
        val start = planDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
        BackHandler { planDate = null }
        PlanScreen(displayPlan, profile, state.history, reducedMotion,
            onBack = { planDate = null },
            onWorkout = { session, date -> overviewIndex = session.dayIndex; overviewDate = date.toString() },
            startDate = start, scrollState = planScroll)
        return
    }
    if (showActivityChoice) AlertDialog(
        onDismissRequest = { showActivityChoice = false },
        title = { Text("Log an activity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                PrimaryButton("Add a past activity", { showActivityChoice = false; showPastActivity = true })
                OutlinedButton(
                    onClick = { showActivityChoice = false; onLogActivity() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Track live on the map") }
            }
        },
        confirmButton = { TextButton(onClick = { showActivityChoice = false }) { Text("Cancel") } },
    )
    if (showPastActivity) PastActivityDialog(today, onAddActivity) { showPastActivity = false }
    if (showGuidance) GuidanceBottomSheet(onDismiss = { showGuidance = false })
    if (showStepsDialog) {
        AlertDialog(
            onDismissRequest = { showStepsDialog = false },
            title = { Text("Set today's steps") },
            text = {
                OutlinedTextField(
                    value = stepsInput,
                    onValueChange = { stepsInput = it.filter(Char::isDigit).take(6) },
                    label = { Text("Steps") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { stepsInput.toIntOrNull()?.let { onSetSteps(todayIso, it) }; showStepsDialog = false },
                    enabled = stepsInput.toIntOrNull() != null,
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showStepsDialog = false }) { Text("Cancel") } },
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(homeScroll).padding(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        ScreenHeader(
            if (profile.personal.name.isBlank()) "Hello" else "Hello, ${profile.personal.name}",
            "$dateLabel · ${points.totalPoints} pts · Level ${points.level}",
        )
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            SectionHeader("Your week", trailing = {
                TextButton(onClick = { planDate = todayIso }) { Text("View plan") }
            })
            WeekCalendar(calendar, state.history, today, statusSince(profile, state.history, today)) { planDate = it.toString() }
        }
        if (clearancePending) {
            AppCard {
                Text("Preview mode · Clinician clearance pending", style = MaterialTheme.typography.titleMedium)
                Text("Review your home plan. When your clinician clears exercise, update your Profile.")
                TextButton(onClick = { showGuidance = true }) { Text("View medical guidance") }
            }
        }
        AppCard {
            Text(if (draft != null) "Active workout" else "Today's workout", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge)
            val hero = draft?.plan ?: nextToday
            if (hero != null) {
                // Short phones drop the picture so the action stays on the first screen.
                if (!isShortScreen()) hero.heroExercise()?.let { rx ->
                    AnimatedCoachThumbnail(rx.exercise.id, rx.exercise.name, reducedMotion,
                        Modifier.fillMaxWidth().height(128.dp), animate = false)
                }
                Text(hero.title, style = MaterialTheme.typography.headlineMedium)
                Text(
                    listOfNotNull(
                        "${hero.overviewMinutes(LocalRestPreference.current)} planned min",
                        "${hero.exercises.size} exercises",
                        draft?.let { "${it.sets.size} sets logged" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.titleSmall,
                )
                hero.exercises.maxOfOrNull { profile.effortFor(it) }?.let { level ->
                    EffortMeter(level)
                }
                PrimaryButton(
                    if (draft != null) "Resume workout" else if (clearancePending) "View workout" else "Start workout",
                    onClick = {
                        if (draft != null) onResume()
                        else { overviewIndex = hero.dayIndex; overviewDate = todayIso }
                    },
                )
                val primary = hero.muscles().primary
                if (primary.isNotEmpty()) {
                    Text("Primary: ${primary.joinToString { it.label }}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                if (displayPlan.days.isNotEmpty()) {
                    Text(if (week.first().isRest) "Rest day" else "Done for today", style = MaterialTheme.typography.headlineLarge)
                    Text(if (week.first().isRest) "Walk, stretch or just recover." else "Your planned sessions are complete. Give yourself time to recover.")
                    if (week.first().isRest && !clearancePending) {
                        PrimaryButton("Light mobility session", onRestorative)
                        OutlinedButton(onClick = onOpenCustomWorkout, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Custom workout")
                        }
                    }
                }
                nextDay?.let { day ->
                    Text("Next workout: ${day.date.format(DateTimeFormatter.ofPattern("EEEE", AppLanguage.locale))}")
                    TextButton(onClick = { planDate = day.date.toString() }) { Text("View next workout") }
                }
                if (displayPlan.days.isEmpty()) {
                    Text("No workouts planned", style = MaterialTheme.typography.headlineLarge)
                    Text("Review your profile and exercise guidance to see which workouts are available.")
                }
            }
        }
        // On a rest day the card above already offers a custom workout.
        val actions = buildList<Pair<String, () -> Unit>> {
            if (draft != null || nextToday != null || !week.first().isRest || clearancePending || displayPlan.days.isEmpty()) {
                add("Custom workout" to onOpenCustomWorkout)
            }
            add("Exercise library" to onOpenLibrary)
            add("Muscle map" to onOpenMuscles)
            add("Log an activity" to { showActivityChoice = true })
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            // Two across; each row grows together with large text or long translations.
            actions.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    row.forEach { (title, action) ->
                        OutlinedButton(
                            onClick = action,
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(Space.xs),
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = Space.xxl),
                        ) { Text(title, textAlign = TextAlign.Center) }
                    }
                }
            }
        }
        // The next training days, each opening to exactly what is in it.
        val upcoming = WeekSchedule.week(profile, displayPlan.days, today.plusDays(1))
            .flatMap { day -> day.sessions.map { day.date to it } }.take(UPCOMING_SHOWN)
        if (upcoming.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionHeader("Upcoming plans")
                upcoming.forEach { (date, session) ->
                    AppCard(onClick = { overviewIndex = session.dayIndex; overviewDate = date.toString() }) {
                        Text(date.format(DateTimeFormatter.ofPattern("EEEE, d MMM", AppLanguage.locale)),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            translate = false)
                        Text(session.title, style = MaterialTheme.typography.titleMedium)
                        Text("${session.overviewMinutes(LocalRestPreference.current)} min · ${session.exercises.size} exercises",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        AppCard {
            SectionHeader("Steps", trailing = {
                TextButton(onClick = { stepsInput = todayLog.steps.toString(); showStepsDialog = true }) { Text("Edit") }
            })
            Text("%,d / %,d".format(AppLanguage.locale, todayLog.steps, stepGoal), style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(
                progress = { (todayLog.steps.toFloat() / stepGoal).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(Space.xs),
                color = MaterialTheme.colorScheme.primary,
                drawStopIndicator = {},
            )
            Text(when (stepAccess.status) {
                StepStatus.COUNTING -> "Counted automatically by your phone."
                StepStatus.NOT_ALLOWED -> "Allow physical activity and your phone counts steps for you."
                StepStatus.NO_SENSOR -> "This phone has no step sensor. Tap Edit to add your steps."
            }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (stepAccess.status == StepStatus.NOT_ALLOWED) PrimaryButton("Count my steps", stepAccess.allow)
        }
        TextButton(onClick = { showGuidance = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Research & medical guidance (WHC/BMS & NHS)")
        }
    }
}

/** Yoga, a swim or anything else already done, without GPS. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PastActivityDialog(
    today: LocalDate,
    onAdd: (String, Exercise, Int, Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf(0) }
    var minutesInput by rememberSaveable { mutableStateOf("30") }
    var daysAgo by rememberSaveable { mutableStateOf(0) }
    val minutes = minutesInput.toIntOrNull()?.takeIf { it in 1..60 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a past activity") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    pastActivities.forEachIndexed { index, activity ->
                        SelectionChip(chosen == index, { chosen = index }, label = { Text(activity.first) })
                    }
                }
                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { minutesInput = it.filter(Char::isDigit).take(2) },
                    label = { Text("Minutes (1 to 60)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    (0..6).forEach { back ->
                        val label = when (back) {
                            0 -> "Today"
                            1 -> "Yesterday"
                            else -> today.minusDays(back.toLong())
                                .format(DateTimeFormatter.ofPattern("EEE d", AppLanguage.locale))
                        }
                        SelectionChip(daysAgo == back, { daysAgo = back }, label = { Text(label) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val (title, focus) = pastActivities[chosen.coerceIn(0, pastActivities.lastIndex)]
                    val exercise = Exercise(
                        PAST_ACTIVITY_PREFIX + title.lowercase().replace(' ', '-'), title, focus,
                        "Added by hand.", TargetUnit.SECONDS,
                    )
                    val at = if (daysAgo == 0) null else today.minusDays(daysAgo.toLong())
                        .atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    onAdd(title, exercise, (minutes ?: return@TextButton) * 60, at)
                    onDismiss()
                },
                enabled = minutes != null,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val UPCOMING_SHOWN = 3

private val pastActivities = listOf(
    "Yoga" to Focus.MOBILITY,
    "Swim" to Focus.CARDIO,
    "Walk" to Focus.CARDIO,
    "Bike ride" to Focus.CARDIO,
    "Dance" to Focus.CARDIO,
    "Other activity" to Focus.CARDIO,
)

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
