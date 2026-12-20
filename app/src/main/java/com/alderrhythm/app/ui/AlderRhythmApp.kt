package com.alderrhythm.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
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

internal fun label(v: Any): String = when (v) { AgeRange.UNDER_40 -> "Under 40"; AgeRange.AGE_40_49 -> "40–49"; AgeRange.AGE_50_59 -> "50–59"; AgeRange.AGE_60_69 -> "60–69"; AgeRange.AGE_70_PLUS -> "70+"; WeightUnit.LB -> "Pounds (lb)"; WeightUnit.KG -> "Kilograms (kg)"; else -> v.toString().lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() } }
internal fun loadLabel(l: Load, u: WeightUnit): String = listOfNotNull(label(l.kind), l.grams?.let { "${"%.2f".format(u.fromGrams(it)).trimEnd('0').trimEnd('.')} ${u.suffix}" }, l.band?.let(::label), l.machine?.let(::label), if (l.pieces > 1) "× ${l.pieces}" else null).joinToString(" · ")

@Composable
fun AlderRhythmApp(repository: FitnessRepository, engine: PlanEngine, timer: RestTimer) {
    val snapshot by repository.state.collectAsState(initial = null)
    val state = snapshot ?: return
    var route by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableIntStateOf(0) }
    val checkInSaver = listSaver<CheckIn, Int>(save = { listOf(it.sleep.ordinal, it.lowEnergy.ordinal, it.hotFlashes.ordinal, it.jointPain.ordinal) }, restore = { CheckIn(Severity.entries[it[0]], Severity.entries[it[1]], Severity.entries[it[2]], Severity.entries[it[3]]) })
    var pendingCheckIn by rememberSaveable(stateSaver = checkInSaver) { mutableStateOf(CheckIn()) }
    BackHandler(enabled = route != Routes.PLAN && state.profile != null) { route = Routes.PLAN }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    fun run(block: suspend () -> Unit) { scope.launch { try { block() } catch (e: Exception) { error = e.message ?: "Something went wrong." } } }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) run { val data = repository.exportBackup(); withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(data) } ?: throw IllegalStateException("Unable to open backup") } } }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) run { val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { val buffer = CharArray(8192); val data = StringBuilder(); while (true) { val n = it.read(buffer); if (n < 0) break; require(data.length + n <= MAX_BACKUP_CHARS) { "Backup is too large" }; data.append(buffer, 0, n) }; data.toString() } ?: throw IllegalStateException("Unable to open backup") }; val count = repository.importBackup(text); error = "Imported $count workouts." } }
    LaunchedEffect(state.profile) { if (route.isEmpty() || (route == Routes.ONBOARDING && state.profile != null)) route = if (state.profile == null) Routes.ONBOARDING else Routes.PLAN }
    AlderTheme {
        val scroll = rememberScrollState()
        LaunchedEffect(route) { scroll.scrollTo(0) }
        Scaffold(modifier = Modifier.background(MaterialTheme.colorScheme.background).safeDrawingPadding(), bottomBar = { if (state.profile != null) NavigationBar { listOf(Routes.PLAN to "Plan", Routes.HISTORY to "History", Routes.PROFILE to "Profile").forEach { (r, t) -> NavigationBarItem(selected = route == r, onClick = { route = r }, icon = { Text(when (r) { Routes.PLAN -> "▦"; Routes.HISTORY -> "↗"; else -> "●" }, modifier = Modifier.clearAndSetSemantics { }) }, label = { Text(t) }) } } }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().verticalScroll(scroll).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("ALDER RHYTHM", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                when {
                    route == Routes.ONBOARDING || route == Routes.PROFILE -> ProfileScreen(state.profile ?: Profile(), state.restSeconds, state.draft != null, onSave = { p, seconds -> run { repository.saveProfile(p); repository.setRestSeconds(seconds); route = Routes.PLAN } }, onExport = { export.launch("alder-rhythm-backup.json") }, onImport = { import.launch(arrayOf("application/json", "text/*")) })
                    route == Routes.PLAN -> state.profile?.let { p ->
                        Text("Your rhythm", style = MaterialTheme.typography.headlineLarge)
                        Text("Strength that meets you where you are.")
                        state.draft?.let { Button(onClick = { route = Routes.WORKOUT }, modifier = Modifier.fillMaxWidth()) { Text("Resume workout") } }
                        val plan = engine.weekly(p, state.history)
                        plan.notices.forEach { Text(it) }
                        plan.days.forEach { s -> ElevatedCard(modifier = Modifier.fillMaxWidth(), onClick = { day = s.dayIndex; route = Routes.checkIn(day) }) { Column(Modifier.padding(18.dp)) { Text(s.title, style = MaterialTheme.typography.titleLarge); Text("${s.minutes} minutes · ${s.exercises.size} movements"); Text("Check in and preview →") } } }
                    }
                    route.startsWith("check-in/") -> state.profile?.let { p -> CheckInScreen { c -> val preview = engine.session(p, day, c, state.history); if (preview == null) error = "Consider resting today and seeking clinical advice if symptoms persist." else { pendingCheckIn = c; route = "preview" } } }
                    route == "preview" -> { state.profile?.let { engine.session(it, day, pendingCheckIn, state.history) }?.let { p -> Text(p.title, style = MaterialTheme.typography.headlineMedium); Text(if (p.lighter) "A lighter session for today" else "Your session today"); p.exercises.forEach { Text("${it.exercise.name} · ${it.sets} ${if (it.sets == 1) "set" else "sets"} · ${it.minimum}–${it.maximum} ${label(it.exercise.targetUnit).lowercase()}") }; Button(onClick = { run { repository.startWorkout(day, pendingCheckIn); route = Routes.WORKOUT } }, modifier = Modifier.fillMaxWidth()) { Text("Start workout") } } }
                    route == Routes.WORKOUT -> state.draft?.let { w -> WorkoutScreen(w, state.profile ?: Profile(), state.restSeconds, timer, engine, state.history, onSet = { slot, count, load, amount, effort -> run { repository.recordSet(w.id, slot, w.plan.exercises[slot].exercise.id, count, load, amount, effort) } }, onSubstitute = { slot, id -> run { repository.substitute(w.id, slot, id) } }, onFinish = { run { repository.finishWorkout(w.id); timer.cancel(); route = Routes.HISTORY } }) } ?: Text("No active workout.")
                    route == Routes.HISTORY -> HistoryScreen(state.history, state.profile?.unit ?: WeightUnit.LB)
                }
            }
        }
        error?.let { AlertDialog(onDismissRequest = { error = null }, title = { Text("Alder Rhythm") }, text = { Text(it) }, confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } }) }
    }
}

@Composable
internal fun <T> Choices(title: String, values: List<T>, selected: T, unit: WeightUnit = WeightUnit.LB, onSelect: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    values.forEach { value ->
        Row(
            Modifier.fillMaxWidth().selectable(selected = selected == value, role = Role.RadioButton, onClick = { onSelect(value) }).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (value is Load) loadLabel(value, unit) else label(value as Any), Modifier.weight(1f))
            RadioButton(selected = selected == value, onClick = null)
        }
    }
}

@Composable
internal fun Toggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
