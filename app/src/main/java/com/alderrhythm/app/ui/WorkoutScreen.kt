package com.alderrhythm.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.movementById
import com.alderrhythm.app.engine.sessionPhase
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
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
    busy: Boolean = false,
) {
    BackHandler(onBack = onBack)
    val exercises = w.plan.exercises
    var slot by rememberSaveable(w.id) {
        mutableIntStateOf(
            exercises.indices.firstOrNull { i -> i !in w.skippedSlots && w.sets.count { it.slot == i } < exercises[i].sets }
                ?: (exercises.size - 1).coerceAtLeast(0),
        )
    }
    var overview by remember { mutableStateOf(false) }
    var finish by remember { mutableStateOf(false) }
    var showSwap by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Int?>(null) }

    fun advanceFrom(index: Int) {
        val next = (1 until exercises.size).map { (index + it) % exercises.size }
            .firstOrNull { candidate -> candidate !in w.skippedSlots && w.sets.count { it.slot == candidate } < exercises[candidate].sets }
        if (next != null) slot = next
    }

    LaunchedEffect(w.sets, w.skippedSlots, pending) {
        val i = pending
        if (i != null && i in exercises.indices && (w.sets.count { it.slot == i } >= exercises[i].sets || i in w.skippedSlots)) {
            if (slot == i) advanceFrom(i)
            pending = null
        }
    }

    val complete = exercises.indices.count { i -> w.sets.count { it.slot == i } >= exercises[i].sets }
    val skippedCount = exercises.indices.count { i -> i in w.skippedSlots && w.sets.count { it.slot == i } < exercises[i].sets }
    val deadline by timer.deadlineElapsedMs.collectAsState()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(deadline) {
        while (deadline != null) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
    }

    val current = slot.coerceIn(0, (exercises.size - 1).coerceAtLeast(0))
    val rx = exercises.getOrNull(current)
    val logs = w.sets.filter { it.slot == current }
    val isSkipped = current in w.skippedSlots && logs.isEmpty()
    val lastLog = logs.lastOrNull()
    val alternatives = remember(p, w, current, history) { engine.alternatives(p, w, current, history) }
    var load by remember(w.id, current, rx) { mutableStateOf(lastLog?.load ?: rx?.load) }
    var amount by rememberSaveable(w.id, current, rx?.exercise?.id) {
        mutableStateOf(lastLog?.amount?.toString() ?: rx?.minimum?.toString() ?: "1")
    }
    var effort by rememberSaveable(w.id, current, rx?.exercise?.id) {
        mutableStateOf(lastLog?.effort?.toString() ?: "5")
    }

    // Local built-in interval countdown for timed movements
    var intervalRemaining by rememberSaveable(w.id, current, rx?.exercise?.id) { mutableIntStateOf(0) }
    var intervalRunning by rememberSaveable(w.id, current, rx?.exercise?.id) { mutableStateOf(false) }
    LaunchedEffect(intervalRunning, w.id, current) {
        while (intervalRunning && intervalRemaining > 0) {
            delay(1000)
            intervalRemaining = (intervalRemaining - 1).coerceAtLeast(0)
            if (intervalRemaining == 0) intervalRunning = false
        }
    }

    val bodyScroll = rememberScrollState()
    LaunchedEffect(w.id, current, rx?.exercise?.id) { bodyScroll.scrollTo(0) }
    val maxAmount = if (rx?.exercise?.targetUnit == TargetUnit.SECONDS) 3600 else 1000
    var showLoads by remember(w.id, current) { mutableStateOf(false) }
    var validation by remember(w.id, current) { mutableStateOf<String?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val shortViewport = maxHeight < 520.dp
        val header: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionBack("Plan", onBack)
                TextButton(onClick = { overview = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Overview") }
            }
            val activeDeadline = deadline
            val remainingMs = activeDeadline?.let { (it - maxOf(now, SystemClock.elapsedRealtime())).coerceAtLeast(0) }
            val remainingSeconds = remainingMs?.let { ((it + 999) / 1000).toInt().coerceIn(0, rest) }
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            remainingSeconds?.let { "Rest: ${it}s" } ?: "Rest: ${rest}s",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        TextButton(
                            onClick = {
                                if (activeDeadline == null) {
                                    now = SystemClock.elapsedRealtime()
                                    timer.start(rest)
                                } else {
                                    timer.cancel()
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(if (activeDeadline == null) "Start" else "Cancel") }
                    }
                    if (remainingMs != null && rest > 0) {
                        LinearProgressIndicator(
                            progress = { (remainingMs.toFloat() / (rest * 1000f)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        val footer: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (rx != null && logs.size < rx.sets && !isSkipped) {
                    Button(
                        onClick = {
                            val a = amount.toIntOrNull(); val e = effort.toIntOrNull()
                            if (a == null || a !in 1..maxAmount || e == null || e !in 1..10) {
                                validation = "Enter an amount from 1 to $maxAmount and an effort from 1 to 10."
                            } else {
                                validation = null
                                intervalRunning = false
                                if (logs.size + 1 >= rx.sets) pending = current
                                onSet(current, logs.size, load ?: rx.load, a, e)
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Log set ${logs.size + 1} of ${rx.sets}") }
                    TextButton(onClick = { finish = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Review and finish") }
                } else {
                    Button(
                        onClick = { finish = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Review and finish") }
                }
            }
        }

        Column(Modifier.fillMaxSize()) {
            if (!shortViewport) header()
            Column(
                Modifier.weight(1f).verticalScroll(bodyScroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (shortViewport) header()
                Text(w.plan.title, style = MaterialTheme.typography.headlineMedium)
                val statusText = buildString {
                    append("$complete of ${exercises.size} complete")
                    if (skippedCount > 0) append(" · $skippedCount skipped")
                }
                Text(statusText, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (rx != null) {
                    val phase = sessionPhase(rx.exercise)
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val progress by animateFloatAsState(
                                if (rx.sets > 0) (logs.size.toFloat() / rx.sets).coerceIn(0f, 1f) else 1f,
                                tween(300),
                                label = "Set progress",
                            )
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "MOVEMENT ${current + 1} OF ${exercises.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ) {
                                    Text(
                                        phase.title,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                            AnimatedContent(targetState = rx.exercise.name, label = "Movement") { name ->
                                Text(name, style = MaterialTheme.typography.headlineMedium)
                            }
                            AnimatedCoachCard(
                                exerciseId = rx.exercise.id,
                                exerciseName = rx.exercise.name,
                                reducedMotion = reducedMotion,
                                compact = shortViewport,
                            )
                            Text(rx.exercise.directions, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${logs.size} of ${rx.sets} sets logged · ${rx.minimum}–${rx.maximum} ${label(rx.exercise.targetUnit).lowercase()}",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            rx.tempo?.let { Text("Tempo: $it", style = MaterialTheme.typography.bodyMedium) }

                            if (logs.isNotEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Logged sets", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                        logs.forEachIndexed { index, set ->
                                            Text(
                                                "Set ${index + 1} · ${set.amount} ${label(set.exercise.targetUnit).lowercase()} · ${loadLabel(set.load, p.unit)} · effort ${set.effort}/10",
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        }
                                    }
                                }
                            }

                            when {
                                isSkipped -> {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Skipped for today", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "Listening to your body is part of sustainable training — no guilt at all.",
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                            TextButton(
                                                onClick = { onUnskip(current) },
                                                enabled = !busy,
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) { Text("Bring back this movement") }
                                        }
                                    }
                                }
                                logs.size >= rx.sets -> {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ) {
                                        Text(
                                            "All sets logged for this movement",
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                                else -> {
                                    if (rx.exercise.targetUnit == TargetUnit.SECONDS) {
                                        val targetSecs = (amount.toIntOrNull() ?: rx.minimum).coerceIn(5, maxAmount)
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium,
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column {
                                                    Text("Interval timer", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                                    Text(
                                                        if (intervalRemaining > 0) "${intervalRemaining}s left" else "${targetSecs}s ready",
                                                        style = MaterialTheme.typography.titleMedium,
                                                    )
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    FilledTonalButton(
                                                        onClick = {
                                                            if (intervalRunning) {
                                                                intervalRunning = false
                                                            } else {
                                                                if (intervalRemaining == 0) intervalRemaining = targetSecs
                                                                intervalRunning = true
                                                            }
                                                        },
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                    ) { Text(if (intervalRunning) "Pause" else "Start") }
                                                    if (intervalRemaining > 0 && !intervalRunning) {
                                                        TextButton(
                                                            onClick = { intervalRemaining = 0 },
                                                            modifier = Modifier.heightIn(min = 48.dp),
                                                        ) { Text("Reset") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Text("Load: ${loadLabel(load ?: rx.load, p.unit)}")
                                    if (rx.loadOptions.size > 1) {
                                        TextButton(onClick = { showLoads = !showLoads }, modifier = Modifier.heightIn(min = 48.dp)) {
                                            Text(if (showLoads) "Close load choices" else "Change load")
                                        }
                                        if (showLoads) Choices("Available loads", rx.loadOptions, load ?: rx.load, p.unit) { load = it; showLoads = false }
                                    }
                                    WorkoutStepper(label(rx.exercise.targetUnit), amount, { amount = it }, 1, maxAmount)
                                    WorkoutStepper("Effort 1–10", effort, { effort = it }, 1, 10)
                                    validation?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                    if (logs.isEmpty()) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (alternatives.isNotEmpty()) {
                                                TextButton(
                                                    onClick = { showSwap = true },
                                                    enabled = !busy,
                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                ) { Text("Swap movement") }
                                            }
                                            TextButton(
                                                onClick = {
                                                    intervalRunning = false
                                                    pending = current
                                                    onSkip(current)
                                                },
                                                enabled = !busy,
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) { Text("Skip for today") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    OutlinedButton(onClick = { slot-- }, enabled = slot > 0, modifier = Modifier.heightIn(min = 48.dp)) { Text("Previous") }
                    OutlinedButton(onClick = { slot++ }, enabled = slot < exercises.lastIndex, modifier = Modifier.heightIn(min = 48.dp)) { Text("Next") }
                }
                if (shortViewport) footer()
            }
            if (!shortViewport) footer()
        }
    }

    if (showSwap && rx != null) AlertDialog(
        onDismissRequest = { showSwap = false },
        title = { Text("Swap movement") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                alternatives.forEach { alt ->
                    val isGentle = movementById(alt.exercise.id)?.beginnerFriendly == true
                    val setLabel = if (alt.sets == 1) "1 set" else "${alt.sets} sets"
                    Surface(
                        onClick = { showSwap = false; onSubstitute(current, alt.exercise.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(alt.exercise.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                                if (isGentle) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ) {
                                        Text(
                                            "Gentler option",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            }
                            Text(
                                "$setLabel · ${alt.minimum}–${alt.maximum} ${label(alt.exercise.targetUnit).lowercase()} · ${loadLabel(alt.load, p.unit)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showSwap = false }) { Text("Cancel") } },
    )

    if (overview) AlertDialog(
        onDismissRequest = { overview = false },
        title = { Text("Workout overview") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                exercises.forEachIndexed { i, item ->
                    val loggedCount = w.sets.count { it.slot == i }
                    val isDone = loggedCount >= item.sets
                    val itemSkipped = i in w.skippedSlots && loggedCount == 0
                    val isCurrent = i == current
                    val phaseTitle = sessionPhase(item.exercise).title
                    Surface(
                        onClick = { slot = i; overview = false },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${i + 1}. ${item.exercise.name}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "$phaseTitle · $loggedCount/${item.sets} sets logged",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            when {
                                isDone -> Text("Done", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                itemSkipped -> Text("Skipped", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { overview = false }) { Text("Close") } },
    )

    if (finish) AlertDialog(
        onDismissRequest = { finish = false },
        title = { Text("Finish workout?") },
        text = {
            val remaining = exercises.size - complete - skippedCount
            val note = when {
                remaining <= 0 -> "Every planned movement is either complete or thoughtfully skipped for today."
                else -> "$remaining movement${if (remaining == 1) "" else "s"} left — you can still finish anytime and keep everything you logged."
            }
            Text("$complete done · $skippedCount skipped. $note")
        },
        confirmButton = { TextButton(onClick = { finish = false; onFinish() }) { Text("Finish workout") } },
        dismissButton = { TextButton(onClick = { finish = false }) { Text("Keep training") } },
    )
}

@Composable
private fun WorkoutStepper(title: String, value: String, onChange: (String) -> Unit, min: Int, max: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onChange(((value.toIntOrNull() ?: min).toLong() - 1).coerceIn(min.toLong(), max.toLong()).toString()) }, modifier = Modifier.height(56.dp)) { Text("-", modifier = Modifier.semantics { contentDescription = "Decrease $title" }) }
        OutlinedTextField(value, onChange, Modifier.weight(1f), label = { Text(title) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedButton(onClick = { onChange(((value.toIntOrNull() ?: min).toLong() + 1).coerceIn(min.toLong(), max.toLong()).toString()) }, modifier = Modifier.height(56.dp)) { Text("+", modifier = Modifier.semantics { contentDescription = "Increase $title" }) }
    }
}
