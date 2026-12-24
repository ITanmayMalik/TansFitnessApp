package com.alderrhythm.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.preferenceFor
import com.alderrhythm.app.engine.ratedExerciseIds
import com.alderrhythm.app.engine.withWorkoutExerciseReactions
import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.targetMusclesLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun WorkoutScreen(
    w: Workout,
    p: Profile,
    rest: Int,
    reducedMotion: Boolean,
    timer: RestTimer,
    engine: PlanEngine,
    history: List<Workout>,
    onSet: (Int, Int, Load, Int, Int?) -> Unit,
    onBegin: () -> Unit,
    onLoadChanged: (Int, Load) -> Unit,
    onExercisePreferenceChanged: (String, ExercisePreference) -> Unit,
    onWorkoutReaction: (ExerciseReaction?) -> Unit,
    onSubstitute: (Int, String) -> Unit,
    onSkip: (Int) -> Unit,
    onUnskip: (Int) -> Unit,
    onFinish: (Int?) -> Unit,
    onBack: () -> Unit,
    busy: Boolean,
) {
    val configuration = LocalConfiguration.current
    val compact = configuration.screenHeightDp < 740 || configuration.screenWidthDp < 360 || configuration.fontScale > 1.15f
    val sideways = isShortLandscape()
    var showActions by remember { mutableStateOf(false) }
    val exercises = w.plan.exercises
    val firstOpenSlot = exercises.indices.firstOrNull { slot ->
        slot !in w.skippedSlots && w.sets.count { it.slot == slot } < exercises[slot].sets
    } ?: 0
    var activeSlot by rememberSaveable(w.id) { mutableIntStateOf(firstOpenSlot) }
    val slot = activeSlot.coerceIn(0, (exercises.size - 1).coerceAtLeast(0))
    val rx = exercises[slot]
    val loggedCount = w.sets.count { it.slot == slot }
    val slotComplete = loggedCount >= rx.sets
    val slotSkipped = slot in w.skippedSlots

    val chosenLoad = rx.load
    val targetAmount = rx.target()
    val isTimed = rx.exercise.targetUnit == TargetUnit.SECONDS
    var running by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id) { mutableStateOf(true) }
    var getReady by remember(w.id) { mutableIntStateOf(3) }
    var timedLeft by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id) { mutableIntStateOf(targetAmount) }
    var feedbackChoice by rememberSaveable { mutableStateOf<Int?>(null) }
    val startedAt = w.beganAt ?: w.startedAt.takeIf { w.sets.isNotEmpty() }
    val readyToExercise = startedAt != null
    var starting by remember(w.id) { mutableStateOf(false) }
    val supportsLoad = rx.loadOptions.any { it.kind != LoadKind.BODYWEIGHT }
    var showSwapSheet by rememberSaveable { mutableStateOf(false) }
    var showForm by rememberSaveable(w.id, slot, rx.exercise.id) { mutableStateOf(false) }
    var showLoadPicker by rememberSaveable { mutableStateOf(false) }
    var showOverviewSheet by rememberSaveable { mutableStateOf(false) }
    var showExercisePreferences by rememberSaveable(w.id, slot) { mutableStateOf(false) }
    var showFeedback by rememberSaveable { mutableStateOf(false) }
    // With nothing logged there is nothing to rate or save.
    val endWorkout = { if (w.sets.isEmpty()) onFinish(null) else showFeedback = true }

    var elapsedSec by remember(startedAt) { mutableIntStateOf(0) }
    LaunchedEffect(startedAt) {
        if (startedAt == null) return@LaunchedEffect
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - startedAt) / 1000L).toInt().coerceAtLeast(0)
            delay(1000L)
        }
    }

    // Rest timer observation
    val deadline by timer.deadlineElapsedMs.collectAsState()
    var restRemaining by remember { mutableIntStateOf(0) }
    LaunchedEffect(deadline) {
        val target = deadline
        if (target == null) {
            restRemaining = 0
            return@LaunchedEffect
        }
        while (true) {
            val left = ((target - SystemClock.elapsedRealtime() + 999L) / 1000L).toInt().coerceAtLeast(0)
            restRemaining = left
            if (left <= 0) break
            delay(250L)
        }
    }

    val totalSetsPlanned = exercises.indices.filter { it !in w.skippedSlots }.sumOf { exercises[it].sets }.coerceAtLeast(1)
    val completedSetsTotal = w.sets.size
    val allDone = exercises.indices.all { idx -> idx in w.skippedSlots || w.sets.count { it.slot == idx } >= exercises[idx].sets }
    val nextSlot = exercises.indices.firstOrNull { idx ->
        idx > slot && idx !in w.skippedSlots && w.sets.count { it.slot == idx } < exercises[idx].sets
    } ?: exercises.indices.firstOrNull { idx ->
        idx != slot && idx !in w.skippedSlots && w.sets.count { it.slot == idx } < exercises[idx].sets
    }

    if (showFeedback) {
        AlertDialog(
            onDismissRequest = { showFeedback = false },
            title = { Text("How did that workout feel?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pick one, then save. Your answer sets how hard the next workouts are.", style = MaterialTheme.typography.bodyMedium)
                    listOf(-1 to "Too easy", 0 to "Just right", 1 to "Too hard").forEach { (value, text) ->
                        val chosen = feedbackChoice == value
                        Surface(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { feedbackChoice = value },
                            shape = RoundedCornerShape(16.dp),
                            color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = if (chosen) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                        ) {
                            Row(Modifier.padding(horizontal = 16.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                if (chosen) RhythmIcon(RhythmSymbol.CHECK, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (w.ratedExerciseIds().isNotEmpty()) {
                        HorizontalDivider()
                        Text("Want these exercises more or less often?", style = MaterialTheme.typography.labelLarge)
                        ExerciseReactionButtons(w.exerciseReaction, onWorkoutReaction, "these exercises", enabled = !busy)
                        if (w.plan.guidedId != null) Text("Less also hides this workout from your list.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showFeedback = false; onFinish(feedbackChoice) },
                    enabled = !busy && feedbackChoice != null,
                    modifier = Modifier.heightIn(min = 52.dp),
                ) { Text("Save workout") }
            },
            dismissButton = {
                TextButton(onClick = { showFeedback = false; onFinish(null) }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text("Skip") }
            },
        )
    }

    if (showExercisePreferences) {
        val effective = p.withWorkoutExerciseReactions(history).preferenceFor(rx.exercise.id)
        ModalBottomSheet(onDismissRequest = { showExercisePreferences = false }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(rx.exercise.name, style = MaterialTheme.typography.titleLarge)
                ExercisePreferenceControls(effective,
                    onStar = {
                        val direct = p.preferenceFor(rx.exercise.id)
                        onExercisePreferenceChanged(rx.exercise.id, direct.copy(starred = !direct.starred))
                    },
                    onReaction = { reaction ->
                        onExercisePreferenceChanged(rx.exercise.id,
                            p.preferenceFor(rx.exercise.id).copy(reaction = reaction, reactionOverride = true))
                        // The disliked exercise is swapped out, so this sheet would switch to the new one.
                        if (reaction == ExerciseReaction.LESS) showExercisePreferences = false
                    },
                    enabled = !busy)
                TextButton(onClick = { showExercisePreferences = false }) { Text("Done") }
            }
        }
    }

    if (showSwapSheet) {
        // Top 5 recommended alternatives targeting the same muscles
        val alternatives = remember(p, w, slot, history) {
            engine.alternatives(p, w, slot, history).take(5)
        }
        ModalBottomSheet(
            onDismissRequest = { showSwapSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Swap movement", style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (sessionPhase(rx.exercise) in setOf(SessionPhase.WARM_UP, SessionPhase.MOBILITY, SessionPhase.COOL_DOWN)) "Top ${alternatives.size} gentle alternatives for this part of the workout."
                    else if (alternatives.all { it.exercise.focus == rx.exercise.focus })
                        "Top ${alternatives.size} alternatives targeting ${targetMusclesLabel(rx.exercise)} (using your owned equipment)."
                    else "Few exercises here fit your setup, so some of these work other muscles (using your owned equipment).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (alternatives.isEmpty()) {
                    Text(
                        "No extra alternatives match your current equipment and joint selections for this slot.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    alternatives.forEach { alt ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    onSubstitute(slot, alt.exercise.id)
                                    showSwapSheet = false
                                },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AnimatedCoachThumbnail(
                                    exerciseId = alt.exercise.id,
                                    exerciseName = alt.exercise.name,
                                    reducedMotion = reducedMotion,
                                    modifier = Modifier.size(62.dp),
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(alt.exercise.name, style = MaterialTheme.typography.titleMedium)
                                    Text(targetMusclesLabel(alt.exercise), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    val unitTxt = if (alt.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
                                    Text(
                                        "${alt.sets} sets × ${alt.target()} $unitTxt · ${loadLabel(alt.load, p.unit)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("Use", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLoadPicker) {
        ModalBottomSheet(
            onDismissRequest = { showLoadPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Choose your weight", style = MaterialTheme.typography.titleLarge)
                Text("Your choice is saved for this exercise and compatible movements.", style = MaterialTheme.typography.bodySmall)
                rx.loadOptions.forEach { option ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onLoadChanged(slot, option); showLoadPicker = false },
                        shape = RoundedCornerShape(16.dp),
                        color = if (option == chosenLoad) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(Modifier.padding(14.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(loadLabel(option, p.unit), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (option == chosenLoad) {
                                RhythmIcon(RhythmSymbol.CHECK, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOverviewSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOverviewSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Workout overview", style = MaterialTheme.typography.titleLarge)
                exercises.forEachIndexed { idx, ex ->
                    val done = w.sets.count { it.slot == idx }
                    val skipped = idx in w.skippedSlots
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { activeSlot = idx; showOverviewSheet = false },
                        shape = RoundedCornerShape(16.dp),
                        color = if (idx == slot) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(sessionPhase(ex.exercise).title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text("${idx + 1}. ${ex.exercise.name}", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                when {
                                    skipped -> "Skipped"
                                    done >= ex.sets -> "Done"
                                    else -> "$done/${ex.sets}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    val resting = deadline?.let { it > SystemClock.elapsedRealtime() && restRemaining > 0 } == true
    val restPending = deadline?.let { it > SystemClock.elapsedRealtime() } == true
    val working = !slotComplete && !slotSkipped && !restPending

    val setRest = minOf(rest, rx.restSeconds ?: rest)

    fun completeSet(amount: Int, effort: Int?) {
        if (!working || !readyToExercise || busy) return
        onSet(slot, loggedCount, chosenLoad, amount, effort)
        val finishesSlot = loggedCount + 1 >= rx.sets
        val finishesWorkout = finishesSlot && exercises.indices.none { idx ->
            idx != slot && idx !in w.skippedSlots && w.sets.count { it.slot == idx } < exercises[idx].sets
        }
        if (!finishesWorkout) timer.start(setRest)
    }
    val latestComplete by rememberUpdatedState(::completeSet)

    // Timed moves count down on their own: 3 seconds to get ready, then the target time, then the set is logged.
    LaunchedEffect(slot, loggedCount, working, running, busy, readyToExercise) {
        if (!isTimed || !working || !running || !readyToExercise || busy) return@LaunchedEffect
        while (timedLeft > 0) { delay(1000L); timedLeft -= 1 }
        latestComplete(targetAmount, null)
    }

    val haptics = LocalHapticFeedback.current
    val countdownScale = remember { Animatable(1f) }
    val countdownAlpha = remember { Animatable(1f) }
    val flashAlpha = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.55f) }
    val ringAlpha = remember { Animatable(0f) }
    var countdownText by remember(w.id) { mutableStateOf("3") }
    var isGoBeat by remember(w.id) { mutableStateOf(false) }

    LaunchedEffect(starting) {
        if (!starting) return@LaunchedEffect
        val beats = listOf("3" to false, "2" to false, "1" to false, "START!" to true)
        for ((label, isGo) in beats) {
            countdownText = label
            isGoBeat = isGo
            getReady = label.toIntOrNull() ?: 0
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (isGo) {
                launch {
                    delay(110)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
            if (!reducedMotion) {
                countdownScale.snapTo(if (isGo) 0.42f else 0.35f)
                countdownAlpha.snapTo(1f)
                flashAlpha.snapTo(if (isGo) 0.44f else 0.28f)
                ringScale.snapTo(0.5f)
                ringAlpha.snapTo(0.92f)

                val popJob = launch {
                    countdownScale.animateTo(
                        targetValue = 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = if (isGo) Spring.StiffnessMediumLow else Spring.StiffnessMedium,
                        ),
                    )
                }
                val flashJob = launch {
                    flashAlpha.animateTo(0f, tween(durationMillis = if (isGo) 420 else 300, easing = FastOutSlowInEasing))
                }
                val ringScaleJob = launch {
                    ringScale.animateTo(if (isGo) 2.6f else 2.2f, tween(durationMillis = if (isGo) 460 else 560, easing = FastOutSlowInEasing))
                }
                val ringFadeJob = launch {
                    ringAlpha.animateTo(0f, tween(durationMillis = if (isGo) 460 else 560, easing = FastOutSlowInEasing))
                }
                delay(if (isGo) 520L else 820L)
                if (!isGo) {
                    countdownAlpha.animateTo(0f, tween(110))
                }
                popJob.cancel(); flashJob.cancel(); ringScaleJob.cancel(); ringFadeJob.cancel()
            } else {
                countdownScale.snapTo(1f)
                countdownAlpha.snapTo(1f)
                flashAlpha.snapTo(0f)
                ringAlpha.snapTo(0f)
                delay(if (isGo) 550L else 900L)
            }
        }
        onBegin()
        starting = false
    }

    // Dismiss the start prompt immediately once countdown begins so 3-2-1-START pops right on the workout screen.
    val showStartPrompt = !readyToExercise && !starting && working && !showLoadPicker && !showOverviewSheet && !showExercisePreferences
    if (showStartPrompt) {
        Dialog(
            onDismissRequest = { if (!busy) onBack() },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
        ) {
            Surface(
                Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.14f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                        .padding(if (sideways) 8.dp else 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
                ) {
                    Surface(
                        shape = RoundedCornerShape(32.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shadowElevation = 10.dp,
                    ) {
                        Column(
                            Modifier.padding(horizontal = 24.dp, vertical = if (sideways) 12.dp else 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (sideways) 6.dp else 14.dp),
                        ) {
                            Text(rx.exercise.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                            Text(
                                "Set ${loggedCount + 1} of ${rx.sets} · $targetAmount ${if (isTimed) "seconds" else "reps"}",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                            if (supportsLoad) {
                                Text("Use ${loadLabel(chosenLoad, p.unit)}", style = MaterialTheme.typography.titleMedium)
                                if (rx.loadOptions.size > 1) TextButton(
                                    enabled = !busy,
                                    onClick = { showLoadPicker = true },
                                ) { Text("Go heavier / lighter") }
                            }
                            Button(
                                enabled = !busy,
                                onClick = { starting = true },
                                shape = CircleShape,
                                modifier = Modifier.size(if (sideways) 104.dp else 164.dp),
                                contentPadding = PaddingValues(12.dp),
                            ) {
                                Text("START", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                            }
                            if (!sideways) Text("Tap to begin", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                                TextButton(enabled = !busy, onClick = onBack) { Text("Back to plan") }
                                TextButton(enabled = !busy, onClick = { showOverviewSheet = true }) { Text("Exercise list") }
                            }
                        }
                    }
                }
            }
        }
    }

    // When a rest ends after the last set of a move, go straight to the next move.
    var wasResting by remember { mutableStateOf(false) }
    LaunchedEffect(resting) {
        if (resting) {
            wasResting = true
        } else if (wasResting) {
            wasResting = false
            if (slotComplete && !allDone) nextSlot?.let { activeSlot = it }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    Column(
        Modifier.fillMaxSize()
            .then(if (showStartPrompt) Modifier.blur(3.dp) else Modifier)
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Controls wrap independently on narrow screens and at larger text sizes.
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            SectionBack("Plan", onBack)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Move back and forth between exercises; finished ones are only viewed, never repeated.
                if (!compact) TextButton(
                    onClick = { activeSlot = (slot - 1).coerceAtLeast(0) },
                    enabled = slot > 0,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    contentPadding = PaddingValues(0.dp),
                ) { Text("‹", fontSize = 28.sp) }
                TextButton(onClick = { showOverviewSheet = true }, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text("${slot + 1}/${exercises.size} · List")
                }
                if (!compact) TextButton(
                    onClick = { activeSlot = (slot + 1).coerceAtMost(exercises.size - 1) },
                    enabled = slot < exercises.size - 1,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    contentPadding = PaddingValues(0.dp),
                ) { Text("›", fontSize = 28.sp) }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RhythmIcon(RhythmSymbol.CLOCK, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(formatClock(elapsedSec), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        LinearProgressIndicator(
            progress = { (completedSetsTotal.toFloat() / totalSetsPlanned.toFloat()).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(6.dp).clip(RoundedCornerShape(99.dp)),
            color = PumpCoral,
            trackColor = MaterialTheme.colorScheme.primaryContainer,
        )

        WorkoutMusicControls(Modifier.align(Alignment.End).padding(horizontal = 20.dp))

        if (resting) {
            val upNextSlot = if (slotComplete) nextSlot ?: slot else slot
            val upNext = exercises[upNextSlot]
            val upNextSet = if (slotComplete) 1 else loggedCount + 1
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("REST", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    formatClock(restRemaining),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = if (sideways) 56.sp else 84.sp),
                    fontWeight = FontWeight.ExtraBold,
                )
                Text("Breathe, shake it out, sip some water.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(if (sideways) 8.dp else 28.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedCoachThumbnail(
                            exerciseId = upNext.exercise.id,
                            exerciseName = upNext.exercise.name,
                            reducedMotion = reducedMotion,
                            modifier = Modifier.size(84.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("UP NEXT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(upNext.exercise.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Set $upNextSet of ${upNext.sets} · ${upNext.target()} ${if (upNext.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(loadLabel(upNext.load, p.unit), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Surface(tonalElevation = 4.dp, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = { timer.start(restRemaining + 15) }, modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)) { Text("+15 sec", maxLines = 1) }
                    Button(onClick = { timer.cancel() }, modifier = Modifier.weight(2f).heightIn(min = 54.dp)) { Text("Skip rest", fontWeight = FontWeight.ExtraBold) }
                }
            }
        } else {
            val moveName: @Composable () -> Unit = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = if (sideways) 0.dp else 8.dp)) {
                    Text(
                        rx.exercise.name,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            val setCard: @Composable () -> Unit = {
            // What to do, in plain numbers: sets, one target, weight, rest.
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = if (sideways) 4.dp else 12.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val unitWord = if (isTimed) "seconds" else "reps"
                    when {
                        slotSkipped -> Text("Skipped", style = MaterialTheme.typography.headlineMedium)
                        slotComplete -> Text(if (rx.sets == 1) "Set done" else "All ${rx.sets} sets done", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        else -> {
                            Text(
                                "Set ${loggedCount + 1} of ${rx.sets}",
                                style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (isTimed) {
                                Text(
                                    formatClock(timedLeft),
                                    style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                )

                            } else {
                                Text("$targetAmount $unitWord", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                    if (!slotSkipped && supportsLoad) {
                        if (!compact && rx.loadOptions.size > 1 && !slotComplete) {
                            TextButton(onClick = { showLoadPicker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Use ${loadLabel(chosenLoad, p.unit)} / Change", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text("Use ${loadLabel(chosenLoad, p.unit)}",
                                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "$setRest sec rest",
                            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            }
            val moveActions: @Composable () -> Unit = {
            if (compact) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isTimed && readyToExercise && working && timedLeft > 0) {
                        Button(onClick = { running = !running }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(if (running) "Pause" else "Resume")
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { showActions = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Options")
                        }
                        DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                            DropdownMenuItem(text = { Text("Exercise preferences") },
                                onClick = { showActions = false; showExercisePreferences = true })
                            DropdownMenuItem(text = { Text("Form cues") }, onClick = { showActions = false; showForm = true })
                            if (rx.loadOptions.size > 1 && !slotComplete) DropdownMenuItem(text = { Text("Go heavier / lighter") },
                                onClick = { showActions = false; showLoadPicker = true })
                            if (loggedCount == 0) {
                                DropdownMenuItem(text = { Text("Swap movement") },
                                    onClick = { showActions = false; showSwapSheet = true })
                                DropdownMenuItem(text = { Text(if (slotSkipped) "Restore movement" else "Skip movement") },
                                    onClick = {
                                        showActions = false
                                        if (slotSkipped) onUnskip(slot) else {
                                            onSkip(slot)
                                            nextSlot?.let { activeSlot = it }
                                        }
                                    })
                            }
                            if (!allDone) DropdownMenuItem(text = { Text(if (w.sets.isEmpty()) "End workout" else "End & save workout") },
                                onClick = { showActions = false; endWorkout() })
                        }
                    }
                }
            } else {
            if (isTimed && readyToExercise && working && timedLeft > 0) {
                OutlinedButton(
                    onClick = { running = !running },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (running) "Pause" else "Resume") }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { showForm = !showForm }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (showForm) "Hide form cues" else "Form cues")
                }
                TextButton(onClick = { showExercisePreferences = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Exercise preferences")
                }
            }
            if (showForm) AlertDialog(
                onDismissRequest = { showForm = false }, title = { Text(rx.exercise.name) },
                text = { Text(rx.exercise.directions) },
                confirmButton = { TextButton(onClick = { showForm = false }) { Text("Close") } })

            // Swap & Guilt-free Skip Row
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (loggedCount == 0) {
                    OutlinedButton(
                        onClick = { showSwapSheet = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        RhythmIcon(RhythmSymbol.SWAP, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Swap")
                    }
                    if (slotSkipped) {
                        FilledTonalButton(
                            onClick = { onUnskip(slot) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Restore") }
                    } else {
                        TextButton(
                            onClick = {
                                onSkip(slot)
                                nextSlot?.let { activeSlot = it }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Skip") }
                    }
                }
            }
            }
            if (compact && showForm) AlertDialog(
                onDismissRequest = { showForm = false }, title = { Text(rx.exercise.name) },
                text = { Text(rx.exercise.directions) },
                confirmButton = { TextButton(onClick = { showForm = false }) { Text("Close") } })
            }
            val primaryAction: @Composable () -> Unit = {
        // Fixed Primary Bottom CTA
        Surface(tonalElevation = 4.dp, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = if (sideways) 8.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when {
                    allDone -> Button(
                        onClick = endWorkout,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    ) { Text("Finish workout", fontWeight = FontWeight.ExtraBold) }
                    slotComplete || slotSkipped -> Button(
                        onClick = { nextSlot?.let { activeSlot = it } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    ) { Text("Next movement", fontWeight = FontWeight.ExtraBold) }
                    else -> Button(
                        onClick = {
                            val amount = if (isTimed) (targetAmount - timedLeft).coerceAtLeast(1) else targetAmount
                            completeSet(amount, null)
                        },
                        enabled = !busy && readyToExercise,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    ) {
                        Text(
                            "Done · set ${loggedCount + 1} of ${rx.sets}",
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                if (!allDone && !compact) {
                    TextButton(
                        onClick = endWorkout,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(if (w.sets.isEmpty()) "End workout" else "End & save workout") }
                }
            }
            }
            }
            val demo: @Composable (Modifier) -> Unit = { modifier ->
                AnimatedCoachCard(
                    exerciseId = rx.exercise.id,
                    exerciseName = rx.exercise.name,
                    reducedMotion = reducedMotion,
                    modifier = modifier,
                    fillAvailableSpace = true,
                    paused = !readyToExercise,
                )
            }
            if (isSideBySide()) {
                // Held sideways: the demo keeps the full height and the controls scroll beside it.
                Row(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp)) {
                    demo(Modifier.weight(1.1f).fillMaxHeight().padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            moveName()
                            setCard()
                            moveActions()
                        }
                        primaryAction()
                    }
                }
            } else {
                moveName()
                Column(
                    Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    setCard()
                    demo(Modifier.weight(1f))
                    moveActions()
                }
                primaryAction()
            }
        }
    }

    // Energetic popping and flashing 3-2-1-START overlay directly on the actual workout screen.
    if (starting) {
        val pulseColor = if (isGoBeat) PumpCoral else PumpCoralDeep
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x4A0C0B16)),
            contentAlignment = Alignment.Center,
        ) {
            // The fades are read only while drawing, so they never rebuild the workout screen behind them.
            Canvas(Modifier.fillMaxSize()) {
                val flash = flashAlpha.value
                if (flash > 0.005f) drawRect(
                    Brush.radialGradient(listOf(pulseColor.copy(alpha = flash), pulseColor.copy(alpha = flash * 0.35f), Color.Transparent)),
                )
            }
            Canvas(
                Modifier
                    .size(220.dp)
                    .graphicsLayer {
                        scaleX = ringScale.value
                        scaleY = ringScale.value
                        alpha = ringAlpha.value
                    },
            ) {
                drawCircle(
                    color = if (isGoBeat) Color.White else PumpCoral,
                    radius = size.minDimension * 0.44f,
                    style = Stroke(width = if (isGoBeat) 12.dp.toPx() else 9.dp.toPx()),
                )
            }
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = countdownScale.value
                        scaleY = countdownScale.value
                        alpha = countdownAlpha.value
                    }
                    .size(if (isGoBeat) 232.dp else 204.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (isGoBeat) listOf(PumpCoral, PumpCoralDeep)
                            else listOf(Color(0xF01C162A), Color(0xD80E0C1A)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        color = if (isGoBeat) Color.White.copy(alpha = 0.85f) else PumpCoral.copy(alpha = 0.9f),
                        radius = size.minDimension / 2f - 4.dp.toPx(),
                        style = Stroke(width = 4.5.dp.toPx()),
                    )
                }
                Text(
                    text = countdownText,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (isGoBeat) 56.sp else 118.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = if (isGoBeat) 2.sp else (-3).sp,
                        shadow = Shadow(
                            color = Color(0x99000000),
                            offset = Offset(0f, 6f),
                            blurRadius = 18f,
                        ),
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
            if (!isGoBeat) {
                Surface(
                    onClick = { starting = false },
                    modifier = Modifier
                        // Below the ring when there is height for it, beside it when there is not.
                        .align(if (sideways) Alignment.CenterEnd else Alignment.Center)
                        .padding(end = if (sideways) 40.dp else 0.dp)
                        .offset(y = if (sideways) 0.dp else 148.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xE012101D),
                ) {
                    Text(
                        "Cancel",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
    }
}

internal fun formatClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
