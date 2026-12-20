@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import kotlinx.serialization.json.Json
import java.util.Locale

private enum class ProfileSection(val title: String) { ROUTINE("Routine"), HEALTH("Health"), EQUIPMENT("Equipment") }

private val profileSaver = Saver<Profile, String>(
    save = { Json.encodeToString(it) },
    restore = { Json.decodeFromString<Profile>(it) },
)

@Composable
internal fun ProfileScreen(
    initial: Profile,
    initialRest: Int,
    initialReducedMotion: Boolean = false,
    active: Boolean,
    onSave: (Profile, Int) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    onExport: () -> Unit,
    onImport: () -> Unit,
    onboarding: Boolean,
    busy: Boolean,
) {
    var showGuidance by remember { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf(ProfileSection.ROUTINE) }
    var profile by rememberSaveable(initial, stateSaver = profileSaver) { mutableStateOf(initial) }
    var rest by rememberSaveable(initialRest) { mutableStateOf(initialRest.toString()) }
    var dumbbells by rememberSaveable(initial) { mutableStateOf(stockText(initial.equipment.dumbbells, initial.unit)) }
    var kettlebells by rememberSaveable(initial) { mutableStateOf(stockText(initial.equipment.kettlebells, initial.unit)) }
    var plates by rememberSaveable(initial) { mutableStateOf(stockText(initial.equipment.plates, initial.unit)) }
    var bar by rememberSaveable(initial) { mutableStateOf(initial.equipment.barbellGrams?.let { inputWeight(it, initial.unit) }.orEmpty()) }
    var machineText by rememberSaveable(initial) {
        mutableStateOf(ArrayList(Machine.entries.map { machine ->
            initial.equipment.machineLoads[machine].orEmpty().sorted().joinToString { inputWeight(it, initial.unit) }
        }))
    }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun changeUnit(unit: WeightUnit) {
        val from = profile.unit
        if (from == unit) return
        dumbbells = convertWeights(dumbbells, from, unit, counted = true)
        kettlebells = convertWeights(kettlebells, from, unit, counted = true)
        plates = convertWeights(plates, from, unit, counted = true)
        bar = convertWeights(bar, from, unit)
        machineText = ArrayList(machineText.map { convertWeights(it, from, unit) })
        profile = profile.copy(unit = unit)
    }

    val hasChanges = !onboarding && (
        profile != initial ||
            rest != initialRest.toString() ||
            dumbbells != stockText(initial.equipment.dumbbells, initial.unit) ||
            kettlebells != stockText(initial.equipment.kettlebells, initial.unit) ||
            plates != stockText(initial.equipment.plates, initial.unit) ||
            bar != initial.equipment.barbellGrams?.let { inputWeight(it, initial.unit) }.orEmpty()
        )

    fun save() {
        val parsedRest = rest.toIntOrNull()
        if (parsedRest == null || parsedRest !in 15..120) {
            section = ProfileSection.ROUTINE
            error = "Choose a rest time from 15 to 120 seconds."
            return
        }
        val unit = profile.unit
        val updatedEquipment = runCatching {
            val machineLoads = profile.equipment.machineLoads.toMutableMap()
            for (machine in profile.equipment.machines) {
                if (machine == Machine.STATIONARY_BIKE) continue
                val entered = machineText[machine.ordinal]
                val entries = entered.split(',').map(String::trim).filter(String::isNotEmpty)
                if (entries.isNotEmpty()) {
                    machineLoads[machine] = entries.map { parseWeight(it, unit) }.toSet()
                } else if (machineLoads[machine]?.isNotEmpty() == true) {
                    machineLoads.remove(machine)
                }
            }
            profile.equipment.copy(
                dumbbells = parseStock(dumbbells, unit),
                kettlebells = parseStock(kettlebells, unit),
                barbellGrams = bar.takeIf(String::isNotBlank)?.let { parseWeight(it, unit) },
                plates = parseStock(plates, unit),
                machineLoads = machineLoads,
            )
        }.getOrElse {
            section = ProfileSection.EQUIPMENT
            error = "Check your weights and counts. Use positive numbers, such as 5:2 for two 5 ${unit.suffix} weights."
            return
        }

        error = null
        onSave(profile.copy(equipment = updatedEquipment), parsedRest)
    }

    val header: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = 22.dp).padding(top = 20.dp, bottom = 12.dp)) {
            Text(if (onboarding) "Make it yours" else "Your profile", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(5.dp))
            Text(
                if (onboarding) "Set up your routine, health needs and equipment." else "Manage the details that shape your training.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            PrimaryTabRow(selectedTabIndex = section.ordinal, containerColor = MaterialTheme.colorScheme.background) {
                ProfileSection.entries.forEach { item ->
                    Tab(selected = item == section, onClick = { section = item; error = null }, text = { Text(item.title) })
                }
            }
        }
    }
    val fields: @Composable ColumnScope.() -> Unit = {
                    if (active) ProfileNotice("Changes to training or equipment close the active workout and keep its sets.")
                    when (section) {
                        ProfileSection.ROUTINE -> {
                            MenuChoices("Menopause stage", MenopauseStage.entries, profile.stage) { profile = profile.copy(stage = it) }
                            MenuChoices("Age range", AgeRange.entries, profile.age) { profile = profile.copy(age = it) }
                            MenuChoices("Training experience", Experience.entries, profile.experience) { profile = profile.copy(experience = it) }
                            ProfileChips("Days per week", listOf(2, 3), profile.daysPerWeek) { profile = profile.copy(daysPerWeek = it) }
                            ProfileChips("Minutes per session", (listOf(20, 25, 30, 40, 45) + profile.minutesPerSession).distinct().sorted(), profile.minutesPerSession) {
                                profile = profile.copy(minutesPerSession = it)
                            }
                            ProfileChips("Weight unit", WeightUnit.entries, profile.unit, ::changeUnit)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Rest timer presets", style = MaterialTheme.typography.titleMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(30, 45, 60, 90, 120).forEach { seconds ->
                                        FilterChip(
                                            selected = rest.toIntOrNull() == seconds,
                                            onClick = { rest = seconds.toString(); error = null },
                                            label = { Text("${seconds}s") },
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                rest, { rest = it }, Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("Rest timer seconds") },
                                supportingText = { Text("15–120 seconds") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            HorizontalDivider()
                            Toggle("Reduced motion for coach", initialReducedMotion, onReducedMotionChange)
                            Text(
                                "Step-by-step coach poses instead of continuous animation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ProfileNotice("SteadyRise offers general fitness guidance. Check with your clinician before starting or changing your routine.")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showGuidance = true }) { Text("Research & guidance") }
                                OutlinedButton(onClick = onOpenOnboarding) { Text("Open guided setup") }
                            }
                            BackupActions(onExport, onImport, busy)
                        }
                        ProfileSection.HEALTH -> {
                            val health = profile.health
                            Text("Health considerations", style = MaterialTheme.typography.headlineMedium)
                            Toggle("Osteoporosis or osteopenia", health.boneDensityConcern) {
                                profile = profile.copy(health = health.copy(boneDensityConcern = it, boneImpactCleared = it && health.boneImpactCleared))
                            }
                            if (health.boneDensityConcern) Toggle("Clinician cleared impact exercise", health.boneImpactCleared) {
                                profile = profile.copy(health = health.copy(boneImpactCleared = it))
                            }
                            Toggle("Pelvic floor or prolapse symptoms", health.pelvicFloorSymptoms) {
                                profile = profile.copy(health = health.copy(pelvicFloorSymptoms = it))
                            }
                            Toggle("Heart or blood pressure concerns", health.cardiovascularConcern) {
                                profile = profile.copy(health = health.copy(cardiovascularConcern = it, cardiovascularCleared = it && health.cardiovascularCleared))
                            }
                            if (health.cardiovascularConcern) Toggle("Clinician cleared exercise", health.cardiovascularCleared) {
                                profile = profile.copy(health = health.copy(cardiovascularCleared = it))
                            }
                            HorizontalDivider()
                            Text("Painful joints", style = MaterialTheme.typography.titleLarge)
                            Joint.entries.forEach { joint ->
                                Toggle(label(joint), joint in health.painfulJoints) {
                                    val joints = if (it) health.painfulJoints + joint else health.painfulJoints - joint
                                    profile = profile.copy(health = health.copy(painfulJoints = joints))
                                }
                            }
                        }
                        ProfileSection.EQUIPMENT -> {
                            val equipment = profile.equipment
                            val unit = profile.unit.suffix
                            Text("Your equipment", style = MaterialTheme.typography.headlineMedium)
                            Text("Leave equipment blank for bodyweight sessions. For weights with quantities, enter 5:2 for two 5 $unit weights. Separate sizes with commas.")
                            EquipmentField("Dumbbells ($unit)", dumbbells, "5:2, 10:2", profile.unit, counted = true) { dumbbells = it }
                            val dumbbellPresets = if (profile.unit == WeightUnit.LB) listOf("3:2", "5:2", "8:2", "10:2", "12:2", "15:2")
                            else listOf("2:2", "3:2", "5:2", "8:2", "10:2")
                            QuickStockChips("Quick-add dumbbell pairs", dumbbellPresets, dumbbells, profile.unit) { dumbbells = it }
                            EquipmentField("Kettlebells ($unit)", kettlebells, "8:1, 12:1", profile.unit, counted = true) { kettlebells = it }
                            val kettlebellPresets = if (profile.unit == WeightUnit.LB) listOf("10:1", "15:1", "20:1")
                            else listOf("4:1", "8:1", "12:1")
                            QuickStockChips("Quick-add kettlebells", kettlebellPresets, kettlebells, profile.unit) { kettlebells = it }
                            EquipmentField("Barbell weight ($unit)", bar, "20", profile.unit, counted = false) { bar = it }
                            EquipmentField("Plates ($unit)", plates, "2.5:2, 5:2", profile.unit, counted = true) { plates = it }
                            Toggle("Bench", equipment.bench) { profile = profile.copy(equipment = equipment.copy(bench = it)) }
                            HorizontalDivider()
                            Text("Bands", style = MaterialTheme.typography.titleLarge)
                            BandStrength.entries.forEach { band ->
                                Toggle(label(band), band in equipment.bands) {
                                    val bands = if (it) equipment.bands + band else equipment.bands - band
                                    profile = profile.copy(equipment = equipment.copy(bands = bands))
                                }
                            }
                            Text("Home cardio", style = MaterialTheme.typography.titleLarge)
                            listOf(Machine.STATIONARY_BIKE).forEach { machine ->
                                Toggle(label(machine), machine in equipment.machines) {
                                    val machines = if (it) equipment.machines + machine else equipment.machines - machine
                                    profile = profile.copy(equipment = equipment.copy(machines = machines))
                                }
                            }
                        }
                    }
    }
    val footer: @Composable () -> Unit = {
        Surface(tonalElevation = 2.dp) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                if (error == null && hasChanges) {
                    Text(
                        "Unsaved changes",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val advancing = onboarding && section != ProfileSection.EQUIPMENT
                Button(
                    onClick = {
                        if (advancing) section = ProfileSection.entries[section.ordinal + 1] else save()
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Text(when {
                        busy -> "Saving…"
                        advancing -> "Continue to ${ProfileSection.entries[section.ordinal + 1].title.lowercase()}"
                        onboarding -> "Build my plan"
                        else -> "Save profile"
                    })
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 420.dp
        Column(Modifier.fillMaxSize()) {
            if (!compact) header()
            key(section) {
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                    if (compact) header()
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        content = fields,
                    )
                    if (compact) footer()
                }
            }
            if (!compact) footer()
        }
    }
    if (showGuidance) GuidanceSourcesDialog { showGuidance = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T : Any> MenuChoices(title: String, choices: List<T>, selected: T, onClick: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            label(selected), {}, readOnly = true, singleLine = true,
            label = { Text(title) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(label(choice)) }, onClick = { onClick(choice); expanded = false })
            }
        }
    }
}

