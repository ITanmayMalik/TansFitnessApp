package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.audio.VoiceSettings
import com.alderrhythm.app.domain.BandStrength
import com.alderrhythm.app.domain.EquipmentPreference
import com.alderrhythm.app.domain.Experience
import com.alderrhythm.app.domain.HealthFlags
import com.alderrhythm.app.domain.Joint
import com.alderrhythm.app.domain.Machine
import com.alderrhythm.app.domain.MenopauseStage
import com.alderrhythm.app.domain.PersonalDetails
import com.alderrhythm.app.domain.PointsSummary
import com.alderrhythm.app.domain.Profile
import com.alderrhythm.app.domain.WeightStock
import com.alderrhythm.app.domain.WeightUnit
import com.alderrhythm.app.domain.WorkoutStyle
import com.alderrhythm.app.engine.SHORTEST_STRENGTH_REST_SECONDS
import com.alderrhythm.app.engine.WeekSchedule
import com.alderrhythm.app.engine.defaultHomeGymStack
import com.alderrhythm.app.engine.difficultyPreset
import com.alderrhythm.app.engine.level
import com.alderrhythm.app.engine.suggestedLevel
import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.i18n.LanguageChoice
import com.alderrhythm.app.i18n.tr
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch

internal val weightStockSaver = listSaver<MutableState<List<WeightStock>>, Int>(
    save = { state -> state.value.flatMap { listOf(it.grams, it.quantity) } },
    restore = { flat -> mutableStateOf(flat.chunked(2).map { WeightStock(it[0], it[1]) }) },
)

internal val intListSaver = listSaver<MutableState<List<Int>>, Int>(
    save = { state -> state.value },
    restore = { list -> mutableStateOf(list) },
)

