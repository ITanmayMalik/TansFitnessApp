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
    onFinish: (Int?) -> Unit,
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
    var showFeedback by rememberSaveable { mutableStateOf(false) }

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

    if (showFeedback) {
        AlertDialog(
            onDismissRequest = { showFeedback = false },
            title = { Text("How did that workout feel?") },
            text = { Text("Your answer sets how hard the next workouts are.") },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showFeedback = false; onFinish(-1) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Too easy, make it harder") }
                    FilledTonalButton(onClick = { showFeedback = false; onFinish(0) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Just right") }
                    FilledTonalButton(onClick = { showFeedback = false; onFinish(1) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Too hard, ease off") }
                    TextButton(onClick = { showFeedback = false; onFinish(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Skip") }
                }
            },
        )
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

            // One line of the prescription; tap the weight to change it.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val amount = "${rx.minimum}–${rx.maximum} ${if (rx.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"}"
                Text(
                    "Set ${(loggedCount + if (slotComplete) 0 else 1).coerceAtMost(rx.sets)} of ${rx.sets} · $amount",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (rx.loadOptions.size > 1 && !slotComplete) {
                    TextButton(onClick = { showLoadPicker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("· ${shortLoadLabel(chosenLoad, p.unit)}", fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Text(" · ${shortLoadLabel(chosenLoad, p.unit)}", style = MaterialTheme.typography.titleMedium)
                }
            }

            AnimatedCoachCard(
                exerciseId = rx.exercise.id,
                exerciseName = rx.exercise.name,
                reducedMotion = reducedMotion,
            )

            if (restRemaining > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Rest ${formatClock(restRemaining)}", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        TextButton(onClick = { timer.cancel() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Skip") }
                    }
                }
            }

            if (!slotComplete && !slotSkipped) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (rx.exercise.targetUnit == TargetUnit.SECONDS) "Seconds done" else "Reps done",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val stepDelta = if (rx.exercise.targetUnit == TargetUnit.SECONDS) 5 else 1
                        FilledTonalButton(
                            onClick = { targetAmount = (targetAmount - stepDelta).coerceAtLeast(1) },
                            modifier = Modifier.sizeIn(minWidth = 52.dp, minHeight = 52.dp),
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("−", fontSize = 20.sp) }
                        Text("$targetAmount", style = MaterialTheme.typography.headlineMedium)
                        FilledTonalButton(
                            onClick = { targetAmount = (targetAmount + stepDelta).coerceAtMost(600) },
                            modifier = Modifier.sizeIn(minWidth = 52.dp, minHeight = 52.dp),
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("+", fontSize = 20.sp) }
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
                        onClick = { showFeedback = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    ) { Text("Finish workout", fontWeight = FontWeight.ExtraBold) }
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
                            "Done · set ${loggedCount + 1} of ${rx.sets}",
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                if (!allDone) {
                    TextButton(
                        onClick = { showFeedback = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("End & save workout") }
                }
            }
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