@Composable
private fun <T : Any> ProfileChips(title: String, choices: List<T>, selected: T, onClick: (T) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { item ->
                FilterChip(selected == item, { onClick(item) }, label = { Text(label(item)) })
            }
        }
    }
}

@Composable
private fun ProfileNotice(message: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        Text(message, Modifier.fillMaxWidth().padding(14.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun BackupActions(onExport: () -> Unit, onImport: () -> Unit, busy: Boolean) {
    Text("Backups", style = MaterialTheme.typography.titleLarge)
    Text("Backup files contain readable health data. Import merges your workout history.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        OutlinedButton(onClick = onImport, enabled = !busy) { Text("Import backup") }
        OutlinedButton(onClick = onExport, enabled = !busy) { Text("Export backup") }
    }
}

@Composable
private fun EquipmentField(
    title: String,
    value: String,
    example: String,
    unit: WeightUnit,
    counted: Boolean,
    onChange: (String) -> Unit,
) {
    val feedback = if (!counted || value.isBlank()) null else {
        runCatching { parseStock(value, unit) }.fold(
            onSuccess = { stock ->
                stock.joinToString(", ") { "${it.quantity} × ${inputWeight(it.grams, unit)} ${unit.suffix}" } to false
            },
            onFailure = {
                "Use weight:count, such as 5:2 for two 5 ${unit.suffix} weights" to true
            },
        )
    }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(title) },
        placeholder = { Text(example) },
        isError = feedback?.second == true,
        supportingText = feedback?.let { (text, _) -> { Text(text) } },
    )
}

@Composable
private fun QuickStockChips(
    title: String,
    presets: List<String>,
    currentValue: String,
    unit: WeightUnit,
    onChange: (String) -> Unit,
) {
    val existingTokens = currentValue.split(',').map(String::trim).filter(String::isNotEmpty)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.forEach { preset ->
                val selected = preset in existingTokens
                val parts = preset.split(':')
                val labelText = "${parts[0]} ${unit.suffix} ×${parts[1]}"
                FilterChip(
                    selected = selected,
                    onClick = {
                        val updated = if (selected) existingTokens - preset else existingTokens + preset
                        onChange(updated.joinToString(", "))
                    },
                    label = { Text(labelText) },
                )
            }
        }
    }
}

