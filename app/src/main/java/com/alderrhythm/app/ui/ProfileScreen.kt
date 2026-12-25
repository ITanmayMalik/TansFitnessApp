package com.alderrhythm.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.i18n.LanguageChoice
import com.alderrhythm.app.engine.difficultyPreset
import com.alderrhythm.app.engine.suggestedLevel
import kotlinx.coroutines.launch

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.R
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.WeekSchedule
import com.alderrhythm.app.engine.level
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileScreen(
    initial: Profile,
    initialRest: Int,
    initialReducedMotion: Boolean,
    pointsSummary: PointsSummary,
    unlockedBadges: Int,
    totalBadges: Int,
    stepGoal: Int,
    followersEnabled: Boolean,
    active: Boolean,
    onSave: (Profile, Int) -> Unit,
    onStepGoalChange: (Int) -> Unit,
    onFollowersEnabledChange: (Boolean) -> Unit,
    onDifficultyChanged: (Int) -> Unit,
    onScheduleChange: (Int, Set<Int>) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    onOpenOnboarding: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onboarding: Boolean,
    busy: Boolean,
) {
    val context = LocalContext.current

    val strengthSetup = rememberStrengthSetup(initial)
    var stage by rememberSaveable(initial.stage) { mutableStateOf(initial.stage) }
    var experience by rememberSaveable(initial.experience) { mutableStateOf(initial.experience) }
    var unit by rememberSaveable(initial.unit) { mutableStateOf(initial.unit) }
    var days by rememberSaveable(initial.daysPerWeek) { mutableIntStateOf(initial.daysPerWeek.coerceIn(1, WeekSchedule.MAX_SESSIONS)) }
    var trainDays by rememberSaveable(initial.daysPerWeek, initial.trainingDays) { mutableStateOf(WeekSchedule.effectiveDays(initial).toList()) }
    var difficulty by rememberSaveable(initial.difficulty, initial.experience) { mutableIntStateOf(initial.level()) }
    var workoutStyle by rememberSaveable(initial.workoutStyle) { mutableStateOf(initial.workoutStyle) }
    var equipmentPreference by rememberSaveable(initial.equipmentPreference) { mutableStateOf(initial.equipmentPreference) }
    var minutes by rememberSaveable(initial.minutesPerSession) { mutableIntStateOf(initial.minutesPerSession.coerceIn(5, 120)) }
    var customMinText by rememberSaveable(initial.minutesPerSession) { mutableStateOf(initial.minutesPerSession.toString()) }
    var rest by rememberSaveable(initialRest) { mutableIntStateOf(initialRest.coerceIn(15, 120)) }
    var stepGoalDraft by rememberSaveable(stepGoal) { mutableIntStateOf(stepGoal) }

    var bone by rememberSaveable(initial.health) { mutableStateOf(initial.health.boneDensityConcern) }
    var boneCleared by rememberSaveable(initial.health) { mutableStateOf(initial.health.boneImpactCleared) }
    var pelvic by rememberSaveable(initial.health) { mutableStateOf(initial.health.pelvicFloorSymptoms) }
    var cardio by rememberSaveable(initial.health) { mutableStateOf(initial.health.cardiovascularConcern) }
    var cardioCleared by rememberSaveable(initial.health) { mutableStateOf(initial.health.cardiovascularCleared) }
    var joints by rememberSaveable(initial.health) { mutableStateOf(initial.health.painfulJoints.toList()) }

    var dumbbells by remember(initial.equipment.dumbbells) { mutableStateOf(initial.equipment.dumbbells) }
    var kettlebells by remember(initial.equipment.kettlebells) { mutableStateOf(initial.equipment.kettlebells) }
    var bands by rememberSaveable(initial.equipment.bands) { mutableStateOf(initial.equipment.bands.toList()) }
    var bench by rememberSaveable(initial.equipment.bench) { mutableStateOf(initial.equipment.bench) }
    var hasBarbell by rememberSaveable(initial.equipment.barbellGrams) { mutableStateOf(initial.equipment.barbellGrams != null) }
    var bike by rememberSaveable(initial.equipment.machines) { mutableStateOf(Machine.STATIONARY_BIKE in initial.equipment.machines) }

    var newWeightText by rememberSaveable { mutableStateOf("") }
    var newQtyText by rememberSaveable { mutableStateOf("2") }
    var addAsKb by rememberSaveable { mutableStateOf(false) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    var name by rememberSaveable(initial.personal.name) { mutableStateOf(initial.personal.name) }
    var years by rememberSaveable(initial.personal.ageYears) { mutableStateOf(initial.personal.ageYears?.toString().orEmpty()) }
    var height by rememberSaveable(initial.personal.heightCm) { mutableStateOf(initial.personal.heightCm?.toString().orEmpty()) }
    var bodyWeightText by rememberSaveable(initial.personal.bodyWeightGrams) {
        mutableStateOf(initial.personal.bodyWeightGrams?.let { inputWeight(it, initial.unit) }.orEmpty())
    }
    var gender by rememberSaveable(initial.personal.gender) { mutableStateOf(initial.personal.gender) }
    var photo by remember(initial.personal.photoJpegBase64) { mutableStateOf(initial.personal.photoJpegBase64) }
    var readingPhoto by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            readingPhoto = true
            val loaded = importProfilePhoto(context, uri)
            if (loaded != null) photo = loaded else error = "The profile picture could not be opened."
            readingPhoto = false
        }
    }

    if (showGuidance) {
        GuidanceBottomSheet(onDismiss = { showGuidance = false })
    }

    val nf = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 } }

    var section by rememberSaveable { mutableStateOf<String?>(null) }
    val updateWeek: (Int) -> Unit = { count ->
        days = count
        val keep = trainDays.size in WeekSchedule.minDaysFor(count)..minOf(count, 7)
        trainDays = WeekSchedule.effectiveDays(
            initial.copy(daysPerWeek = count, trainingDays = if (keep) trainDays.toSet() else emptySet()),
        ).toList()
        onScheduleChange(count, trainDays.toSet())
    }
    val updateDifficulty: (Int) -> Unit = { level ->
        if (difficulty != level || initial.trainingScore != difficultyPreset(level)) onDifficultyChanged(level)
        difficulty = level
    }
    val backToParent = { section = if (section == "Settings" || section == "About you") null else "Settings" }
    if (section == null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Profile", style = MaterialTheme.typography.headlineLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ProfileAvatar(photo, Modifier.size(64.dp))
                Column(Modifier.weight(1f)) {
                    Text(name.ifBlank { "Your profile" }, translate = name.isBlank(), style = MaterialTheme.typography.titleLarge)
                    Text("Tan's Fitness App", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { section = "About you" }) { Text("Edit") }
            }
            ProfilePanel("Workouts per week") {
                WorkoutsPerWeekPicker(days, updateWeek, enabled = !busy)
                TextButton(onClick = { section = "Schedule & daily goals" }) { Text("Training days & daily goals") }
            }
            ProfilePanel("Workout difficulty") {
                listOf("Gentle", "Steady", "Challenging", "Advanced").withIndex().chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (level, title) ->
                            SelectionChip(
                                selected = difficulty == level,
                                onClick = { updateDifficulty(level) },
                                enabled = !busy,
                                label = { Text(title) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }
            ProfileMenuRow("Settings", "Equipment, health, strength & app preferences") { section = "Settings" }
        }
        return
    }
    androidx.activity.compose.BackHandler(onBack = backToParent)
    if (section == "Settings") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionBack("Profile") { section = null }
            Text("Settings", style = MaterialTheme.typography.headlineLarge)
            ProfilePanel("Training", compact = true) {
                ProfileMenuRow("Schedule & daily goals", "Workout style, days, session length & goals") { section = "Schedule & daily goals" }
                HorizontalDivider()
                ProfileMenuRow("Equipment & weights", "Weights, barbell & equipment preference") { section = "Owned equipment & weights" }
                HorizontalDivider()
                ProfileMenuRow("Strength baseline", "Starting weights & one-rep max") { section = "Strength baseline" }
                HorizontalDivider()
                ProfileMenuRow("Health & comfort", "Life stage, experience & joint preferences") { section = "Health & joint comfort" }
            }
            ProfilePanel("App", compact = true) {
                ProfileMenuRow("Appearance & language", "Theme and app language") { section = "App settings" }
                HorizontalDivider()
                ProfileMenuRow("Local backups", "Export or restore your data") { section = "Local backups" }
            }
        }
        return
    }
    CompositionLocalProvider(LocalProfileSection provides section) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionBack(if (section == "About you") "Profile" else "Settings", onBack = backToParent)
        ProfileCard("About you") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !readingPhoto,
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(if (readingPhoto) "Loading picture" else "Choose picture") }
                if (photo != null) TextButton(onClick = { photo = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Remove")
                }
            }
            OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
            OutlinedTextField(years, { years = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(),
                label = { Text("Age (years)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(bodyWeightText, { bodyWeightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) }, Modifier.fillMaxWidth(),
                label = { Text("Body weight (${unit.suffix})") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(height, { height = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(),
                label = { Text("Height (cm)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(gender, { gender = it.take(40) }, Modifier.fillMaxWidth(),
                label = { Text("Gender (optional)") }, singleLine = true)
        }

        var showStrengthSetup by rememberSaveable { mutableStateOf(false) }
        ProfileCard("Strength baseline") {
            Text("Add a known one-rep max or working sets to personalize starting weights.",
                style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { showStrengthSetup = !showStrengthSetup }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (showStrengthSetup) "Hide strength setup" else "Edit strength baseline")
            }
            if (showStrengthSetup) StrengthSetupFields(strengthSetup, includeBodyWeight = false)
        }



        // Schedule & Goals Card
        ProfileCard("Schedule & daily goals") {
            Text("Workouts per week ($days)", style = MaterialTheme.typography.labelLarge)
            WorkoutsPerWeekPicker(days, updateWeek, enabled = !busy)
            Text("Training days (the rest are days off)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { i, name ->
                    val d = i + 1
                    val on = d in trainDays
                    SelectionChip(
                        selected = on,
                        onClick = {
                            trainDays = when {
                                on -> trainDays - d
                                trainDays.size < minOf(days, 7) -> trainDays + d
                                else -> trainDays
                            }
                            if (trainDays.size in WeekSchedule.minDaysFor(days)..minOf(days, 7))
                                onScheduleChange(days, trainDays.toSet())
                        },
                        label = { Text(name) },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            val dayRule = "${WeekSchedule.minDaysFor(days)}–${minOf(days, 7)} days"
            if (trainDays.size !in WeekSchedule.minDaysFor(days)..minOf(days, 7)) {
                Text("Pick $dayRule for $days workouts a week.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Text("Difficulty", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Gentle", "Steady", "Challenging", "Advanced").forEachIndexed { level, name ->
                    SelectionChip(
                        selected = difficulty == level,
                        onClick = {
                            updateDifficulty(level)
                        },
                        enabled = !busy,
                        label = { Text(name) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Workout style", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WorkoutStyle.entries.forEach { style ->
                    SelectionChip(
                        selected = workoutStyle == style,
                        onClick = { workoutStyle = style },
                        enabled = !busy,
                        label = { Text(label(style)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Minutes per session ($minutes min)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5, 10, 15, 20, 25, 30, 45, 60).forEach { m ->
                    SelectionChip(
                        selected = minutes == m,
                        onClick = { minutes = m; customMinText = m.toString() },
                        label = { Text("${m}m") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            OutlinedTextField(
                value = customMinText,
                onValueChange = { raw ->
                    customMinText = raw.filter(Char::isDigit).take(3)
                    customMinText.toIntOrNull()?.takeIf { it in 5..120 }?.let { minutes = it }
                },
                label = { Text("Custom minutes (5–120)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Rest timer ($rest sec)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30, 45, 60, 90, 120).forEach { s ->
                    SelectionChip(
                        selected = rest == s,
                        onClick = { rest = s },
                        label = { Text("${s}s") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Daily step goal ($stepGoalDraft)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(4_000, 5_000, 7_500, 10_000).forEach { goal ->
                    SelectionChip(
                        selected = stepGoalDraft == goal,
                        onClick = { stepGoalDraft = goal; onStepGoalChange(goal) },
                        label = { Text("%,d".format(goal)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        // Equipment & Exact Weights Card
        ProfileCard("Owned equipment & weights") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightUnit.entries.forEach { u ->
                    SelectionChip(
                        selected = unit == u,
                        onClick = {
                            bodyWeightText.replace(',', '.').toDoubleOrNull()?.let {
                                bodyWeightText = inputWeight(unit.toGrams(it), u)
                            }
                            unit = u
                        },
                        label = { Text(label(u)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            if (dumbbells.isNotEmpty() || kettlebells.isNotEmpty()) {
                Text("Tap a weight chip to remove it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dumbbells.sortedBy { it.grams }.forEach { stock ->
                        InputChip(
                            selected = true,
                            onClick = { dumbbells = dumbbells - stock },
                            label = { Text("DB ${nf.format(unit.fromGrams(stock.grams))} ${unit.suffix} ×${stock.quantity} ✕") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                    kettlebells.sortedBy { it.grams }.forEach { stock ->
                        InputChip(
                            selected = true,
                            onClick = { kettlebells = kettlebells - stock },
                            label = { Text("KB ${nf.format(unit.fromGrams(stock.grams))} ${unit.suffix} ×${stock.quantity} ✕") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newWeightText,
                    onValueChange = { newWeightText = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                    label = { Text("Weight (${unit.suffix})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = newQtyText,
                    onValueChange = { newQtyText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Qty") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.width(78.dp),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectionChip(selected = !addAsKb, onClick = { addAsKb = false }, label = { Text("Dumbbell") }, modifier = Modifier.heightIn(min = 48.dp))
                SelectionChip(selected = addAsKb, onClick = { addAsKb = true }, label = { Text("Kettlebell") }, modifier = Modifier.heightIn(min = 48.dp))
                FilledTonalButton(
                    onClick = {
                        val w = newWeightText.toDoubleOrNull()
                        val qty = newQtyText.toIntOrNull()?.coerceIn(1, 20) ?: 1
                        if (w != null && w > 0 && w <= 500) {
                            val stock = WeightStock(unit.toGrams(w), qty)
                            if (addAsKb) kettlebells = kettlebells.filterNot { it.grams == stock.grams } + stock
                            else dumbbells = dumbbells.filterNot { it.grams == stock.grams } + stock
                            newWeightText = ""
                            error = null
                        } else {
                            error = "Enter a valid weight between 0.5 and 500 ${unit.suffix}."
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("+ Add weight") }
            }
            Text("Quick add ${if (addAsKb) "kettlebell" else "dumbbell"}", style = MaterialTheme.typography.labelLarge)
            val quickPresets = if (unit == WeightUnit.LB) listOf(5, 10, 15, 20, 25, 30) else listOf(2, 5, 8, 10, 12, 16)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                quickPresets.forEach { preset ->
                    val grams = unit.toGrams(preset.toDouble())
                    val list = if (addAsKb) kettlebells else dumbbells
                    val owned = list.any { it.grams == grams }
                    SelectionChip(
                        selected = owned,
                        onClick = {
                            val qty = if (addAsKb) 1 else 2
                            val next = if (owned) list.filterNot { it.grams == grams } else list + WeightStock(grams, qty)
                            if (addAsKb) kettlebells = next else dumbbells = next
                        },
                        label = { Text("$preset ${unit.suffix}") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Equipment preference", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EquipmentPreference.entries.forEach { pref ->
                    SelectionChip(
                        selected = equipmentPreference == pref,
                        onClick = { equipmentPreference = pref },
                        label = { Text(label(pref)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Resistance bands", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BandStrength.entries.forEach { band ->
                    val on = band in bands
                    SelectionChip(
                        selected = on,
                        onClick = { bands = if (on) bands - band else bands + band },
                        label = { Text(label(band)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Toggle("Home barbell", hasBarbell) { hasBarbell = it }
            Toggle("Sturdy bench", bench) { bench = it }
            Toggle("Stationary bike", bike) { bike = it }
        }

        // Health & Safety Card
        ProfileCard("Health & joint comfort") {
            Text("Experience", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Experience.entries.forEach { exp ->
                    SelectionChip(
                        selected = experience == exp,
                        onClick = {
                            if (experience != exp) difficulty = exp.suggestedLevel()
                            experience = exp
                        },
                        label = { Text(label(exp)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Stage", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MenopauseStage.entries.forEach { st ->
                    SelectionChip(
                        selected = stage == st,
                        onClick = { stage = st },
                        label = { Text(label(st)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Toggle("Bone density concern", bone) { bone = it }
            if (bone) Toggle("Clinician cleared light impact", boneCleared) { boneCleared = it }
            Toggle("Pelvic floor symptoms", pelvic) { pelvic = it }
            Toggle("Heart or blood pressure concern", cardio) { cardio = it }
            if (cardio) Toggle("Clinician cleared exercise", cardioCleared) { cardioCleared = it }
            Text("Sensitive joints", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Joint.entries.forEach { joint ->
                    val on = joint in joints
                    SelectionChip(
                        selected = on,
                        onClick = { joints = if (on) joints - joint else joints + joint },
                        label = { Text(label(joint)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            TextButton(onClick = { showGuidance = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Research & medical guidance")
            }
        }

        if (section !in listOf("App settings", "Local backups")) {
        // Save Profile Button
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (active) {
            Text(
                "Training changes refresh an unstarted session. If you have logged sets, the app saves that session as partial.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(
            enabled = !busy && !readingPhoto && trainDays.size in WeekSchedule.minDaysFor(days)..minOf(days, 7),
            onClick = {
                val ageValue = years.trim().toIntOrNull()
                val heightValue = height.trim().toIntOrNull()
                val weightValue = bodyWeightText.replace(',', '.').toDoubleOrNull()?.let(unit::toGrams)
                val detailError = when {
                    !strengthSetup.valid(includeBodyWeight = false) ->
                        "Check the weight and rep entries in Strength baseline."
                    years.isNotBlank() && (ageValue == null || ageValue !in 18..110) ->
                        "Enter an age between 18 and 110, or leave it blank."
                    height.isNotBlank() && (heightValue == null || heightValue !in 90..250) ->
                        "Enter a height between 90 and 250 cm, or leave it blank."
                    bodyWeightText.isNotBlank() && (weightValue == null || weightValue !in 25_000..400_000) ->
                        "Enter a body weight between ${inputWeight(25_000, unit)} and ${inputWeight(400_000, unit)} ${unit.suffix}, or leave it blank."
                    else -> null
                }
                if (detailError != null) {
                    error = detailError
                    return@Button
                }
                error = null
                val updated = initial.copy(
                    strength = strengthSetup.strengthProfile(initial.strength),
                    personal = PersonalDetails(
                        name.trim(), ageValue, weightValue,
                        heightValue, gender.trim(), photo,
                    ),
                    stage = stage,
                    experience = experience,
                    daysPerWeek = days.coerceIn(1, WeekSchedule.MAX_SESSIONS),
                    trainingDays = trainDays.toSet(),
                    difficulty = difficulty,
                    workoutStyle = workoutStyle,
                    equipmentPreference = equipmentPreference,
                    trainingScore = if (difficulty != initial.level() || experience != initial.experience)
                        difficultyPreset(difficulty) else initial.trainingScore,
                    tweak = if (difficulty != initial.level()) 0 else initial.tweak,
                    minutesPerSession = minutes.coerceIn(5, 120),
                    unit = unit,
                    health = HealthFlags(
                        boneDensityConcern = bone,
                        boneImpactCleared = bone && boneCleared,
                        pelvicFloorSymptoms = pelvic,
                        painfulJoints = joints.toSet(),
                        cardiovascularConcern = cardio,
                        cardiovascularCleared = cardio && cardioCleared,
                    ),
                    equipment = initial.equipment.copy(
                        dumbbells = dumbbells,
                        kettlebells = kettlebells,
                        barbellGrams = if (hasBarbell) {
                            initial.equipment.barbellGrams ?: unit.toGrams(if (unit == WeightUnit.LB) 45.0 else 20.0)
                        } else null,
                        bands = bands.toSet(),
                        bench = bench,
                        machines = (initial.equipment.machines - Machine.STATIONARY_BIKE) +
                            if (bike) setOf(Machine.STATIONARY_BIKE) else emptySet(),
                    ),
                )
                onSave(updated, rest)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        ) { Text(if (busy) "Saving…" else "Save profile & plan", fontWeight = FontWeight.Bold) }

        }
        ProfileCard("App settings") {

            Text(
                "100% local on-device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Appearance", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("LIGHT" to "Light", "DARK" to "Dark", "SYSTEM" to "System default").forEach { (mode, label) ->
                    SelectionChip(
                        selected = themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            Text("Language", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    LanguageChoice.PHONE to "Same as phone",
                    LanguageChoice.ENGLISH to "English",
                    LanguageChoice.HINGLISH to "Hinglish",
                ).forEach { (language, label) ->
                    SelectionChip(
                        selected = AppLanguage.choice == language,
                        onClick = { AppLanguage.choose(context, language) },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        // Backups Card
        ProfileCard("Local backups") {
            Text(
                "Export or import workouts, GPS routes and daily logs as a JSON file. Route files contain your locations, so keep them private.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onExport,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Export") }
                FilledTonalButton(
                    onClick = onImport,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Import") }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}
}

private val LocalProfileSection = compositionLocalOf<String?> { null }

@Composable
private fun ProfileCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    if (LocalProfileSection.current != title) return
    ProfilePanel(title, content = content)
}

@Composable
private fun ProfilePanel(title: String, compact: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun ProfileMenuRow(title: String, subtitle: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp),
        color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RhythmIcon(RhythmSymbol.NEXT, tint = MaterialTheme.colorScheme.primary)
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
