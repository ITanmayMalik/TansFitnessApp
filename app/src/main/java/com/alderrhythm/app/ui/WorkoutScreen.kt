package com.alderrhythm.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.Routes
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.domain.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
internal fun WorkoutScreen(
    w: Workout, p: Profile, rest: Int, timer: RestTimer, engine: PlanEngine,
    history: List<Workout>, onSet: (Int, Int, Load, Int, Int) -> Unit,
    onSubstitute: (Int, String) -> Unit, onFinish: () -> Unit,
) {
    val deadline by timer.deadlineElapsedMs.collectAsState()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(deadline) {
        while (deadline != null) { now = SystemClock.elapsedRealtime(); delay(1000) }
    }
    Text(w.plan.title, style = MaterialTheme.typography.headlineLarge)
    Text("Move at a comfortable pace. You can pause whenever you need to.")
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Rest timer", style = MaterialTheme.typography.titleMedium)
            Text(deadline?.let { "${((it - now).coerceAtLeast(0) + 999) / 1000} seconds remaining" } ?: "$rest seconds")
            if (deadline == null) OutlinedButton(onClick = { timer.start(rest) }) { Text("Start rest timer") }
            else TextButton(onClick = { timer.cancel() }) { Text("Cancel timer") }
        }
    }
    w.plan.exercises.forEachIndexed { slot, rx ->
        val logs = w.sets.filter { it.slot == slot }
        var load by remember(w.id, slot, rx) { mutableStateOf(rx.load) }
        var amount by remember(w.id, slot, rx.exercise.id) { mutableStateOf(rx.minimum.toString()) }
        var effort by remember(w.id, slot, rx.exercise.id) { mutableStateOf("5") }
        var showLoads by remember(w.id, slot) { mutableStateOf(false) }
        var validation by remember(w.id, slot) { mutableStateOf<String?>(null) }
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("MOVEMENT ${slot + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(rx.exercise.name, style = MaterialTheme.typography.titleLarge)
                Text(rx.exercise.directions)
                Text("${logs.size} of ${rx.sets} sets logged · ${rx.minimum}–${rx.maximum} ${label(rx.exercise.targetUnit).lowercase()}")
                rx.tempo?.let { Text("Tempo: $it", style = MaterialTheme.typography.bodyMedium) }
                Text("Load: ${loadLabel(load, p.unit)}")
                if (rx.loadOptions.size > 1) {
                    TextButton(onClick = { showLoads = !showLoads }) { Text(if (showLoads) "Close load choices" else "Change load") }
                    if (showLoads) Choices("Available loads", rx.loadOptions, load, p.unit) { load = it; showLoads = false }
                }
                OutlinedTextField(amount, { amount = it }, modifier = Modifier.fillMaxWidth(), label = { Text(label(rx.exercise.targetUnit)) }, singleLine = true)
                OutlinedTextField(effort, { effort = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Effort 1–10") }, singleLine = true)
                validation?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (logs.size < rx.sets) Button(onClick = {
                    val a = amount.toIntOrNull()
                    val e = effort.toIntOrNull()
                    if (a == null || a <= 0 || e == null || e !in 1..10) {
                        validation = "Enter a positive amount and an effort from 1 to 10."
                    } else {
                        validation = null
                        onSet(slot, logs.size, load, a, e)
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Log set") }
                if (logs.isEmpty()) engine.alternatives(p, w, slot, history).forEach { alt ->
                    TextButton(onClick = { onSubstitute(slot, alt.exercise.id) }) { Text("Swap for ${alt.exercise.name}") }
                }
            }
        }
    }
    Button(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("Finish workout") }
}
