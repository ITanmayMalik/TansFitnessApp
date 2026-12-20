package com.alderrhythm.app.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.targetMusclesLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun TodayScreen(
    plan: WeeklyPlan,
    previewPlan: WeeklyPlan,
    state: FitnessState,
    reducedMotion: Boolean,
    onSession: (Int) -> Unit,
    onResume: () -> Unit,
    onStartQuickSpark: () -> Unit,
    onStartRestorative: () -> Unit,
    onOpenTrack: () -> Unit,
    onRestDay: (String?) -> Unit,
    onAddSteps: (String, Int) -> Unit,
    onSetSteps: (String, Int) -> Unit,
    onAddFuel: (String, Int) -> Unit,
    onSetFuel: (String, Int) -> Unit,
) {
    val profile = state.profile ?: return
    val today = remember { LocalDate.now() }
    val todayIso = remember(today) { today.toString() }
    val dateLabel = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
    }
    val points = remember(state, today) { GamificationEngine.pointsSummary(state, today) }
    val badges = remember(state, today) { GamificationEngine.badges(state, today) }
    val sevenDays = remember(state, today) { GamificationEngine.lastSevenDays(state, today) }
    val todayLog = state.dailyLogs[todayIso] ?: DailyWellnessLog(todayIso, stepGoal = state.stepGoal)
    val todayBurned = remember(state, todayIso) { GamificationEngine.caloriesBurnedOnDate(state, todayIso) }
    val stepGoal = state.stepGoal.coerceAtLeast(1)

    // Optional hardware step counter listener (gracefully falls back to manual/quick-add on emulators without sensor)
    val context = LocalContext.current
    var baselineSensorSteps by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(context, todayIso) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null) {
            onDispose {}
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val value = event.values.firstOrNull() ?: return
                    val base = baselineSensorSteps
                    if (base == null) {
                        baselineSensorSteps = value
                    } else {
                        val delta = (value - base).toInt()
                        if (delta >= 5) {
                            baselineSensorSteps = value
                            onAddSteps(todayIso, delta)
                        }
                    }
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            runCatching { manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI) }
            onDispose { runCatching { manager.unregisterListener(listener) } }
        }
    }

    val isClearancePending = plan.days.isEmpty() && profile.health.cardiovascularConcern && !profile.health.cardiovascularCleared
    val displayPlan = if (plan.days.isNotEmpty()) plan else previewPlan
    var selectedDayIndex by rememberSaveable(displayPlan.days.size) { mutableIntStateOf(0) }
    val safeDayIndex = selectedDayIndex.coerceIn(0, (displayPlan.days.size - 1).coerceAtLeast(0))
    val recommended = displayPlan.days.getOrNull(safeDayIndex)
    val isRestDayToday = state.restDayDate == todayIso

    var showStepsDialog by rememberSaveable { mutableStateOf(false) }
    var stepsInput by rememberSaveable { mutableStateOf(todayLog.steps.toString()) }
    var showFuelDialog by rememberSaveable { mutableStateOf(false) }
    var fuelInput by rememberSaveable { mutableStateOf(todayLog.caloriesIntake.toString()) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }

    if (showGuidance) {
        GuidanceBottomSheet(onDismiss = { showGuidance = false })
    }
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
    if (showFuelDialog) {
        ManualNumberDialog(
            title = "Set today's calorie fuel",
            label = "Kilocalories (kcal)",
            value = fuelInput,
            onValueChange = { fuelInput = it.filter(Char::isDigit).take(5) },
            onDismiss = { showFuelDialog = false },
            onConfirm = {
                fuelInput.toIntOrNull()?.let { onSetFuel(todayIso, it) }
                showFuelDialog = false
            },
        )
    }

    val dark = isSystemInDarkTheme()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Pump House Header (NO Open profile button!)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Custom Fitness App", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Today, $dateLabel · ${profile.daysPerWeek}d/wk · ${profile.minutesPerSession}m",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RhythmIcon(RhythmSymbol.STAR, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "${points.totalPoints} pts · Lv ${points.level}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        // Pending clinician clearance notice (keeps recommended plan VISIBLE below!)
        if (isClearancePending) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Preview mode — clinician clearance pending", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "You can review your tailored home plan below. When your clinician clears exercise, update that toggle in the Profile tab.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(
                        onClick = { showGuidance = true },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("View medical guidance") }
                }
            }
        }

        // Pump House signature Coral-Pink Hero Banner with Live Animated Coach
        val activeDraft = state.draft
        val heroTitle = when {
            activeDraft != null -> activeDraft.plan.title
            recommended != null -> recommended.title
            else -> "5-Min Gentle Start"
        }
        val heroMeta = when {
            activeDraft != null -> {
                val setWord = if (activeDraft.sets.size == 1) "set" else "sets"
                "${activeDraft.sets.size} $setWord logged · Ready to resume"
            }
            recommended != null -> "${recommended.minutes} min · ${recommended.exercises.size} exercises · Owned weights"
            else -> "Gentle home movement"
        }
        val heroExerciseId = activeDraft?.plan?.exercises?.firstOrNull()?.exercise?.id
            ?: recommended?.exercises?.firstOrNull()?.exercise?.id
            ?: "chair-stand"
        val heroExerciseName = activeDraft?.plan?.exercises?.firstOrNull()?.exercise?.name
            ?: recommended?.exercises?.firstOrNull()?.exercise?.name
            ?: "Chair stand"

        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(pumpHeroGradient())
                .padding(18.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (activeDraft != null) "ACTIVE WORKOUT" else "RECOMMENDED TODAY",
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
                    Text(
                        heroMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = {
                            when {
                                activeDraft != null -> onResume()
                                recommended != null && !isClearancePending -> onSession(recommended.dayIndex)
                            }
                        },
                        enabled = activeDraft != null || (!isClearancePending && recommended != null),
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
                AnimatedCoachThumbnail(
                    exerciseId = heroExerciseId,
                    exerciseName = heroExerciseName,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.size(104.dp),
                )
            }
        }

        // Day Plan Selector Strip (Pump House horizontal pill strip, supports 1-7 days!)
        if (displayPlan.days.size > 1) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                displayPlan.days.forEachIndexed { idx, dayPlan ->
                    val selected = idx == safeDayIndex
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedDayIndex = idx }
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Box(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Day ${idx + 1} · ${dayPlan.minutes}m",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // 1-Tap Quick Adapt / Guilt-Free Options
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(
                onClick = onStartQuickSpark,
                enabled = state.draft == null && !isClearancePending,
                label = { Text("5-Min Spark") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            AssistChip(
                onClick = onStartRestorative,
                enabled = state.draft == null,
                label = { Text("Gentle Breathing") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            AssistChip(
                onClick = onOpenTrack,
                label = { Text("GPS Ride / Walk") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = isRestDayToday,
                onClick = { onRestDay(if (isRestDayToday) null else todayIso) },
                label = { Text(if (isRestDayToday) "Rest day saved" else "Rest day") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }

        // Today's Recommended Exercise Lineup — VISIBLE directly on Home!
        if (recommended != null) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Today's exercises (${recommended.exercises.size})",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "${recommended.minutes} min",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                recommended.exercises.forEachIndexed { index, rx ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shadowElevation = 1.dp,
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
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
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${index + 1}. ${rx.exercise.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val setsText = if (rx.sets == 1) "1 set" else "${rx.sets} sets"
                                val unitText = if (rx.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
                                Text(
                                    "$setsText · ${rx.minimum}–${rx.maximum} $unitText · ${loadLabel(rx.load, profile.unit)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pump House Daily Summary KPI + Alternating Ink/Coral Vertical Capsule Bars
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 2.dp,
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("%,d kcal".format(todayBurned), style = MaterialTheme.typography.displaySmall)
                    Text("Estimated active energy today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    KpiMini("%,d".format(todayLog.steps), "Steps")
                    KpiMini("${points.weeklyPoints}/${points.weeklyTarget}", "Week pts")
                    val totalMeters = state.gpsSessions.sumOf { it.distanceMeters }
                    KpiMini("%.1f km".format(totalMeters / 1000.0), "GPS dist")
                }
                // Alternating Pump House Ink & Coral-Pink capsule chart
                val maxVal = sevenDays.maxOfOrNull { maxOf(it.caloriesBurned, it.steps / 25, 1) } ?: 1
                Row(
                    Modifier.fillMaxWidth().height(92.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    sevenDays.forEachIndexed { idx, day ->
                        val raw = maxOf(day.caloriesBurned, day.steps / 25)
                        val frac = (raw.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f)
                        val barColor = if (idx % 2 == 1) PumpCoral else if (dark) Color(0xFFE9EDF7) else PumpInk
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                Modifier
                                    .width(12.dp)
                                    .height(68.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(frac)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(barColor),
                                )
                            }
                            Text(
                                day.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (idx == sevenDays.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Step & Calorie Trackers Row (Pump House quick-add cards)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 1.dp,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            RhythmIcon(RhythmSymbol.SHOE, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Column {
                            Text("Step tracker", style = MaterialTheme.typography.titleMedium)
                            Text("%,d / %,d steps".format(todayLog.steps, stepGoal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextButton(
                        onClick = { stepsInput = todayLog.steps.toString(); showStepsDialog = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Edit") }
                }
                LinearProgressIndicator(
                    progress = { (todayLog.steps.toFloat() / stepGoal.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                    color = PumpCoral,
                    trackColor = MaterialTheme.colorScheme.primaryContainer,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { onAddSteps(todayIso, 1_000) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text("+1,000") }
                    FilledTonalButton(
                        onClick = { onAddSteps(todayIso, 2_500) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text("+2,500") }
                }
            }
        }

        // Calorie Tracker Card (Burned vs Logged Fuel)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 1.dp,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            RhythmIcon(RhythmSymbol.FLAME, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Column {
                            Text("Calorie tracker", style = MaterialTheme.typography.titleMedium)
                            Text("Burned %,d kcal · Fuel %,d kcal".format(todayBurned, todayLog.caloriesIntake), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextButton(
                        onClick = { fuelInput = todayLog.caloriesIntake.toString(); showFuelDialog = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Edit") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { onAddFuel(todayIso, 250) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text("+250 kcal") }
                    FilledTonalButton(
                        onClick = { onAddFuel(todayIso, 500) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text("+500 kcal") }
                }
            }
        }

        // Mini Badges Shelf
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 1.dp,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Milestones & badges", style = MaterialTheme.typography.titleMedium)
                    Text("${badges.count { it.unlocked }}/${badges.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    badges.forEach { badge ->
                        Column(
                            modifier = Modifier.width(72.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (badge.unlocked) pumpBadgeGradient() else MaterialTheme.colorScheme.surfaceContainerHigh.let { androidx.compose.ui.graphics.SolidColor(it) }),
                                contentAlignment = Alignment.Center,
                            ) {
                                RhythmIcon(
                                    badgeSymbol(badge.id),
                                    modifier = Modifier.size(24.dp),
                                    tint = if (badge.unlocked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                badge.title,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        TextButton(
            onClick = { showGuidance = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("Research & medical guidance (WHC/BMS & NHS)") }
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
