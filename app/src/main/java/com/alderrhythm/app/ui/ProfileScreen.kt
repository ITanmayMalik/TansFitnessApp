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

@Composable internal fun ProfileScreen(initial: Profile, initialRest: Int, active: Boolean, onSave: (Profile, Int) -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    var machineErrors by remember { mutableStateOf(emptySet<Machine>()) }; var inventoryError by remember { mutableStateOf<String?>(null) }; var p by remember(initial) { mutableStateOf(initial) }; var rest by remember { mutableStateOf(initialRest.toString()) }
    Text("Your profile", style = MaterialTheme.typography.headlineLarge)
    Text("Alder Rhythm offers general fitness guidance. Check with your clinician before starting or changing your routine.")
    if (active) Text("Changes to your training profile or equipment close this workout and keep your logged sets.")
    Choices("Menopause stage", MenopauseStage.entries, p.stage) { p = p.copy(stage = it) }; Choices("Age range", AgeRange.entries, p.age) { p = p.copy(age = it) }; Choices("Experience", Experience.entries, p.experience) { p = p.copy(experience = it) }; Choices("Days per week", listOf(2, 3), p.daysPerWeek) { p = p.copy(daysPerWeek = it) }; Choices("Minutes per session", listOf(20, 25, 30, 40, 45), p.minutesPerSession) { p = p.copy(minutesPerSession = it) }; Choices("Weight unit", WeightUnit.entries, p.unit) { p = p.copy(unit = it) }
    var h = p.health
    Toggle("Osteoporosis or osteopenia", h.boneDensityConcern) { p = p.copy(health = h.copy(boneDensityConcern = it, boneImpactCleared = if (it) h.boneImpactCleared else false)) }; if (h.boneDensityConcern) Toggle("Clinician cleared impact exercise", h.boneImpactCleared) { p = p.copy(health = h.copy(boneImpactCleared = it)) }
    Toggle("Pelvic floor or prolapse symptoms", h.pelvicFloorSymptoms) { p = p.copy(health = h.copy(pelvicFloorSymptoms = it)) }; Toggle("Heart or blood pressure concerns", h.cardiovascularConcern) { p = p.copy(health = h.copy(cardiovascularConcern = it, cardiovascularCleared = if (it) h.cardiovascularCleared else false)) }; if (h.cardiovascularConcern) Toggle("Clinician cleared exercise", h.cardiovascularCleared) { p = p.copy(health = h.copy(cardiovascularCleared = it)) }
    Text("Painful joints", style = MaterialTheme.typography.titleMedium); Joint.entries.forEach { j -> Toggle(label(j), j in h.painfulJoints) { p = p.copy(health = h.copy(painfulJoints = if (it) h.painfulJoints + j else h.painfulJoints - j)) } }
    Text("Equipment", style = MaterialTheme.typography.titleLarge); Text("Leave empty for bodyweight training. Enter weights in ${p.unit.suffix} as weight:quantity, separated by commas.")
    var db by remember { mutableStateOf(initial.equipment.dumbbells.joinToString { "${initial.unit.fromGrams(it.grams)}:${it.quantity}" }) }; var kb by remember { mutableStateOf(initial.equipment.kettlebells.joinToString { "${initial.unit.fromGrams(it.grams)}:${it.quantity}" }) }; var plates by remember { mutableStateOf(initial.equipment.plates.joinToString { "${initial.unit.fromGrams(it.grams)}:${it.quantity}" }) }; var bar by remember { mutableStateOf(initial.equipment.barbellGrams?.let { initial.unit.fromGrams(it).toString() } ?: "") }
    var inventoryUnit by remember { mutableStateOf(initial.unit) }
    LaunchedEffect(p.unit) {
        if (inventoryUnit != p.unit) {
            fun convert(s: String): String = s.split(',').joinToString(",") { entry ->
                val parts = entry.trim().split(':')
                val weight = parts.firstOrNull()?.toDoubleOrNull()
                if (weight == null) entry else "${p.unit.fromGrams(inventoryUnit.toGrams(weight))}:${parts.getOrNull(1) ?: ""}"
            }
            db = convert(db); kb = convert(kb); plates = convert(plates)
            bar = bar.toDoubleOrNull()?.let { p.unit.fromGrams(inventoryUnit.toGrams(it)).toString() } ?: bar
            inventoryUnit = p.unit
        }
    }
    OutlinedTextField(db, { db = it }, label = { Text("Dumbbells: weight:count") }); OutlinedTextField(kb, { kb = it }, label = { Text("Kettlebells: weight:count") }); OutlinedTextField(bar, { bar = it }, label = { Text("Barbell weight") }); OutlinedTextField(plates, { plates = it }, label = { Text("Plates: weight:count") })
    var e = p.equipment; Toggle("Bench", e.bench) { p = p.copy(equipment = e.copy(bench = it)) }; BandStrength.entries.forEach { b -> Toggle("${label(b)} band", b in e.bands) { p = p.copy(equipment = e.copy(bands = if (it) e.bands + b else e.bands - b)) } }; Machine.entries.forEach { m -> Toggle(label(m), m in e.machines) { p = p.copy(equipment = e.copy(machines = if (it) e.machines + m else e.machines - m)) }; if (m in e.machines) { var loads by remember(m, p.unit) { mutableStateOf(e.machineLoads[m]?.joinToString { p.unit.fromGrams(it).toString() } ?: "") }; OutlinedTextField(loads, { loads = it; val valid = it.isBlank() || it.split(',').all { x -> (x.trim().toDoubleOrNull() ?: 0.0) > 0 }; machineErrors = if (valid) machineErrors - m else machineErrors + m; if (valid) p = p.copy(equipment = p.equipment.copy(machineLoads = p.equipment.machineLoads + (m to it.split(',').mapNotNull { x -> x.trim().toDoubleOrNull()?.let(p.unit::toGrams) }.toSet()))) }, isError = m in machineErrors, supportingText = { if (m in machineErrors) Text("Enter positive loads separated by commas.") }, label = { Text("Available loads (${p.unit.suffix})") }) } }
    OutlinedTextField(rest, { rest = it }, label = { Text("Rest timer seconds") })
    inventoryError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(onClick = {
        val stockValid = listOf(db, kb, plates).all { field ->
            field.isBlank() || field.split(',').all { entry ->
                val parts = entry.trim().split(':')
                parts.size == 2 && (parts[0].toDoubleOrNull() ?: 0.0) > 0 && (parts[1].toIntOrNull() ?: 0) > 0
            }
        }
        if (!stockValid || machineErrors.isNotEmpty() || (bar.isNotBlank() && (bar.toDoubleOrNull() ?: 0.0) <= 0)) {
            inventoryError = "Enter positive weights and counts, such as 10:2."
        } else {
            inventoryError = null
            onSave(p.copy(equipment = p.equipment.copy(
                dumbbells = parseStock(db, p.unit), kettlebells = parseStock(kb, p.unit),
                plates = parseStock(plates, p.unit), barbellGrams = bar.toDoubleOrNull()?.let(p.unit::toGrams),
            )), rest.toIntOrNull()?.coerceIn(15, 120) ?: 60)
        }
    }, modifier = Modifier.fillMaxWidth()) { Text("Save profile") }
    Text("Backups contain readable health data. Store them somewhere private. Import merges workouts and may add an imported partial workout to history."); OutlinedButton(onClick = onExport) { Text("Export backup") }; OutlinedButton(onClick = onImport) { Text("Import backup") }
}




private fun parseStock(value: String, unit: WeightUnit): List<WeightStock> =
    value.split(',').mapNotNull { entry ->
        val parts = entry.trim().split(':')
        val weight = parts.getOrNull(0)?.toDoubleOrNull()
        val count = parts.getOrNull(1)?.toIntOrNull()
        if (weight != null && weight > 0 && count != null && count > 0) WeightStock(unit.toGrams(weight), count) else null
    }
