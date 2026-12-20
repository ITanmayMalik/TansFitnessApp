package com.alderrhythm.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.domain.*
import kotlinx.coroutines.delay

@Composable
internal fun WorkoutScreen(
    w: Workout, p: Profile, rest: Int, timer: RestTimer, engine: PlanEngine,
    history: List<Workout>, onSet: (Int, Int, Load, Int, Int) -> Unit,
    onSubstitute: (Int, String) -> Unit, onFinish: () -> Unit,
    onBack: () -> Unit, busy: Boolean = false,
) {
    BackHandler(onBack = onBack)
    val exercises = w.plan.exercises
    var slot by rememberSaveable(w.id) { mutableIntStateOf(exercises.indices.firstOrNull { i -> w.sets.count { it.slot == i } < exercises[i].sets } ?: (exercises.size - 1).coerceAtLeast(0)) }
    var overview by remember { mutableStateOf(false) }
    var finish by remember { mutableStateOf(false) }
    var showSwap by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(w.sets, pending) {
        val i = pending
        if (i != null && i in exercises.indices && w.sets.count { it.slot == i } >= exercises[i].sets) {
            if (slot == i) {
                val next = (1 until exercises.size).map { (i + it) % exercises.size }
                    .firstOrNull { candidate -> w.sets.count { it.slot == candidate } < exercises[candidate].sets }
                if (next != null) slot = next
            }
            pending = null
        }
    }
    val complete = exercises.indices.count { i -> w.sets.count { it.slot == i } >= exercises[i].sets }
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
    val lastLog = logs.lastOrNull()
    val alternatives = remember(p, w, current, history) { engine.alternatives(p, w, current, history) }
    var load by remember(w.id, current, rx) { mutableStateOf(lastLog?.load ?: rx?.load) }
    var amount by rememberSaveable(w.id, current, rx?.exercise?.id) { mutableStateOf(lastLog?.amount?.toString() ?: rx?.minimum?.toString() ?: "1") }
    var effort by rememberSaveable(w.id, current, rx?.exercise?.id) { mutableStateOf(lastLog?.effort?.toString() ?: "5") }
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
                if (rx != null && logs.size < rx.sets) {
                    Button(onClick = {
                        val a = amount.toIntOrNull(); val e = effort.toIntOrNull()
                        if (a == null || a !in 1..maxAmount || e == null || e !in 1..10) validation = "Enter an amount from 1 to $maxAmount and an effort from 1 to 10."
                        else { validation = null; if (logs.size + 1 >= rx.sets) pending = current; onSet(current, logs.size, load ?: rx.load, a, e) }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Log set ${logs.size + 1} of ${rx.sets}") }
                    TextButton(onClick = { finish = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Review and finish") }
                } else Button(onClick = { finish = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Review and finish") }
            }
        }
        Column(Modifier.fillMaxSize()) {
            if (!shortViewport) header()
            Column(Modifier.weight(1f).verticalScroll(bodyScroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (shortViewport) header()
                Text(w.plan.title, style = MaterialTheme.typography.headlineMedium)
                Text("$complete of ${exercises.size} movements complete")
                if (rx != null) {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val progress by animateFloatAsState(if (rx.sets > 0) (logs.size.toFloat() / rx.sets).coerceIn(0f, 1f) else 1f, tween(300), label = "Set progress")
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Text("MOVEMENT ${current + 1} OF ${exercises.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            AnimatedContent(targetState = rx.exercise.name, label = "Movement") { name -> Text(name, style = MaterialTheme.typography.titleLarge) }
                            ExerciseVisual(rx.exercise.id, rx.exercise.name, modifier = Modifier.fillMaxWidth(), compact = shortViewport)
                            Text(rx.exercise.directions)
                            Text("${logs.size} of ${rx.sets} sets logged · ${rx.minimum}–${rx.maximum} ${label(rx.exercise.targetUnit).lowercase()}")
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
                            if (logs.size < rx.sets) {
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
                                if (logs.isEmpty() && alternatives.isNotEmpty()) {
                                    TextButton(onClick = { showSwap = true }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Swap movement")
                                    }
                                }
                            } else {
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

    if (showSwap && rx != null) AlertDialog(onDismissRequest = { showSwap = false }, title = { Text("Swap movement") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            alternatives.forEach { alt ->
                val setLabel = if (alt.sets == 1) "1 set" else "${alt.sets} sets"
                Surface(
                    onClick = { showSwap = false; onSubstitute(current, alt.exercise.id) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(alt.exercise.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "$setLabel · ${alt.minimum}–${alt.maximum} ${label(alt.exercise.targetUnit).lowercase()} · ${loadLabel(alt.load, p.unit)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { showSwap = false }) { Text("Cancel") } })
    if (overview) AlertDialog(onDismissRequest = { overview = false }, title = { Text("Workout overview") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            exercises.forEachIndexed { i, item ->
                val loggedCount = w.sets.count { it.slot == i }
                val isDone = loggedCount >= item.sets
                val isCurrent = i == current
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
                                "$loggedCount/${item.sets} sets logged",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isDone) {
                            Text("Done", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { overview = false }) { Text("Close") } })
    if (finish) AlertDialog(onDismissRequest = { finish = false }, title = { Text("Finish workout?") }, text = { Text("$complete of ${exercises.size} movements complete. ${if (complete < exercises.size) "Some sets are unfinished." else "All movements are complete."}") }, confirmButton = { TextButton(onClick = { finish = false; onFinish() }) { Text("Finish workout") } }, dismissButton = { TextButton(onClick = { finish = false }) { Text("Keep training") } })
}

@Composable
private fun WorkoutStepper(title: String, value: String, onChange: (String) -> Unit, min: Int, max: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onChange(((value.toIntOrNull() ?: min).toLong() - 1).coerceIn(min.toLong(), max.toLong()).toString()) }, modifier = Modifier.height(56.dp)) { Text("-", modifier = Modifier.semantics { contentDescription = "Decrease $title" }) }
        OutlinedTextField(value, onChange, Modifier.weight(1f), label = { Text(title) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedButton(onClick = { onChange(((value.toIntOrNull() ?: min).toLong() + 1).coerceIn(min.toLong(), max.toLong()).toString()) }, modifier = Modifier.height(56.dp)) { Text("+", modifier = Modifier.semantics { contentDescription = "Increase $title" }) }
    }
}
