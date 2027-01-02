package com.alderrhythm.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.DEFAULT_WEEKLY_SET_TARGET
import com.alderrhythm.app.engine.MuscleGroup
import com.alderrhythm.app.engine.MuscleWeeklyStats
import com.alderrhythm.app.engine.effortLevel
import com.alderrhythm.app.engine.muscles
import com.alderrhythm.app.engine.ratedExerciseIds
import com.alderrhythm.app.engine.weeklyMuscleIntensity
import com.alderrhythm.app.engine.weeklyMuscleStats
import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.i18n.tr
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private const val DEFAULT_HISTORY_LIMIT = 10

@Composable
internal fun HistoryScreen(
    saved: FitnessState,
    busy: Boolean,
    onRateWorkout: (String, ExerciseReaction?) -> Unit,
) {
    // Older versions also saved workouts that ended before the first set. They are not activity.
    val state = remember(saved) {
        saved.copy(
            history = saved.history
                .filter { it.sets.isNotEmpty() }
                .sortedByDescending { it.finishedAt ?: it.startedAt },
            gpsSessions = saved.gpsSessions.sortedByDescending { it.startedAt },
        )
    }
    val unit = state.profile?.unit ?: WeightUnit.LB
    val today = rememberToday()
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = Summary, 1 = Muscles, 2 = Badges
    val points = remember(state, today) { GamificationEngine.pointsSummary(state, today) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        ScreenHeader(
            title = "Activity",
            subtitle = "Level ${points.level} · ${points.levelTitle}",
        )
        SegmentedPillBar(
            options = listOf("Summary", "Muscles", "Badges"),
            selectedIndex = tab,
            onSelect = { tab = it },
        )
        when (tab) {
            0 -> SummaryTab(
                state = state,
                points = points,
                today = today,
                unit = unit,
                busy = busy,
                onRateWorkout = onRateWorkout,
            )
            1 -> MusclesTab(
                history = state.history,
                today = today,
                unit = unit,
            )
            else -> BadgesTab(state = state, today = today)
        }
        Spacer(Modifier.height(Space.xs))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryTab(
    state: FitnessState,
    points: PointsSummary,
    today: LocalDate,
    unit: WeightUnit,
    busy: Boolean,
    onRateWorkout: (String, ExerciseReaction?) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val weekStart = remember(today) { today.minusDays(6) }
    val awards = remember(state) { GamificationEngine.activityAwards(state).values.associate { it.key to it.points } }
    val days = remember(state, today) { GamificationEngine.lastSevenDays(state, today) }
    val recentMinutes = remember(days) { days.sumOf { it.minutes } }
    val recentSteps = remember(days) { days.sumOf { it.steps } }
    val recentCalories = remember(days) { days.sumOf { it.caloriesBurned } }
    val activeDaysLast7 = remember(state.history, state.gpsSessions, today) {
        (state.history.map { it.finishedAt ?: it.startedAt } + state.gpsSessions.map { it.startedAt })
            .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            .distinct()
            .count { !it.isBefore(weekStart) && !it.isAfter(today) }
    }
    val recentWorkouts = remember(state.history, today) {
        state.history.filter { workout ->
            val date = Instant.ofEpochMilli(workout.finishedAt ?: workout.startedAt).atZone(zone).toLocalDate()
            !date.isBefore(weekStart) && !date.isAfter(today)
        }
    }
    val recentGpsCount = remember(state.gpsSessions, today) {
        state.gpsSessions.count { session ->
            val date = Instant.ofEpochMilli(session.startedAt).atZone(zone).toLocalDate()
            !date.isBefore(weekStart) && !date.isAfter(today)
        }
    }
    val recentSessions = recentWorkouts.size + recentGpsCount
    val recentSets = remember(recentWorkouts) { recentWorkouts.sumOf { it.sets.size } }

    var showAllWorkouts by rememberSaveable { mutableStateOf(false) }
    var showAllGps by rememberSaveable { mutableStateOf(false) }
    var expandedWorkoutIds by rememberSaveable { mutableStateOf(emptyList<String>()) }

    // Overview card: points, weekly goal progress, and 7-day metrics
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Text(
                    "${formatWhole(points.totalPoints)} points",
                    style = MaterialTheme.typography.headlineMedium,
                )
                val toNext = (points.nextLevelPoints - points.totalPoints).coerceAtLeast(0)
                Text(
                    if (toNext > 0) "${formatWhole(toNext)} pts to level ${points.level + 1}"
                    else "Top level reached",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            InfoPill("Lv ${points.level}")
        }

        val weeklyProgress = if (points.weeklyTarget > 0) {
            (points.weeklyPoints.toFloat() / points.weeklyTarget.toFloat()).coerceIn(0f, 1f)
        } else 0f
        Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Weekly points",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${formatWhole(points.weeklyPoints)} / ${formatWhole(points.weeklyTarget)} pts",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            LinearProgressIndicator(
                progress = { weeklyProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Space.xs)
                    .clip(RoundedCornerShape(Space.xxs)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            "Past 7 days",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            StatTile("$recentSessions", "Sessions", Modifier.weight(1f))
            StatTile("$recentMinutes", "Active min", Modifier.weight(1f))
            StatTile(formatCompactNumber(recentSteps), "Steps", Modifier.weight(1f))
        }
        Text(
            "$recentSets strength sets · ${formatWhole(recentCalories)} kcal estimated",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // Calendar card
    AppCard {
        SectionHeader(
            title = "Training calendar",
            trailing = { InfoPill("$activeDaysLast7 / 7 days") },
        )
        TrainingCalendar(state)
    }

    if (state.history.isEmpty() && state.gpsSessions.isEmpty()) {
        AppCard {
            Text("No workouts logged yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "Finish your first session or outdoor walk to see your history, lifted volume, and weekly muscle map here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    if (state.history.isNotEmpty()) {
        val visibleWorkouts = if (showAllWorkouts) state.history else state.history.take(DEFAULT_HISTORY_LIMIT)
        SectionHeader(
            title = "Workouts",
            trailing = {
                Text(
                    "${state.history.size} total",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
        visibleWorkouts.forEach { workout ->
            val expanded = workout.id in expandedWorkoutIds
            WorkoutHistoryCard(
                workout = workout,
                today = today,
                unit = unit,
                pointsAwarded = awards["w-${workout.id}"] ?: 0,
                expanded = expanded,
                busy = busy,
                onToggleExpanded = {
                    expandedWorkoutIds = if (expanded) {
                        expandedWorkoutIds - workout.id
                    } else {
                        expandedWorkoutIds + workout.id
                    }
                },
                onRateWorkout = { onRateWorkout(workout.id, it) },
            )
        }
        if (state.history.size > DEFAULT_HISTORY_LIMIT) {
            TextButton(
                onClick = { showAllWorkouts = !showAllWorkouts },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    if (showAllWorkouts) "Show fewer workouts"
                    else "Show all ${state.history.size} workouts",
                )
            }
        }
    }

    if (state.gpsSessions.isNotEmpty()) {
        val visibleGps = if (showAllGps) state.gpsSessions else state.gpsSessions.take(DEFAULT_HISTORY_LIMIT)
        SectionHeader(
            title = "Outdoor workouts",
            trailing = {
                Text(
                    "${state.gpsSessions.size} total",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
        visibleGps.forEach { session ->
            OutdoorHistoryCard(
                session = session,
                today = today,
                pointsAwarded = awards["g-${session.id}"] ?: 0,
            )
        }
        if (state.gpsSessions.size > DEFAULT_HISTORY_LIMIT) {
            TextButton(
                onClick = { showAllGps = !showAllGps },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    if (showAllGps) "Show fewer outdoor workouts"
                    else "Show all ${state.gpsSessions.size} outdoor workouts",
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutHistoryCard(
    workout: Workout,
    today: LocalDate,
    unit: WeightUnit,
    pointsAwarded: Int,
    expanded: Boolean,
    busy: Boolean,
    onToggleExpanded: () -> Unit,
    onRateWorkout: (ExerciseReaction?) -> Unit,
) {
    val dateLabel = remember(workout.finishedAt, workout.startedAt, today) {
        formatActivityDate(workout.finishedAt ?: workout.startedAt, today)
    }
    val volumeGrams = remember(workout.sets) { workoutVolumeGrams(workout) }
    val exerciseSummaries = remember(workout.sets) { summarizeWorkoutExercises(workout) }
    val primaryMuscles = remember(workout) { workout.muscles().primary.toList() }
    val effort = remember(workout) {
        (workout.recordedDifficulty ?: workout.plan.plannedDifficulty)?.let(::effortLevel)
    }

    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                workout.plan.title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(Space.xs))
            Text(
                dateLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                translate = false,
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            InfoPill("${workout.activeMinutes()} min")
            InfoPill("${workout.sets.size} ${if (workout.sets.size == 1) "set" else "sets"}")
            if (pointsAwarded > 0) InfoPill("+$pointsAwarded pts")
            if (workout.plan.lighter) InfoPill("Lighter pace")
            if (workout.endedEarly) InfoPill("Ended early")
            workoutFeedbackLabel(workout.feedback)?.let { InfoPill(it) }
        }

        if (effort != null || volumeGrams > 0L) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (effort != null) EffortMeter(effort)
                if (volumeGrams > 0L) {
                    Text(
                        "${tr("Volume")}: ${formatVolume(volumeGrams, unit)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        translate = false,
                    )
                }
            }
        }

        if (primaryMuscles.isNotEmpty()) {
            val musclesText = primaryMuscles.take(4).joinToString(", ") { tr(it.label) }
            Text(
                "${tr("Muscles")}: $musclesText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                translate = false,
            )
        }

        if (exerciseSummaries.isNotEmpty()) {
            TextButton(
                onClick = onToggleExpanded,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = Space.xs, vertical = Space.xxs),
            ) {
                Text(
                    if (expanded) "Hide exercises"
                    else "View exercises (${exerciseSummaries.size})",
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    exerciseSummaries.forEach { summary ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    summary.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                val setsWord = if (summary.sets == 1) "set" else "sets"
                                val unitWord = if (summary.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
                                Text(
                                    "${summary.sets} $setsWord · ${summary.bestAmount} $unitWord · ${loadLabel(summary.topLoad, unit)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (workout.ratedExerciseIds().isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("More or less of these exercises?", style = MaterialTheme.typography.labelLarge)
            ExerciseReactionButtons(
                reaction = workout.exerciseReaction,
                onReaction = onRateWorkout,
                subject = "these exercises",
                enabled = !busy,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutdoorHistoryCard(
    session: GpsSession,
    today: LocalDate,
    pointsAwarded: Int,
) {
    val dateLabel = remember(session.startedAt, today) {
        formatActivityDate(session.startedAt, today)
    }
    val distanceKm = session.distanceMeters / 1000.0
    val paceSecondsPerKm = remember(session.distanceMeters, session.durationSeconds) {
        if (session.distanceMeters >= 100.0 && session.durationSeconds > 0) {
            (session.durationSeconds / (session.distanceMeters / 1000.0)).roundToInt()
        } else null
    }

    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                session.title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                translate = session.title == session.kind.label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(Space.xs))
            Text(
                dateLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                translate = false,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            StatTile(formatClock(session.durationSeconds), "Time", Modifier.weight(1f))
            StatTile(String.format(AppLanguage.locale, "%.2f km", distanceKm), "Distance", Modifier.weight(1f))
            StatTile("${session.caloriesBurned}", "kcal", Modifier.weight(1f))
        }

        if (paceSecondsPerKm != null || pointsAwarded > 0) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                if (paceSecondsPerKm != null) InfoPill("${formatClock(paceSecondsPerKm)} /km")
                if (pointsAwarded > 0) InfoPill("+$pointsAwarded pts")
            }
        }
    }
}

@Composable
private fun MusclesTab(
    history: List<Workout>,
    today: LocalDate,
    unit: WeightUnit,
) {
    val statsByMuscle = remember(history, today) { weeklyMuscleStats(history, today = today) }
    val intensity = remember(history, today) { weeklyMuscleIntensity(history, today = today) }
    val trainedMuscles = remember(statsByMuscle) {
        statsByMuscle.values
            .filter { it.effectiveSets > 0.0 }
            .sortedByDescending { it.effectiveSets }
    }
    var selectedMuscleKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedMuscle = remember(selectedMuscleKey) {
        selectedMuscleKey?.let(MuscleGroup::fromKey)
    }

    AppCard {
        SectionHeader(
            title = "Trained this week",
            trailing = { InfoPill("${trainedMuscles.size} / ${MuscleGroup.entries.size}") },
        )
        Text(
            "Tap a muscle on the figure or list below to view weekly sets, volume, and exercises.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            BodyMap(
                modifier = Modifier.widthIn(max = 420.dp),
                intensity = intensity,
                selected = setOfNotNull(selectedMuscle?.key),
                onSelect = { key ->
                    selectedMuscleKey = if (selectedMuscleKey == key) null else key
                },
                heatMap = true,
            )
        }
        HeatMapLegend()
    }

    if (selectedMuscle != null) {
        val detail = statsByMuscle[selectedMuscle] ?: MuscleWeeklyStats(selectedMuscle)
        MuscleDetailCard(
            stats = detail,
            today = today,
            unit = unit,
            onClear = { selectedMuscleKey = null },
        )
    }

    if (trainedMuscles.isEmpty()) {
        AppCard {
            Text("No strength sets logged this week", style = MaterialTheme.typography.titleMedium)
            Text(
                "Complete a workout to light up the muscle map and track weekly sets for each muscle group.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        SectionHeader(
            title = "Weekly breakdown",
            trailing = {
                Text(
                    "Past 7 days",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
        AppCard {
            trainedMuscles.forEachIndexed { index, stats ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val isSelected = selectedMuscle == stats.muscle
                val progress = (stats.effectiveSets / DEFAULT_WEEKLY_SET_TARGET).toFloat().coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLowest,
                        )
                        .clickable(role = Role.Button) {
                            selectedMuscleKey = if (isSelected) null else stats.muscle.key
                        }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = Space.xs, vertical = Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xxs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stats.muscle.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "${formatEffectiveSets(stats.effectiveSets)} sets",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.primary,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Space.xs)
                            .clip(RoundedCornerShape(Space.xxs)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                }
            }
        }
    }
}

@Composable
private fun MuscleDetailCard(
    stats: MuscleWeeklyStats,
    today: LocalDate,
    unit: WeightUnit,
    onClear: () -> Unit,
) {
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stats.muscle.label, style = MaterialTheme.typography.titleLarge)
                Text(
                    "${stats.primarySets} primary · ${stats.secondarySets} secondary",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onClear,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Clear")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            StatTile(formatEffectiveSets(stats.effectiveSets), "Weekly sets", Modifier.weight(1f))
            StatTile(
                if (stats.volumeGrams > 0L) formatVolume(stats.volumeGrams, unit) else "—",
                "Volume",
                Modifier.weight(1f),
            )
            StatTile(formatLastTrained(stats.lastTrainedAt, today), "Last trained", Modifier.weight(1f))
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (stats.exercises.isEmpty()) {
            Text(
                "Not trained in the past 7 days.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("Exercises this week", style = MaterialTheme.typography.labelLarge)
            Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                stats.exercises.forEach { exercise ->
                    Text(
                        exercise.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatMapLegend() {
    val colors = MaterialTheme.colorScheme
    val idle = lerp(colors.surfaceContainerHighest, colors.outline, 0.4f)
    val accent = colors.primary
    val stops = listOf(0f, 0.35f, 0.68f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Less",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
        stops.forEach { level ->
            val swatch = if (level <= 0f) idle else lerp(idle, accent, 0.3f + 0.7f * level)
            Box(
                Modifier
                    .size(width = Space.md, height = Space.xs)
                    .clip(CircleShape)
                    .background(swatch),
            )
        }
        Text(
            "More",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun BadgesTab(state: FitnessState, today: LocalDate) {
    val records = remember(state.history, state.gpsSessions, state.dailyLogs, today) {
        val zone = ZoneId.systemDefault()
        val activeDates = (state.history.mapNotNull { it.finishedAt } + state.gpsSessions.map { it.startedAt })
            .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.distinct()
        listOf(
            Triple("Active days", activeDates.size, listOf(7, 14, 30, 60, 90)),
            Triple("Training sessions", state.history.size, listOf(1, 10, 30, 75, 150)),
            Triple("Strength sets", state.history.sumOf { it.sets.size }, listOf(20, 100, 300, 750, 1500)),
            Triple("Points", GamificationEngine.pointsSummary(state, today).totalPoints, listOf(1000, 5000, 10000, 25000, 50000)),
            Triple("Routes", state.gpsSessions.size, listOf(1, 10, 30, 75, 150)),
            Triple("Distance (km)", (state.gpsSessions.sumOf { it.distanceMeters } / 1000).toInt(), listOf(5, 25, 100, 250, 1000)),
            Triple("Steps", state.dailyLogs.values.sumOf { it.steps }, listOf(10000, 50000, 150000, 500000, 1000000)),
            Triple(
                "Active minutes",
                state.history.sumOf { it.activeMinutes() } + state.gpsSessions.sumOf { it.durationSeconds / 60 },
                listOf(30, 150, 500, 1500, 5000),
            ),
            Triple("Step goal days", state.dailyLogs.values.count { it.steps >= it.stepGoal }, listOf(1, 7, 30, 90, 180)),
            Triple(
                "Three-day weeks",
                activeDates.groupBy { it.with(DayOfWeek.MONDAY) }.count { it.value.size >= 3 },
                listOf(1, 4, 12, 26, 52),
            ),
        )
    }
    val unlockedTiers = remember(records) {
        records.sumOf { (_, value, tiers) -> tiers.count { value >= it } }
    }
    val totalTiers = remember(records) {
        records.sumOf { it.third.size }
    }
    val completedCategories = remember(records) {
        records.count { (_, value, tiers) -> tiers.isNotEmpty() && value >= tiers.first() }
    }

    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            StatTile("$unlockedTiers / $totalTiers", "Tiers earned", Modifier.weight(1f))
            StatTile("$completedCategories / ${records.size}", "Started", Modifier.weight(1f))
        }
    }

    SectionHeader("Milestones")
    BadgeGrid(records)
}

private data class ExerciseSummary(
    val name: String,
    val sets: Int,
    val bestAmount: Int,
    val targetUnit: TargetUnit,
    val topLoad: Load,
)

private fun summarizeWorkoutExercises(workout: Workout): List<ExerciseSummary> {
    val grouped = LinkedHashMap<String, MutableList<SetLog>>()
    for (set in workout.sets) {
        grouped.getOrPut(set.exercise.id) { mutableListOf() }.add(set)
    }
    return grouped.values.map { logs ->
        val first = logs.first()
        val topLoad = logs.maxWithOrNull(
            compareBy<SetLog> { (it.load.grams ?: 0) * it.load.pieces }
                .thenBy { it.load.band?.ordinal ?: -1 },
        )?.load ?: first.load
        ExerciseSummary(
            name = first.exercise.name,
            sets = logs.size,
            bestAmount = logs.maxOf { it.amount },
            targetUnit = first.exercise.targetUnit,
            topLoad = topLoad,
        )
    }
}

private fun workoutVolumeGrams(workout: Workout): Long = workout.sets.sumOf { set ->
    val grams = set.load.grams
    if (set.exercise.targetUnit == TargetUnit.REPS && grams != null && grams > 0 && set.amount > 0) {
        grams.toLong() * set.load.pieces.coerceAtLeast(1) * set.amount.toLong()
    } else 0L
}

private fun workoutFeedbackLabel(feedback: Int?): String? = when (feedback) {
    -1 -> "Too easy"
    0 -> "Just right"
    1 -> "Too hard"
    else -> null
}

private fun formatActivityDate(timestampMs: Long, today: LocalDate): String {
    val date = Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (ChronoUnit.DAYS.between(date, today)) {
        0L -> tr("Today")
        1L -> tr("Yesterday")
        else -> date.format(DateTimeFormatter.ofPattern("EEE, d MMM", AppLanguage.locale))
    }
}

private fun formatLastTrained(timestampMs: Long?, today: LocalDate): String {
    if (timestampMs == null) return "Never"
    val date = Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).toLocalDate()
    val days = ChronoUnit.DAYS.between(date, today)
    return when {
        days <= 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 14L -> "${days}d ago"
        else -> "${days / 7}w ago"
    }
}

private fun formatEffectiveSets(sets: Double): String {
    val rounded = (sets * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString()
    else String.format(AppLanguage.locale, "%.1f", rounded)
}

private fun formatVolume(grams: Long, unit: WeightUnit): String {
    val amount = grams / unit.gramsPerUnit
    return when {
        amount >= 10_000 -> String.format(AppLanguage.locale, "%.1fk %s", amount / 1000.0, unit.suffix)
        else -> "${formatWhole(amount.roundToInt())} ${unit.suffix}"
    }
}

private fun formatWhole(value: Int): String = NumberFormat.getIntegerInstance(AppLanguage.locale).format(value)

private fun formatCompactNumber(value: Int): String = when {
    value >= 10_000 -> String.format(AppLanguage.locale, "%.1fk", value / 1000.0)
    else -> formatWhole(value)
}