private const val MAX_STACK_ENTRIES = 128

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
    val scope = rememberCoroutineScope()

    val strengthSetup = rememberStrengthSetup(initial)
    var stage by rememberSaveable(initial.stage) { mutableStateOf(initial.stage) }
    var experience by rememberSaveable(initial.experience) { mutableStateOf(initial.experience) }
    var unit by rememberSaveable(initial.unit) { mutableStateOf(initial.unit) }
    var days by rememberSaveable(initial.daysPerWeek) {
        mutableIntStateOf(initial.daysPerWeek.coerceIn(1, WeekSchedule.MAX_SESSIONS))
    }
    var trainDays by rememberSaveable(initial.daysPerWeek, initial.trainingDays) {
        mutableStateOf(WeekSchedule.effectiveDays(initial).toList())
    }
    var difficulty by rememberSaveable(initial.difficulty, initial.experience) { mutableIntStateOf(initial.level()) }
    var workoutStyle by rememberSaveable(initial.workoutStyle) { mutableStateOf(initial.workoutStyle) }
    var equipmentPreference by rememberSaveable(initial.equipmentPreference) { mutableStateOf(initial.equipmentPreference) }
    var minutes by rememberSaveable(initial.minutesPerSession) { mutableIntStateOf(initial.minutesPerSession.coerceIn(5, 120)) }
    var customMinText by rememberSaveable(initial.minutesPerSession) { mutableStateOf(initial.minutesPerSession.toString()) }
    var rest by rememberSaveable(initialRest) { mutableIntStateOf(initialRest.coerceIn(15, 120)) }
    var stepGoalDraft by rememberSaveable(stepGoal) { mutableIntStateOf(stepGoal) }
    var reducedMotion by rememberSaveable(initialReducedMotion) { mutableStateOf(initialReducedMotion) }
    val voiceEnabled = VoiceSettings.isEnabled(context)

    var bone by rememberSaveable(initial.health) { mutableStateOf(initial.health.boneDensityConcern) }
    var boneCleared by rememberSaveable(initial.health) { mutableStateOf(initial.health.boneImpactCleared) }
    var pelvic by rememberSaveable(initial.health) { mutableStateOf(initial.health.pelvicFloorSymptoms) }
    var cardio by rememberSaveable(initial.health) { mutableStateOf(initial.health.cardiovascularConcern) }
    var cardioCleared by rememberSaveable(initial.health) { mutableStateOf(initial.health.cardiovascularCleared) }
    var joints by rememberSaveable(initial.health) { mutableStateOf(initial.health.painfulJoints.toList()) }

    var dumbbells by rememberSaveable(initial.equipment.dumbbells, saver = weightStockSaver) {
        mutableStateOf(initial.equipment.dumbbells)
    }
    var kettlebells by rememberSaveable(initial.equipment.kettlebells, saver = weightStockSaver) {
        mutableStateOf(initial.equipment.kettlebells)
    }
    var bands by rememberSaveable(initial.equipment.bands) { mutableStateOf(initial.equipment.bands.toList()) }
    var bench by rememberSaveable(initial.equipment.bench) { mutableStateOf(initial.equipment.bench) }
    var hasBarbell by rememberSaveable(initial.equipment.barbellGrams) { mutableStateOf(initial.equipment.barbellGrams != null) }
    var bike by rememberSaveable(initial.equipment.machines) { mutableStateOf(Machine.STATIONARY_BIKE in initial.equipment.machines) }
    var homeGym by rememberSaveable(initial.equipment.machines) { mutableStateOf(Machine.HOME_GYM in initial.equipment.machines) }
    var homeGymLoads by rememberSaveable(initial.equipment.machineLoads, saver = intListSaver) {
        mutableStateOf(initial.equipment.machineLoads[Machine.HOME_GYM]?.sorted().orEmpty())
    }
    var homeGymLoadsEdited by rememberSaveable(initial.equipment.machineLoads) { mutableStateOf(false) }
    var showStackEditor by rememberSaveable { mutableStateOf(false) }
    var newStackWeightText by rememberSaveable { mutableStateOf("") }

    var newWeightText by rememberSaveable { mutableStateOf("") }
    var newQtyText by rememberSaveable { mutableStateOf("2") }
    var addAsKb by rememberSaveable { mutableStateOf(false) }
    var weightError by rememberSaveable { mutableStateOf<String?>(null) }
    var stackError by rememberSaveable { mutableStateOf<String?>(null) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    var name by rememberSaveable(initial.personal.name) { mutableStateOf(initial.personal.name) }
    var years by rememberSaveable(initial.personal.ageYears) { mutableStateOf(initial.personal.ageYears?.toString().orEmpty()) }
    var height by rememberSaveable(initial.personal.heightCm) { mutableStateOf(initial.personal.heightCm?.toString().orEmpty()) }
    var bodyWeightText by rememberSaveable(initial.personal.bodyWeightGrams) {
        mutableStateOf(initial.personal.bodyWeightGrams?.let { inputWeight(it, initial.unit) }.orEmpty())
    }
    var gender by rememberSaveable(initial.personal.gender) { mutableStateOf(initial.personal.gender) }
    // Keep photo out of saved instance state to avoid Bundle size limits.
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
    val difficultyTitles = remember { listOf("Gentle", "Steady", "Challenging", "Advanced") }
    val maxWeightLabel = if (unit == WeightUnit.LB) "1100 lb" else "500 kg"

    var section by rememberSaveable { mutableStateOf<String?>(null) }

    fun applyLocalWeek(count: Int) {
        days = count
        val keep = trainDays.size in WeekSchedule.minDaysFor(count)..minOf(count, 7)
        trainDays = WeekSchedule.effectiveDays(
            initial.copy(daysPerWeek = count, trainingDays = if (keep) trainDays.toSet() else emptySet()),
        ).toList()
    }

    val updateWeek: (Int) -> Unit = { count ->
        applyLocalWeek(count)
        onScheduleChange(count, trainDays.toSet())
    }
    val updateDifficulty: (Int) -> Unit = { level ->
        if (difficulty != level || initial.trainingScore != difficultyPreset(level)) onDifficultyChanged(level)
        difficulty = level
    }

    val equipmentSummary = remember(homeGym, dumbbells, kettlebells, bands, hasBarbell, bench, bike) {
        val parts = buildList {
            if (homeGym) add(tr("Home gym"))
            if (dumbbells.isNotEmpty()) add(tr(if (dumbbells.size == 1) "1 dumbbell weight" else "${dumbbells.size} dumbbell weights"))
            if (kettlebells.isNotEmpty()) add(tr(if (kettlebells.size == 1) "1 kettlebell weight" else "${kettlebells.size} kettlebell weights"))
            if (bands.isNotEmpty()) add(tr(if (bands.size == 1) "1 band" else "${bands.size} bands"))
            if (hasBarbell) add(tr("Barbell"))
            if (bench) add(tr("Bench"))
            if (bike) add(tr("Bike"))
        }
        if (parts.isEmpty()) tr("Bodyweight only") else parts.joinToString(", ")
    }
    val strengthCount = initial.strength.reported.size
    val strengthSummary = if (strengthCount == 0) tr("Estimated automatically") else tr("$strengthCount lifts entered")
    val healthSummary = when {
        cardio && !cardioCleared -> tr("Clinician clearance pending")
        bone || pelvic || cardio || joints.isNotEmpty() -> {
            buildList {
                if (bone) add(tr("Bone density"))
                if (pelvic) add(tr("Pelvic floor"))
                if (cardio) add(tr("Heart/BP"))
                if (joints.isNotEmpty()) add(tr(if (joints.size == 1) "1 sensitive joint" else "${joints.size} sensitive joints"))
            }.joinToString(", ")
        }
        else -> tr("No limits set")
    }
    val themeSummary = when (themeMode) {
        "DARK" -> "Dark"
        "SYSTEM" -> "System default"
        else -> "Light"
    }
    val languageSummary = when (AppLanguage.choice) {
        LanguageChoice.ENGLISH -> "English"
        LanguageChoice.HINGLISH -> "Hinglish"
        LanguageChoice.PHONE -> "Same as phone"
    }
    val appSettingsSummary = listOf(
        tr(if (voiceEnabled) "Voice on" else "Voice off"),
        tr(themeSummary),
        tr(languageSummary),
    ).joinToString(" · ")

    if (section == null) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            ScreenHeader("Profile")

            AppCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    ProfileAvatar(photo, Modifier.size(64.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                        Text(
                            name.ifBlank { "Your profile" },
                            translate = name.isBlank(),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "$days/week · $minutes min · ${difficultyTitles[difficulty.coerceIn(0, 3)]}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = { section = "About you" },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Edit") }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    StatTile(nf.format(pointsSummary.totalPoints), "Points", Modifier.weight(1f))
                    StatTile("Lv ${pointsSummary.level}", "Level", Modifier.weight(1f))
                    StatTile("$unlockedBadges/$totalBadges", "Badges", Modifier.weight(1f))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionHeader("Your plan")
                AppCard {
                    Text("Workouts per week", style = MaterialTheme.typography.titleMedium)
                    WorkoutsPerWeekPicker(days, updateWeek, enabled = !busy)
                    HorizontalDivider(Modifier.padding(vertical = Space.xxs))
                    Text("Workout difficulty", style = MaterialTheme.typography.titleMedium)
                    difficultyTitles.withIndex().chunked(2).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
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
                    if (active) {
                        Text(
                            "Changing schedule or difficulty refreshes an unstarted session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionHeader("Audio & coaching")
                AppCard {
                    Toggle("Voice cues", voiceEnabled) { VoiceSettings.setEnabled(context, it) }
                    Text(
                        "Reads warm-ups, rep counts, rest warnings, and next exercises aloud while lowering music.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionHeader("Training")
                AppCard {
                    ProfileMenuRow(
                        "Schedule & daily goals",
                        "$days/wk · $minutes min · ${tr(label(workoutStyle))}",
                        translateSubtitle = false,
                    ) { section = "Schedule & daily goals" }
                    HorizontalDivider()
                    ProfileMenuRow(
                        "Equipment & weights",
                        equipmentSummary,
                        translateSubtitle = false,
                    ) { section = "Owned equipment & weights" }
                    HorizontalDivider()
                    ProfileMenuRow(
                        "Strength baseline",
                        strengthSummary,
                        translateSubtitle = false,
                    ) { section = "Strength baseline" }
                    HorizontalDivider()
                    ProfileMenuRow(
                        "Health & comfort",
                        healthSummary,
                        translateSubtitle = false,
                    ) { section = "Health & joint comfort" }
                    HorizontalDivider()
                    ProfileMenuRow(
                        "Guided setup",
                        "Walk through all setup questions again",
                    ) { onOpenOnboarding() }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionHeader("App & data")
                AppCard {
                    ProfileMenuRow(
                        "App settings",
                        appSettingsSummary,
                        translateSubtitle = false,
                    ) { section = "App settings" }
                    HorizontalDivider()
                    ProfileMenuRow(
                        "Local backups",
                        "Export or restore your data on this device",
                    ) { section = "Local backups" }
                }
            }

            Spacer(Modifier.height(Space.md))
        }
        return
    }

    BackHandler { section = null }

    val parsedCustomMin = customMinText.toIntOrNull()
    val customMinInvalid = customMinText.isNotBlank() && (parsedCustomMin == null || parsedCustomMin !in 5..120)
    val dayCountValid = trainDays.size in WeekSchedule.minDaysFor(days)..minOf(days, 7)

    CompositionLocalProvider(LocalProfileSection provides section) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            SectionBack("Profile") { section = null }

            ProfileCard("About you") {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    ProfileAvatar(photo, Modifier.size(64.dp))
                    FlowRow(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        OutlinedButton(
                            enabled = !readingPhoto,
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(if (readingPhoto) "Loading picture" else "Choose picture") }
                        if (photo != null) {
                            TextButton(
                                onClick = { photo = null },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Remove") }
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Name") },
                    shape = MaterialTheme.shapes.small,
                    singleLine = true,
                )
                OutlinedTextField(
                    value = years,
                    onValueChange = { years = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Age (years)") },
                    shape = MaterialTheme.shapes.small,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    value = bodyWeightText,
                    onValueChange = { bodyWeightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Body weight (${unit.suffix})") },
                    shape = MaterialTheme.shapes.small,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = height,
                    onValueChange = { height = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Height (cm)") },
                    shape = MaterialTheme.shapes.small,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    value = gender,
                    onValueChange = { gender = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Gender (optional)") },
                    shape = MaterialTheme.shapes.small,
                    singleLine = true,
                )
            }

            ProfileCard("Strength baseline") {
                StrengthSetupFields(strengthSetup, includeBodyWeight = false)
            }

            ProfileCard("Schedule & daily goals") {
                Text("Workouts per week ($days)", style = MaterialTheme.typography.labelLarge)
                WorkoutsPerWeekPicker(days, ::applyLocalWeek, enabled = !busy)

                Text("Training days (the rest are days off)", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { i, dayName ->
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
                            },
                            label = { Text(dayName) },
                            enabled = !busy,
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                if (!dayCountValid) {
                    val dayRule = "${WeekSchedule.minDaysFor(days)} to ${minOf(days, 7)} days"
                    Text(
                        "Pick $dayRule for $days workouts a week.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Text("Difficulty", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    difficultyTitles.forEachIndexed { level, title ->
                        SelectionChip(
                            selected = difficulty == level,
                            onClick = { difficulty = level },
                            enabled = !busy,
                            label = { Text(title) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Text("Workout style", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    listOf(5, 10, 15, 20, 25, 30, 45, 60).forEach { m ->
                        SelectionChip(
                            selected = minutes == m && !customMinInvalid,
                            onClick = {
                                minutes = m
                                customMinText = m.toString()
                            },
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
                    label = { Text("Custom minutes (5 to 120)") },
                    isError = customMinInvalid,
                    supportingText = if (customMinInvalid) {
                        { Text("Enter a length between 5 and 120 minutes.") }
                    } else null,
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Rest timer ($rest sec)", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    listOf(30, 45, 60, 90, 120).forEach { s ->
                        SelectionChip(
                            selected = rest == s,
                            onClick = { rest = s },
                            label = { Text("${s}s") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Text(
                    "Strength sets always rest at least $SHORTEST_STRENGTH_REST_SECONDS s; warm-ups and core rest less.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("Daily step goal (${nf.format(stepGoalDraft)})", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    listOf(4_000, 5_000, 7_500, 10_000).forEach { goal ->
                        SelectionChip(
                            selected = stepGoalDraft == goal,
                            onClick = {
                                stepGoalDraft = goal
                                onStepGoalChange(goal)
                            },
                            label = { Text(nf.format(goal)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            ProfileCard("Owned equipment & weights") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("Weight unit", style = MaterialTheme.typography.labelLarge)
                    SegmentedPillBar(
                        options = WeightUnit.entries.map { label(it) },
                        selectedIndex = unit.ordinal,
                        onSelect = { idx ->
                            val nextUnit = WeightUnit.entries[idx]
                            if (nextUnit != unit) {
                                bodyWeightText.replace(',', '.').toDoubleOrNull()?.let {
                                    bodyWeightText = inputWeight(unit.toGrams(it), nextUnit)
                                }
                                unit = nextUnit
                                weightError = null
                                stackError = null
                            }
                        },
                    )
                }

                if (dumbbells.isEmpty() && kettlebells.isEmpty()) {
                    Text(
                        "No dumbbells or kettlebells added yet. Bodyweight moves are always included.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "Tap an owned weight to remove it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        dumbbells.sortedBy { it.grams }.forEach { stock ->
                            val value = nf.format(unit.fromGrams(stock.grams))
                            val description = tr("Remove dumbbell $value ${unit.suffix} quantity ${stock.quantity}")
                            InputChip(
                                selected = true,
                                onClick = { dumbbells = dumbbells - stock },
                                label = { Text("DB $value ${unit.suffix} x${stock.quantity}", translate = false) },
                                trailingIcon = { CloseIcon(Modifier.size(16.dp)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = description },
                            )
                        }
                        kettlebells.sortedBy { it.grams }.forEach { stock ->
                            val value = nf.format(unit.fromGrams(stock.grams))
                            val description = tr("Remove kettlebell $value ${unit.suffix} quantity ${stock.quantity}")
                            InputChip(
                                selected = true,
                                onClick = { kettlebells = kettlebells - stock },
                                label = { Text("KB $value ${unit.suffix} x${stock.quantity}", translate = false) },
                                trailingIcon = { CloseIcon(Modifier.size(16.dp)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = description },
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newWeightText,
                        onValueChange = { newWeightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                        label = { Text("Weight (${unit.suffix})") },
                        shape = MaterialTheme.shapes.small,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = newQtyText,
                        onValueChange = { newQtyText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Qty") },
                        shape = MaterialTheme.shapes.small,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.width(80.dp),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    SelectionChip(
                        selected = !addAsKb,
                        onClick = { addAsKb = false },
                        label = { Text("Dumbbell") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    SelectionChip(
                        selected = addAsKb,
                        onClick = { addAsKb = true },
                        label = { Text("Kettlebell") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    FilledTonalButton(
                        onClick = {
                            val grams = runCatching { parseWeight(newWeightText.replace(',', '.'), unit) }.getOrNull()
                            val qty = newQtyText.toIntOrNull()?.coerceIn(1, 20) ?: 1
                            if (grams != null) {
                                val stock = WeightStock(grams, qty)
                                if (addAsKb) kettlebells = kettlebells.filterNot { it.grams == stock.grams } + stock
                                else dumbbells = dumbbells.filterNot { it.grams == stock.grams } + stock
                                newWeightText = ""
                                weightError = null
                            } else {
                                weightError = "Enter a valid weight above 0, up to $maxWeightLabel."
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Add weight") }
                }
                weightError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Text(
                    "Quick add ${if (addAsKb) "kettlebell" else "dumbbell"}",
                    style = MaterialTheme.typography.labelLarge,
                )
                val quickPresets = if (unit == WeightUnit.LB) listOf(5, 10, 15, 20, 25, 30) else listOf(2, 5, 8, 10, 12, 16)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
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
                            label = { Text("$preset ${unit.suffix}", translate = false) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Text("Equipment preference", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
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

                HorizontalDivider(Modifier.padding(vertical = Space.xxs))

                Toggle("Home gym (weight stack)", homeGym) { homeGym = it }
                if (homeGym) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            Modifier.padding(Space.sm),
                            verticalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Text(
                                if (homeGymLoads.isEmpty()) "Uses the default 10 to 150 lb stack in 10 lb steps."
                                else "Custom stack: ${homeGymLoads.size} weights.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = { showStackEditor = !showStackEditor },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(if (showStackEditor) "Hide weight stack" else "Customize weight stack")
                            }
                            if (showStackEditor) {
                                val displayedStack = homeGymLoads.ifEmpty { defaultHomeGymStack }
                                Text(
                                    "Tap a pin weight to remove it.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                                ) {
                                    displayedStack.sorted().forEach { grams ->
                                        val value = nf.format(unit.fromGrams(grams))
                                        val description = tr("Remove stack weight $value ${unit.suffix}")
                                        InputChip(
                                            selected = true,
                                            onClick = {
                                                homeGymLoads = displayedStack.filterNot { it == grams }
                                                homeGymLoadsEdited = true
                                            },
                                            label = { Text("$value ${unit.suffix}", translate = false) },
                                            trailingIcon = { CloseIcon(Modifier.size(16.dp)) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .semantics { contentDescription = description },
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = newStackWeightText,
                                        onValueChange = {
                                            newStackWeightText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
                                        },
                                        label = { Text("Pin weight (${unit.suffix})") },
                                        shape = MaterialTheme.shapes.small,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            val grams = runCatching { parseWeight(newStackWeightText.replace(',', '.'), unit) }.getOrNull()
                                            when {
                                                grams == null -> stackError = "Enter a valid weight above 0, up to $maxWeightLabel."
                                                displayedStack.size >= MAX_STACK_ENTRIES && grams !in displayedStack ->
                                                    stackError = "You can save up to $MAX_STACK_ENTRIES stack weights."
                                                else -> {
                                                    homeGymLoads = (displayedStack + grams).distinct().sorted()
                                                    homeGymLoadsEdited = true
                                                    newStackWeightText = ""
                                                    stackError = null
                                                }
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text("Add") }
                                }
                                stackError?.let {
                                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                }
                                if (homeGymLoads.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            homeGymLoads = emptyList()
                                            homeGymLoadsEdited = true
                                            stackError = null
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text("Reset to default") }
                                }
                            }
                        }
                    }
                }
                Toggle("Home barbell", hasBarbell) { hasBarbell = it }
                Toggle("Sturdy bench", bench) { bench = it }
                Toggle("Stationary bike", bike) { bike = it }
            }

            ProfileCard("Health & joint comfort") {
                Text("Experience", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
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
                if (cardio) {
                    Toggle("Clinician cleared exercise", cardioCleared) { cardioCleared = it }
                    if (!cardioCleared) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ) {
                            Text(
                                "Workouts stay locked until you confirm clinician clearance.",
                                modifier = Modifier.padding(Space.sm),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                Text("Sensitive joints", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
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

                TextButton(
                    onClick = { showGuidance = true },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Research & medical guidance") }
            }

            if (section !in listOf("App settings", "Local backups")) {
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (active) {
                    Text(
                        "Training changes refresh an unstarted session. If you have logged sets, the app saves that session as partial.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PrimaryButton(
                    text = if (busy) "Saving..." else "Save profile & plan",
                    enabled = !busy && !readingPhoto && dayCountValid,
                    onClick = {
                        val ageValue = years.trim().toIntOrNull()
                        val heightValue = height.trim().toIntOrNull()
                        val weightValue = bodyWeightText.replace(',', '.').toDoubleOrNull()?.let(unit::toGrams)
                        val detailError = when {
                            !strengthSetup.valid(includeBodyWeight = false) ->
                                "Check the weight and rep entries in Strength baseline."
                            customMinInvalid ->
                                "Enter a session length between 5 and 120 minutes."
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
                            return@PrimaryButton
                        }
                        error = null
                        val updatedMachines = (initial.equipment.machines - setOf(Machine.STATIONARY_BIKE, Machine.HOME_GYM)) +
                            buildSet {
                                if (bike) add(Machine.STATIONARY_BIKE)
                                if (homeGym) add(Machine.HOME_GYM)
                            }
                        val updatedMachineLoads = if (!homeGymLoadsEdited) {
                            initial.equipment.machineLoads
                        } else if (homeGymLoads.isEmpty()) {
                            initial.equipment.machineLoads - Machine.HOME_GYM
                        } else {
                            initial.equipment.machineLoads + (Machine.HOME_GYM to homeGymLoads.toSet())
                        }
                        val updated = initial.copy(
                            strength = strengthSetup.strengthProfile(initial.strength),
                            personal = PersonalDetails(
                                name.trim(),
                                ageValue,
                                weightValue,
                                heightValue,
                                gender.trim(),
                                photo,
                            ),
                            stage = stage,
                            experience = experience,
                            daysPerWeek = days.coerceIn(1, WeekSchedule.MAX_SESSIONS),
                            trainingDays = trainDays.toSet(),
                            difficulty = difficulty,
                            workoutStyle = workoutStyle,
                            equipmentPreference = equipmentPreference,
                            trainingScore = if (difficulty != initial.level() || experience != initial.experience) {
                                difficultyPreset(difficulty)
                            } else initial.trainingScore,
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
                                machines = updatedMachines,
                                machineLoads = updatedMachineLoads,
                            ),
                        )
                        onSave(updated, rest)
                    },
                )
            }

            ProfileCard("App settings") {
                Toggle("Voice cues", voiceEnabled) { VoiceSettings.setEnabled(context, it) }
                Text(
                    "Reads warm-ups, rep counts, rest warnings, and next exercises aloud while lowering music.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider(Modifier.padding(vertical = Space.xxs))

                Toggle("Reduce motion", reducedMotion) {
                    reducedMotion = it
                    onReducedMotionChange(it)
                }
                Text(
                    "Shortens transitions and pauses animated exercise loops.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider(Modifier.padding(vertical = Space.xxs))

                Text("Workout music", style = MaterialTheme.typography.labelLarge)
                WorkoutMusicPicker()

                HorizontalDivider(Modifier.padding(vertical = Space.xxs))

                Text("Appearance", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    listOf("LIGHT" to "Light", "DARK" to "Dark", "SYSTEM" to "System default").forEach { (mode, title) ->
                        SelectionChip(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(title) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                Text("Language", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    listOf(
                        LanguageChoice.PHONE to "Same as phone",
                        LanguageChoice.ENGLISH to "English",
                        LanguageChoice.HINGLISH to "Hinglish",
                    ).forEach { (language, title) ->
                        SelectionChip(
                            selected = AppLanguage.choice == language,
                            onClick = { AppLanguage.choose(context, language) },
                            label = { Text(title) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = Space.xxs))

                Text(
                    "100% local on-device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ProfileCard("Local backups") {
                Text(
                    "Export or import workouts, GPS routes and daily logs as a JSON file. Route files contain your locations, so keep them private.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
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

            Spacer(Modifier.height(Space.md))
        }
    }
}

private val LocalProfileSection = compositionLocalOf<String?> { null }

@Composable
private fun ProfileCard(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    if (LocalProfileSection.current != title) return
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SectionHeader(title)
        AppCard(content = content)
    }
}

@Composable
private fun ProfileMenuRow(
    title: String,
    subtitle: String,
    translateSubtitle: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Row(
            Modifier.padding(horizontal = Space.xs, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    translate = translateSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RhythmIcon(RhythmSymbol.NEXT, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun CloseIcon(modifier: Modifier = Modifier) {
    val tint = LocalContentColor.current
    Canvas(modifier) {
        val inset = size.minDimension * 0.22f
        val stroke = 2.dp.toPx()
        drawLine(tint, Offset(inset, inset), Offset(size.width - inset, size.height - inset), stroke, StrokeCap.Round)
        drawLine(tint, Offset(size.width - inset, inset), Offset(inset, size.height - inset), stroke, StrokeCap.Round)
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