internal fun inputWeight(grams: Int, unit: WeightUnit): String =
    String.format(Locale.ROOT, "%.3f", unit.fromGrams(grams)).trimEnd('0').trimEnd('.')

internal fun stockText(stock: List<WeightStock>, unit: WeightUnit): String =
    stock.joinToString { "${inputWeight(it.grams, unit)}:${it.quantity}" }

internal fun convertWeights(value: String, from: WeightUnit, to: WeightUnit, counted: Boolean = false): String =
    value.split(',').map(String::trim).filter(String::isNotEmpty).joinToString(", ") { entry ->
        val parts = entry.split(':')
        val weight = runCatching { parseWeight(parts.first(), from) }.getOrNull()
        if (weight == null || (counted && parts.size != 2)) entry
        else {
            val converted = inputWeight(weight, to)
            if (counted) "$converted:${parts[1].trim()}" else converted
        }
    }

internal fun parseWeight(text: String, unit: WeightUnit): Int {
    val weight = requireNotNull(text.trim().toDoubleOrNull())
    require(weight.isFinite() && weight > 0 && weight * unit.gramsPerUnit <= 500_000.5)
    return unit.toGrams(weight).also { require(it in 1..500_000) }
}

internal fun parseStock(value: String, unit: WeightUnit): List<WeightStock> {
    if (value.isBlank()) return emptyList()
    return value.split(',').map(String::trim).filter(String::isNotEmpty).map { entry ->
        val parts = entry.split(':')
        require(parts.size == 2)
        val quantity = requireNotNull(parts[1].trim().toIntOrNull())
        require(quantity > 0)
        WeightStock(parseWeight(parts[0], unit), quantity)
    }
}
