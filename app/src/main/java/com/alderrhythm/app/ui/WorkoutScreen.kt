package com.alderrhythm.app.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.targetMusclesLabel
import kotlinx.coroutines.delay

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
    onSet: (Int, Int, Load, Int, Int) -> Unit,
    onSubstitute: (Int, String) -> Unit,
    onSkip: (Int) -> Unit,
    onUnskip: (Int) -> Unit,
    onFinish: () -> Unit,
    onBack: () -> Unit,
    busy: Boolean,
) {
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

    var chosenLoad by remember(rx.exercise.id, rx.load, rx.loadOptions) { mutableStateOf(rx.load) }
    var targetAmount by remember(rx.exercise.id, loggedCount) { mutableIntStateOf(rx.minimum) }
    var effort by remember(rx.exercise.id, loggedCount) { mutableIntStateOf(5) }
    var showSwapSheet by rememberSaveable { mutableStateOf(false) }
    var showLoadPicker by rememberSaveable { mutableStateOf(false) }
    var showOverviewSheet by rememberSaveable { mutableStateOf(false) }

    // Live workout elapsed clock (seconds since startedAt)
    var elapsedSec by remember(w.startedAt) {
        mutableIntStateOf(((System.currentTimeMillis() - w.startedAt) / 1000L).toInt().coerceAtLeast(0))
    }
    LaunchedEffect(w.startedAt) {
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - w.startedAt) / 1000L).toInt().coerceAtLeast(0)
            delay(1000L)
        }
    }

    // Per-exercise countdown timer (timed movements or optional set-pace countdown)
    val defaultCountdown = if (rx.exercise.targetUnit == TargetUnit.SECONDS) rx.minimum.coerceIn(10, 600) else 45
    var countdownSec by remember(slot, rx.exercise.id, loggedCount) { mutableIntStateOf(defaultCountdown) }
    var countdownRunning by remember(slot, rx.exercise.id, loggedCount) { mutableStateOf(false) }
    LaunchedEffect(countdownRunning, countdownSec) {
        if (!countdownRunning) return@LaunchedEffect
        if (countdownSec <= 0) {
            countdownRunning = false
            return@LaunchedEffect
        }
        delay(1000L)
        countdownSec = (countdownSec - 1).coerceAtLeast(0)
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
            val left = ((target - SystemClock.elapsedRealtime()) / 1000L).toInt().coerceAtLeast(0)
            restRemaining = left
            if (left <= 0) break
            delay(250L)
        }
    }

    // Top 5 recommended alternatives targeting the same muscles
    val alternatives = remember(p, w, slot, history) {
        engine.alternatives(p, w, slot, history).take(5)
    }

    val totalSetsPlanned = exercises.indices.filter { it !in w.skippedSlots }.sumOf { exercises[it].sets }.coerceAtLeast(1)
    val completedSetsTotal = w.sets.size
    val allDone = exercises.indices.all { idx -> idx in w.skippedSlots || w.sets.count { it.slot == idx } >= exercises[idx].sets }
    val nextSlot = exercises.indices.firstOrNull { idx ->
        idx > slot && idx !in w.skippedSlots && w.sets.count { it.slot == idx } < exercises[idx].sets
    } ?: exercises.indices.firstOrNull { idx ->
        idx != slot && idx !in w.skippedSlots && w.sets.count { it.slot == idx } < exercises[idx].sets
    }

    if (showSwapSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSwapSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Swap movement", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Top ${alternatives.size} alternatives targeting ${targetMusclesLabel(rx.exercise)} (using your owned equipment).",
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
                                        "${alt.sets}×${alt.minimum}–${alt.maximum} $unitTxt · ${loadLabel(alt.load, p.unit)}",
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
                Text("Owned weights for ${rx.exercise.name}", style = MaterialTheme.typography.titleLarge)
                rx.loadOptions.forEach { option ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { chosenLoad = option; showLoadPicker = false },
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

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Top Header with Elapsed Timer
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionBack("Plan", onBack)
            TextButton(onClick = { showOverviewSheet = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("${slot + 1}/${exercises.size} · List")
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

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Exercise Title & Target Muscles
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${sessionPhase(rx.exercise).title} · ${targetMusclesLabel(rx.exercise)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    rx.exercise.name,
                    style = MaterialTheme.typography.headlineLarge,
                )
            }

            // 3 Bold Prescription Pills: SETS · REPS/TIME · RECOMMENDED OWNED WEIGHT
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrescriptionPill(
                    label = "SETS",
                    value = "${(loggedCount + if (slotComplete) 0 else 1).coerceAtMost(rx.sets)} / ${rx.sets}",
                    modifier = Modifier.weight(0.9f),
                )
                PrescriptionPill(
                    label = if (rx.exercise.targetUnit == TargetUnit.SECONDS) "TIME" else "REPS",
                    value = "${rx.minimum}–${rx.maximum}",
                    modifier = Modifier.weight(1f),
                )
                PrescriptionPill(
                    label = "WEIGHT",
                    value = shortLoadLabel(chosenLoad, p.unit),
                    clickable = rx.loadOptions.size > 1 && !slotComplete,
                    onClick = { showLoadPicker = true },
                    modifier = Modifier.weight(1.3f),
                )
            }

            // Live Follow-Along Animated Coach Arena (Flexio + Pump House pink)
            AnimatedCoachCard(
                exerciseId = rx.exercise.id,
                exerciseName = rx.exercise.name,
                reducedMotion = reducedMotion,
                compact = true,
                showChecklist = true,
            )

            // Prominent Countdown Timer (and active Rest Countdown when resting)
            if (restRemaining > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Rest countdown", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(formatClock(restRemaining), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        TextButton(onClick = { timer.cancel() }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Skip rest")
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 1.dp,
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                if (rx.exercise.targetUnit == TargetUnit.SECONDS) "Interval countdown" else "Pace timer",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                formatClock(countdownSec),
                                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { countdownRunning = false; countdownSec = defaultCountdown },
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                            ) { Text("Reset") }
                            FilledTonalButton(
                                onClick = { countdownRunning = !countdownRunning },
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                            ) { Text(if (countdownRunning) "Pause" else "Start") }
                        }
                    }
                }
            }

            // Quick-adjust logged reps/sec & effort
            if (!slotComplete && !slotSkipped) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (rx.exercise.targetUnit == TargetUnit.SECONDS) "Seconds completed" else "Reps completed",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val stepDelta = if (rx.exercise.targetUnit == TargetUnit.SECONDS) 5 else 1
                                FilledTonalButton(
                                    onClick = { targetAmount = (targetAmount - stepDelta).coerceAtLeast(1) },
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    contentPadding = PaddingValues(0.dp),
                                ) { Text("−", fontSize = 18.sp) }
                                Text("$targetAmount", style = MaterialTheme.typography.titleLarge)
                                FilledTonalButton(
                                    onClick = { targetAmount = (targetAmount + stepDelta).coerceAtMost(600) },
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    contentPadding = PaddingValues(0.dp),
                                ) { Text("+", fontSize = 18.sp) }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3 to "Easy", 5 to "Steady", 8 to "Hard").forEach { (valEffort, text) ->
                                FilterChip(
                                    selected = effort == valEffort,
                                    onClick = { effort = valEffort },
                                    label = { Text(text) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Swap & Guilt-free Skip Row
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (loggedCount == 0) {
                    OutlinedButton(
                        onClick = { showSwapSheet = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        RhythmIcon(RhythmSymbol.SWAP, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Swap (${alternatives.size})")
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
                        ) { Text("Skip movement") }
                    }
                }
            }

            // Up Next Preview
            if (nextSlot != null) {
                val upNext = exercises[nextSlot]
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { activeSlot = nextSlot },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedCoachThumbnail(
                            exerciseId = upNext.exercise.id,
                            exerciseName = upNext.exercise.name,
                            reducedMotion = reducedMotion,
                            animate = false,
                            modifier = Modifier.size(46.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text("UP NEXT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(upNext.exercise.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        RhythmIcon(RhythmSymbol.NEXT, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Fixed Primary Bottom CTA
        Surface(tonalElevation = 4.dp, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when {
                    allDone -> Button(
                        onClick = onFinish,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    ) { Text("Finish workout (+60 pts)", fontWeight = FontWeight.ExtraBold) }
                    slotComplete || slotSkipped -> Button(
                        onClick = { nextSlot?.let { activeSlot = it } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    ) { Text("Next movement", fontWeight = FontWeight.ExtraBold) }
                    else -> Button(
                        onClick = {
                            onSet(slot, loggedCount, chosenLoad, targetAmount, effort)
                            if (loggedCount + 1 < rx.sets) {
                                timer.start(rest)
                            } else {
                                nextSlot?.let { activeSlot = it }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    ) {
                        Text(
                            "Complete set ${loggedCount + 1} of ${rx.sets} (+15 pts)",
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                if (!allDone) {
                    TextButton(
                        onClick = onFinish,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("End & save workout") }
                }
            }
        }
    }
}

@Composable
private fun PrescriptionPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    clickable: Boolean = false,
    onClick: () -> Unit = {},
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun shortLoadLabel(load: Load, unit: WeightUnit): String = when (load.kind) {
    LoadKind.BODYWEIGHT -> "Bodyweight"
    LoadKind.BAND -> load.band?.let { label(it) } ?: "Band"
    LoadKind.MACHINE -> load.machine?.let { if (it == Machine.STATIONARY_BIKE) "Bike" else loadLabel(load, unit) } ?: "Machine"
    else -> load.grams?.let { g ->
        val w = unit.fromGrams(g)
        val rounded = if (w % 1.0 == 0.0) w.toInt().toString() else "%.1f".format(w)
        if (load.pieces > 1) "$rounded ${unit.suffix}×${load.pieces}" else "$rounded ${unit.suffix}"
    } ?: loadLabel(load, unit)
}

internal fun formatClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
