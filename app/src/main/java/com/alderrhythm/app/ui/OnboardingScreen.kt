package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.audio.VoiceSettings
import com.alderrhythm.app.domain.BandStrength
import com.alderrhythm.app.domain.EquipmentPreference
import com.alderrhythm.app.domain.Experience
import com.alderrhythm.app.domain.HealthFlags
import com.alderrhythm.app.domain.Joint
import com.alderrhythm.app.domain.Machine
import com.alderrhythm.app.domain.MenopauseStage
import com.alderrhythm.app.domain.Profile
import com.alderrhythm.app.domain.WeightStock
import com.alderrhythm.app.domain.WeightUnit
import com.alderrhythm.app.domain.WorkoutStyle
import com.alderrhythm.app.engine.WeekSchedule
import com.alderrhythm.app.engine.suggestedLevel
import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.i18n.LanguageChoice
import com.alderrhythm.app.i18n.tr
import java.text.NumberFormat
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private enum class EquipKind(val title: String, val subtitle: String) {
    DUMBBELLS("Dumbbells", "Pairs or singles"),
    HOME_GYM("Home gym", "Weight-stack cable station (press, pulldown, row, leg curl)"),
    BANDS("Resistance bands", "Loop or tube bands"),
    KETTLEBELLS("Kettlebells", "Single or pair"),
    BENCH("Sturdy bench", "Flat or adjustable"),
    BIKE("Stationary bike", "Indoor cycling"),
    BARBELL("Home barbell", "Bar and plates"),
}

/** One question per screen. Follow-up questions appear only when an earlier answer calls for them. */
private enum class Step(val question: String, val hint: String, val symbol: RhythmSymbol) {
    NAME("What should we call you?", "A few quick questions, then your plan is ready. You can change any answer later.", RhythmSymbol.PERSON),
    EXPERIENCE("How active have you been lately?", "This sets your starting level.", RhythmSymbol.BOLT),
    STAGE("Where are you in menopause?", "Optional. Pick the closest answer.", RhythmSymbol.FLAME),
    DAYS("How many workouts a week?", "Up to 14. Above 7 means two workouts on some days.", RhythmSymbol.CALENDAR),
    DAY_PICKER("Which days do you want to train?", "The days you leave out are your days off.", RhythmSymbol.CALENDAR),
    MINUTES("How long should a session be?", "Short sessions count too.", RhythmSymbol.CLOCK),
    DIFFICULTY("How hard should workouts be?", "You can change this any time, and we adjust after each workout.", RhythmSymbol.BOLT),
    WORKOUT_STYLE("What kind of workouts do you want?", "Your weekly plan will be built around this focus.", RhythmSymbol.FLAME),
    HEALTH("Anything we should work around?", "Select all that apply.", RhythmSymbol.HEART),
    BONE_CLEARANCE("Has a clinician cleared you for light impact?", "Until then, plans stay low impact.", RhythmSymbol.CHECK),
    HEART_CLEARANCE("Has a clinician cleared you to exercise?", "Workouts stay locked until you have clearance.", RhythmSymbol.HEART),
    JOINTS("Which joints are sensitive?", "Moves that load them are left out.", RhythmSymbol.PIN),
    EQUIPMENT("What do you have at home?", "Select all that apply. Bodyweight moves are always included.", RhythmSymbol.STAR),
    UNIT("Which weight unit do you use?", "You can change this later.", RhythmSymbol.SWAP),
    DUMBBELL_WEIGHTS("Which dumbbells do you own?", "Plans only suggest weights you select.", RhythmSymbol.CHECK),
    KETTLEBELL_WEIGHTS("Which kettlebells do you own?", "Plans only suggest weights you select.", RhythmSymbol.CHECK),
    BAND_STRENGTHS("Which band strengths do you own?", "Select all that apply.", RhythmSymbol.CHECK),
    EQUIPMENT_PREFERENCE("How much do you want to use equipment?", "Tell us if you want more dumbbells, more kettlebells, more equipment overall, or a balanced mix.", RhythmSymbol.STAR),
    AGE("How old are you?", "Spin the wheel to choose your age.", RhythmSymbol.CALENDAR),
    HEIGHT("How tall are you?", "Choose your units, then spin the wheel.", RhythmSymbol.PERSON),
    BODY_WEIGHT("What's your body weight?", "Choose your units, then spin the wheel.", RhythmSymbol.HEART),
    STRENGTH("Do you know your one-rep max (1RM)?", "This helps pick starting weights for your plan.", RhythmSymbol.BOLT),
    REVIEW("Does this look right?", "Tap any answer to change it.", RhythmSymbol.CHECK),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnboardingScreen(
    initial: Profile,
    initialRest: Int,
    initialReducedMotion: Boolean,
    isRevisit: Boolean,
    busy: Boolean,
    onComplete: (Profile, Int, Boolean) -> Unit,
    onImport: () -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val strengthSetup = rememberStrengthSetup(initial)
    var personName by rememberSaveable { mutableStateOf(initial.personal.name) }
    var personAge by rememberSaveable { mutableStateOf(initial.personal.ageYears) }
    var personHeight by rememberSaveable { mutableStateOf(initial.personal.heightCm) }
    var personWeight by rememberSaveable { mutableStateOf(initial.personal.bodyWeightGrams) }
    var ageDraft by rememberSaveable { mutableIntStateOf(initial.personal.ageYears ?: 45) }
    var heightDraft by rememberSaveable { mutableIntStateOf(initial.personal.heightCm ?: 165) }
    var weightDraft by rememberSaveable { mutableIntStateOf(initial.personal.bodyWeightGrams ?: 70_000) }
    var heightInInches by rememberSaveable { mutableStateOf(initial.unit == WeightUnit.LB) }
    var bodyWeightUnit by rememberSaveable { mutableStateOf<WeightUnit?>(null) }
    var step by rememberSaveable { mutableStateOf(Step.NAME) }
    var experience by rememberSaveable { mutableStateOf(initial.experience) }
    var stage by rememberSaveable { mutableStateOf(initial.stage) }
    var days by rememberSaveable { mutableIntStateOf(initial.daysPerWeek.coerceIn(1, WeekSchedule.MAX_SESSIONS)) }
    var trainDays by rememberSaveable {
        mutableStateOf(
            WeekSchedule.effectiveDays(
                initial.copy(daysPerWeek = initial.daysPerWeek.coerceIn(1, WeekSchedule.MAX_SESSIONS)),
            ).toList(),
        )
    }
    var difficultyChoice by rememberSaveable { mutableIntStateOf(initial.difficulty ?: -1) }
    val difficulty = if (difficultyChoice >= 0) difficultyChoice else experience.suggestedLevel()
    var workoutStyle by rememberSaveable { mutableStateOf(initial.workoutStyle) }
    var equipmentPreference by rememberSaveable { mutableStateOf(initial.equipmentPreference) }
    val dayCountOk = trainDays.size in WeekSchedule.minDaysFor(days)..minOf(days, 7)
    var minutes by rememberSaveable { mutableIntStateOf(initial.minutesPerSession.coerceIn(5, 120)) }
    val presetMinutes = remember { listOf(5, 10, 15, 20, 25, 30, 45, 60) }
    var showCustomMin by rememberSaveable { mutableStateOf(minutes !in presetMinutes) }
    var customMinText by rememberSaveable { mutableStateOf(if (minutes !in presetMinutes) "$minutes" else "") }
    val parsedCustomMin = customMinText.toIntOrNull()
    val customMinutesInvalid = showCustomMin && customMinText.isNotBlank() &&
        (parsedCustomMin == null || parsedCustomMin !in 5..120)

    var unit by rememberSaveable { mutableStateOf(initial.unit) }
    var bone by rememberSaveable { mutableStateOf(initial.health.boneDensityConcern) }
    var boneCleared by rememberSaveable { mutableStateOf(initial.health.boneImpactCleared) }
    var pelvic by rememberSaveable { mutableStateOf(initial.health.pelvicFloorSymptoms) }
    var cardio by rememberSaveable { mutableStateOf(initial.health.cardiovascularConcern) }
    var cardioCleared by rememberSaveable { mutableStateOf(initial.health.cardiovascularCleared) }
    var jointPainOpen by rememberSaveable { mutableStateOf(initial.health.painfulJoints.isNotEmpty()) }
    var joints by rememberSaveable { mutableStateOf(initial.health.painfulJoints.toList()) }

    var selectedEquip by rememberSaveable {
        mutableStateOf(
            buildList {
                if (initial.equipment.dumbbells.isNotEmpty()) add(EquipKind.DUMBBELLS)
                if (Machine.HOME_GYM in initial.equipment.machines) add(EquipKind.HOME_GYM)
                if (initial.equipment.bands.isNotEmpty()) add(EquipKind.BANDS)
                if (initial.equipment.kettlebells.isNotEmpty()) add(EquipKind.KETTLEBELLS)
                if (initial.equipment.bench) add(EquipKind.BENCH)
                if (Machine.STATIONARY_BIKE in initial.equipment.machines) add(EquipKind.BIKE)
                if (initial.equipment.barbellGrams != null) add(EquipKind.BARBELL)
            },
        )
    }
    var dumbbells by rememberSaveable(saver = weightStockSaver) { mutableStateOf(initial.equipment.dumbbells) }
    var kettlebells by rememberSaveable(saver = weightStockSaver) { mutableStateOf(initial.equipment.kettlebells) }
    var bands by rememberSaveable { mutableStateOf(initial.equipment.bands.toList()) }
    var voiceEnabled by rememberSaveable { mutableStateOf(VoiceSettings.isEnabled(context)) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }

    val steps = Step.entries.filter {
        when (it) {
            Step.BONE_CLEARANCE -> bone
            Step.HEART_CLEARANCE -> cardio
            Step.JOINTS -> jointPainOpen
            Step.UNIT -> selectedEquip.any { kind ->
                kind == EquipKind.DUMBBELLS || kind == EquipKind.KETTLEBELLS ||
                    kind == EquipKind.BARBELL || kind == EquipKind.HOME_GYM
            }
            Step.DUMBBELL_WEIGHTS -> EquipKind.DUMBBELLS in selectedEquip
            Step.KETTLEBELL_WEIGHTS -> EquipKind.KETTLEBELLS in selectedEquip
            Step.BAND_STRENGTHS -> EquipKind.BANDS in selectedEquip
            Step.EQUIPMENT_PREFERENCE -> selectedEquip.isNotEmpty()
            else -> true
        }
    }
    val index = steps.indexOf(step).coerceAtLeast(0)
    val last = index == steps.lastIndex
    val personalStep = step == Step.NAME || step in Step.AGE..Step.BODY_WEIGHT
    // Set while fixing one answer from the review, so Continue goes straight back to it.
    var editFrom by rememberSaveable { mutableStateOf<Step?>(null) }
    val editing = editFrom != null
    var answered by remember { mutableStateOf<Step?>(null) }

    fun buildProfile(): Profile {
        val sameDifficulty = (initial.difficulty == difficulty ||
            (initial.difficulty == null && difficulty == initial.experience.suggestedLevel())) &&
            initial.experience == experience
        val updatedMachines = (initial.equipment.machines - setOf(Machine.STATIONARY_BIKE, Machine.HOME_GYM)) +
            buildSet {
                if (EquipKind.BIKE in selectedEquip) add(Machine.STATIONARY_BIKE)
                if (EquipKind.HOME_GYM in selectedEquip) add(Machine.HOME_GYM)
            }
        return initial.copy(
            stage = stage,
            age = initial.age,
            experience = experience,
            daysPerWeek = days.coerceIn(1, WeekSchedule.MAX_SESSIONS),
            trainingDays = trainDays.toSet(),
            difficulty = difficulty,
            tweak = if (sameDifficulty) initial.tweak else 0,
            trainingScore = if (sameDifficulty) initial.trainingScore else null,
            personal = initial.personal.copy(
                name = personName.trim(),
                ageYears = personAge,
                heightCm = personHeight,
                bodyWeightGrams = personWeight,
            ),
            strength = strengthSetup.strengthProfile(initial.strength),
            preferredLoads = initial.preferredLoads,
            exercisePreferences = initial.exercisePreferences,
            hiddenWorkouts = initial.hiddenWorkouts,
            workoutStyle = workoutStyle,
            equipmentPreference = equipmentPreference,
            minutesPerSession = minutes.coerceIn(5, 120),
            unit = unit,
            health = HealthFlags(
                boneDensityConcern = bone,
                boneImpactCleared = bone && boneCleared,
                pelvicFloorSymptoms = pelvic,
                painfulJoints = if (jointPainOpen) joints.toSet() else emptySet(),
                cardiovascularConcern = cardio,
                cardiovascularCleared = cardio && cardioCleared,
            ),
            equipment = initial.equipment.copy(
                dumbbells = if (EquipKind.DUMBBELLS in selectedEquip) dumbbells else emptyList(),
                kettlebells = if (EquipKind.KETTLEBELLS in selectedEquip) kettlebells else emptyList(),
                barbellGrams = if (EquipKind.BARBELL in selectedEquip) {
                    initial.equipment.barbellGrams ?: unit.toGrams(if (unit == WeightUnit.LB) 45.0 else 20.0)
                } else null,
                plates = if (EquipKind.BARBELL in selectedEquip) initial.equipment.plates else emptyList(),
                bands = if (EquipKind.BANDS in selectedEquip) bands.toSet().ifEmpty { setOf(BandStrength.LIGHT) } else emptySet(),
                bench = EquipKind.BENCH in selectedEquip,
                machines = updatedMachines,
                // Preserve initial.equipment.machineLoads so custom home-gym stacks are never dropped on re-run.
            ),
        )
    }

    fun advance(skip: Boolean = false) {
        when (step) {
            Step.NAME -> if (skip) personName = ""
            Step.AGE -> personAge = ageDraft.takeUnless { skip }
            Step.HEIGHT -> personHeight = heightDraft.takeUnless { skip }
            Step.BODY_WEIGHT -> personWeight = weightDraft.takeUnless { skip }
            else -> Unit
        }
        if (last) {
            VoiceSettings.setEnabled(context, voiceEnabled)
            onComplete(buildProfile(), initialRest, initialReducedMotion)
        } else {
            val next = steps[index + 1]
            // A new answer can open a follow-up question; ask those before returning to the review.
            val followUp = next in setOf(
                Step.BONE_CLEARANCE, Step.HEART_CLEARANCE, Step.JOINTS, Step.UNIT, Step.DAY_PICKER,
                Step.DUMBBELL_WEIGHTS, Step.KETTLEBELL_WEIGHTS, Step.BAND_STRENGTHS,
            ) || (next == Step.EQUIPMENT_PREFERENCE && editFrom == Step.EQUIPMENT)
            step = if (editing && !followUp) Step.REVIEW else next
        }
        if (step == Step.REVIEW) editFrom = null
    }

    fun back() {
        step = if (step == editFrom) Step.REVIEW else steps[index - 1]
        if (step == Step.REVIEW) editFrom = null
    }

    // One tap answers a single-choice question and moves on, after a beat to see the choice land.
    val advanceNow by rememberUpdatedState { advance() }
    LaunchedEffect(answered) {
        val from = answered ?: return@LaunchedEffect
        delay(260)
        answered = null
        if (step == from && !busy) advanceNow()
    }

    BackHandler(enabled = index > 0) { back() }
    val short = isShortScreen()
    val sideways = isShortLandscape()

    if (showGuidance) {
        GuidanceBottomSheet(onDismiss = { showGuidance = false })
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Measured against every possible question so follow-ups never move the bar backwards.
        val progress by animateFloatAsState(
            targetValue = (step.ordinal + 1f) / (Step.entries.size + 1),
            label = "Onboarding progress",
        )
        val progressDescription = tr(if (last) "Review your answers" else "Question ${index + 1} of ${steps.size - 1}")
        val progressBar: @Composable (Modifier) -> Unit = { modifier ->
            LinearProgressIndicator(
                progress = { progress },
                modifier = modifier
                    .padding(horizontal = Space.xs)
                    .height(Space.xs)
                    .clip(CircleShape)
                    .semantics { contentDescription = progressDescription },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.md, vertical = if (short) 0.dp else Space.xs),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = if (short) 48.dp else 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (index > 0) {
                    val backDescription = tr("Go back")
                    IconButton(
                        onClick = { back() },
                        modifier = Modifier.semantics { contentDescription = backDescription },
                    ) { RhythmIcon(RhythmSymbol.BACK) }
                }
                if (sideways) progressBar(Modifier.weight(1f)) else Text(
                    if (last) "All done" else "${index + 1} of ${steps.size - 1}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(horizontal = Space.xs).clearAndSetSemantics { },
                )
                if (!isRevisit && index == 0) {
                    val hinglish = AppLanguage.isHinglish
                    TextButton(
                        onClick = {
                            AppLanguage.choose(context, if (hinglish) LanguageChoice.ENGLISH else LanguageChoice.HINGLISH)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(if (hinglish) "English" else "Hinglish") }
                    TextButton(
                        onClick = onImport,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Import backup") }
                }
                if (onCancel != null) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Close") }
                }
            }
            if (!sideways) progressBar(Modifier.fillMaxWidth())
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { direction * it / 10 }) togetherWith
                    (fadeOut(tween(140)) + slideOutHorizontally(tween(220)) { -direction * it / 10 })
            },
            label = "Onboarding step",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { current ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.lg, vertical = if (short) Space.xs else Space.md),
                verticalArrangement = Arrangement.spacedBy(if (short) Space.xs else Space.sm),
            ) {
                if (!short && current != Step.NAME) {
                    Box(
                        Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        RhythmIcon(
                            current.symbol,
                            Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                ScreenHeader(
                    title = current.question,
                    subtitle = current.hint,
                )
                Spacer(Modifier.height(Space.xxs))

                when (current) {
                    Step.EXPERIENCE -> {
                        Option("New to it", "Little or no regular exercise", experience == Experience.NEW) {
                            if (experience != Experience.NEW) difficultyChoice = -1
                            experience = Experience.NEW
                            answered = current
                        }
                        Option("Getting back into it", "I've exercised before", experience == Experience.RETURNING) {
                            if (experience != Experience.RETURNING) difficultyChoice = -1
                            experience = Experience.RETURNING
                            answered = current
                        }
                        Option("Training regularly", "I work out most weeks", experience == Experience.REGULAR) {
                            if (experience != Experience.REGULAR) difficultyChoice = -1
                            experience = Experience.REGULAR
                            answered = current
                        }
                    }

                    Step.STAGE -> {
                        Option("Premenopause", null, stage == MenopauseStage.PREMENOPAUSE) {
                            stage = MenopauseStage.PREMENOPAUSE
                            answered = current
                        }
                        Option("Perimenopause", null, stage == MenopauseStage.PERIMENOPAUSE) {
                            stage = MenopauseStage.PERIMENOPAUSE
                            answered = current
                        }
                        Option("Postmenopause", null, stage == MenopauseStage.POSTMENOPAUSE) {
                            stage = MenopauseStage.POSTMENOPAUSE
                            answered = current
                        }
                        Option("Not sure or prefer not to say", null, stage == MenopauseStage.UNSURE) {
                            stage = MenopauseStage.UNSURE
                            answered = current
                        }
                    }

                    Step.DAYS -> WorkoutsPerWeekPicker(days, onChange = { count ->
                        // Suggested days follow the count; only days the user picked themselves are kept.
                        val suggested = WeekSchedule.effectiveDays(initial.copy(daysPerWeek = days, trainingDays = emptySet()))
                        val stillValid = trainDays.toSet() != suggested.toSet() &&
                            trainDays.size in WeekSchedule.minDaysFor(count)..minOf(count, 7)
                        days = count
                        trainDays = WeekSchedule.effectiveDays(
                            initial.copy(daysPerWeek = count, trainingDays = if (stillValid) trainDays.toSet() else emptySet()),
                        ).toList()
                    })

                    Step.DAY_PICKER -> {
                        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                        val most = minOf(days, 7)
                        val least = WeekSchedule.minDaysFor(days)
                        Text(
                            if (least == most) "Pick $most days." else "Pick $least to $most days.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        (1..7).chunked(4).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                row.forEach { d ->
                                    val on = d in trainDays
                                    Tile(names[d - 1], if (on) "Train" else "Off", on, Modifier.weight(1f), multi = true) {
                                        trainDays = if (on) trainDays - d else if (trainDays.size < most) trainDays + d else trainDays
                                    }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (days > 7) {
                            Text(
                                "With $days workouts a week, ${days - trainDays.size.coerceAtLeast(1)} of your days get two workouts, one morning and one evening.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Step.DIFFICULTY -> {
                        Option("Gentle", "Low-load moves, bodyweight and light weights", difficulty == 0) {
                            difficultyChoice = 0
                            answered = current
                        }
                        Option("Steady", "A mix of bodyweight and light-to-moderate weights", difficulty == 1) {
                            difficultyChoice = 1
                            answered = current
                        }
                        Option("Challenging", "Gym-style lifts, 3 sets, heavier owned weights", difficulty == 2) {
                            difficultyChoice = 2
                            answered = current
                        }
                        Option("Advanced", "Barbell and heavy compound lifts, 4 sets", difficulty == 3) {
                            difficultyChoice = 3
                            answered = current
                        }
                    }

                    Step.WORKOUT_STYLE -> {
                        Option("Balanced mix", "Well-rounded mix of strength, core, balance and mobility", workoutStyle == WorkoutStyle.BALANCED) {
                            workoutStyle = WorkoutStyle.BALANCED
                            answered = current
                        }
                        Option("Strength focus", "Prioritize compound pushing, pulling and leg strength", workoutStyle == WorkoutStyle.STRENGTH) {
                            workoutStyle = WorkoutStyle.STRENGTH
                            answered = current
                        }
                        Option("Full body", "Train lower body, push, pull and core every session", workoutStyle == WorkoutStyle.FULL_BODY) {
                            workoutStyle = WorkoutStyle.FULL_BODY
                            answered = current
                        }
                        Option("Upper & lower split", "Alternate focused upper body and lower body days", workoutStyle == WorkoutStyle.UPPER_LOWER) {
                            workoutStyle = WorkoutStyle.UPPER_LOWER
                            answered = current
                        }
                        Option("Core & mobility", "Extra focus on core control, balance and joint ease", workoutStyle == WorkoutStyle.CORE_MOBILITY) {
                            workoutStyle = WorkoutStyle.CORE_MOBILITY
                            answered = current
                        }
                        Option("Cardio & conditioning", "Blend steady cardio with strength and core work", workoutStyle == WorkoutStyle.CARDIO_CONDITIONING) {
                            workoutStyle = WorkoutStyle.CARDIO_CONDITIONING
                            answered = current
                        }
                    }

                    Step.MINUTES -> {
                        presetMinutes.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                row.forEach { m ->
                                    Tile("$m", "minutes", minutes == m && !showCustomMin, Modifier.weight(1f)) {
                                        minutes = m
                                        showCustomMin = false
                                        answered = current
                                    }
                                }
                            }
                        }
                        TextButton(
                            onClick = { showCustomMin = !showCustomMin },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Another length") }
                        if (showCustomMin) {
                            OutlinedTextField(
                                value = customMinText,
                                onValueChange = { value ->
                                    customMinText = value.filter { it.isDigit() }.take(3)
                                    customMinText.toIntOrNull()?.takeIf { it in 5..120 }?.let { minutes = it }
                                },
                                label = { Text("Minutes (5 to 120)") },
                                isError = customMinutesInvalid,
                                supportingText = {
                                    Text(
                                        if (customMinutesInvalid) "Enter a length between 5 and 120 minutes."
                                        else "Your sessions: $minutes minutes",
                                    )
                                },
                                shape = MaterialTheme.shapes.small,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Step.HEALTH -> {
                        Option("Bone density or osteoporosis", "Spine-neutral, low-impact moves", bone, multi = true) { bone = !bone }
                        Option("Pelvic floor symptoms", "Light effort and steady exhale cues", pelvic, multi = true) { pelvic = !pelvic }
                        Option("Heart or blood pressure concern", "Needs clinician clearance", cardio, multi = true) { cardio = !cardio }
                        Option("Sensitive or painful joints", "Choose which ones next", jointPainOpen, multi = true) { jointPainOpen = !jointPainOpen }
                        Option("None of these", null, !bone && !pelvic && !cardio && !jointPainOpen, multi = true) {
                            bone = false
                            pelvic = false
                            cardio = false
                            jointPainOpen = false
                        }
                        TextButton(
                            onClick = { showGuidance = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Read research & medical guidance") }
                    }

                    Step.BONE_CLEARANCE -> {
                        Option("Yes, I'm cleared", null, boneCleared) { boneCleared = true }
                        Option("Not yet", null, !boneCleared) { boneCleared = false }
                    }

                    Step.HEART_CLEARANCE -> {
                        Option("Yes, I'm cleared", null, cardioCleared) { cardioCleared = true }
                        Option("Not yet", "You can still preview your plan", !cardioCleared) { cardioCleared = false }
                    }

                    Step.JOINTS -> {
                        Joint.entries.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                                row.forEach { joint ->
                                    Tile(label(joint), null, joint in joints, Modifier.weight(1f), multi = true) {
                                        joints = if (joint in joints) joints - joint else joints + joint
                                    }
                                }
                            }
                        }
                        if (joints.isEmpty()) {
                            Text(
                                "Pick at least one sensitive joint, or go back to uncheck sensitive joints.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Step.EQUIPMENT -> {
                        EquipKind.entries.forEach { kind ->
                            Option(kind.title, kind.subtitle, kind in selectedEquip, multi = true) {
                                selectedEquip = if (kind in selectedEquip) selectedEquip - kind else selectedEquip + kind
                            }
                        }
                        Option("Nothing, just my body", "Bodyweight exercises only", selectedEquip.isEmpty(), multi = true) {
                            selectedEquip = emptyList()
                        }
                    }

                    Step.UNIT -> WeightUnit.entries.forEach { u ->
                        Option(label(u), null, unit == u) {
                            unit = u
                            answered = current
                        }
                    }

                    Step.DUMBBELL_WEIGHTS -> WeightPicker(unit, dumbbells, showPairToggle = true, defaultPair = true) {
                        dumbbells = it
                    }

                    Step.KETTLEBELL_WEIGHTS -> WeightPicker(unit, kettlebells, showPairToggle = true, defaultPair = false) {
                        kettlebells = it
                    }

                    Step.BAND_STRENGTHS -> BandStrength.entries.forEach { band ->
                        Option(label(band), null, band in bands, multi = true) {
                            bands = if (band in bands) bands - band else bands + band
                        }
                    }

                    Step.EQUIPMENT_PREFERENCE -> {
                        Option("Balanced mix", "Blend bodyweight and your owned equipment", equipmentPreference == EquipmentPreference.BALANCED) {
                            equipmentPreference = EquipmentPreference.BALANCED
                            answered = current
                        }
                        Option("More equipment", "Favor dumbbells, kettlebells, bands, barbell, and home gym whenever available", equipmentPreference == EquipmentPreference.MORE_EQUIPMENT) {
                            equipmentPreference = EquipmentPreference.MORE_EQUIPMENT
                            answered = current
                        }
                        Option("More dumbbells", "Build more of your session around dumbbells", equipmentPreference == EquipmentPreference.MORE_DUMBBELLS) {
                            equipmentPreference = EquipmentPreference.MORE_DUMBBELLS
                            answered = current
                        }
                        Option("More kettlebells", "Build more of your session around kettlebells", equipmentPreference == EquipmentPreference.MORE_KETTLEBELLS) {
                            equipmentPreference = EquipmentPreference.MORE_KETTLEBELLS
                            answered = current
                        }
                        Option("Mostly bodyweight", "Keep most moves equipment-free even if you own gear", equipmentPreference == EquipmentPreference.MOSTLY_BODYWEIGHT) {
                            equipmentPreference = EquipmentPreference.MOSTLY_BODYWEIGHT
                            answered = current
                        }
                        if (equipmentPreference == EquipmentPreference.MORE_DUMBBELLS && EquipKind.DUMBBELLS !in selectedEquip) {
                            Text(
                                "Go back to select dumbbells, or add them later in Profile to unlock more dumbbell moves.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (equipmentPreference == EquipmentPreference.MORE_KETTLEBELLS && EquipKind.KETTLEBELLS !in selectedEquip) {
                            Text(
                                "Go back to select kettlebells, or add them later in Profile to unlock more kettlebell moves.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Step.NAME -> OnboardingNameCard(personName) { personName = it.take(80) }
                    Step.AGE -> OnboardingWheel("age", 18..110, ageDraft, { "$it years" }) { ageDraft = it }
                    Step.HEIGHT -> {
                        SegmentedPillBar(
                            listOf("Feet & inches", "Centimeters"),
                            if (heightInInches) 0 else 1,
                            onSelect = { heightInInches = it == 0 },
                        )
                        key(heightInInches) {
                            if (heightInInches) {
                                OnboardingWheel(
                                    "height",
                                    36..98,
                                    (heightDraft / 2.54).roundToInt(),
                                    { "${it / 12} ft ${it % 12} in" },
                                ) { heightDraft = (it * 2.54).roundToInt() }
                            } else {
                                OnboardingWheel("height", 90..250, heightDraft, { "$it cm" }) { heightDraft = it }
                            }
                        }
                    }

                    Step.BODY_WEIGHT -> {
                        val weightUnit = bodyWeightUnit ?: unit
                        SegmentedPillBar(
                            listOf("Pounds", "Kilograms"),
                            weightUnit.ordinal,
                            onSelect = { bodyWeightUnit = WeightUnit.entries[it] },
                        )
                        key(weightUnit) {
                            val minimum = ceil(weightUnit.fromGrams(25_000) * 2).toInt()
                            val maximum = floor(weightUnit.fromGrams(400_000) * 2).toInt()
                            val formatter = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 } }
                            OnboardingWheel(
                                "body weight",
                                minimum..maximum,
                                (weightUnit.fromGrams(weightDraft) * 2).roundToInt(),
                                { "${formatter.format(it / 2.0)} ${weightUnit.suffix}" },
                            ) {
                                weightDraft = weightUnit.toGrams(it / 2.0)
                            }
                        }
                    }

                    Step.STRENGTH -> StrengthSetupFields(strengthSetup, includeBodyWeight = false)

                    Step.REVIEW -> {
                        fun edit(target: Step) {
                            editFrom = target
                            step = target
                        }
                        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                        val difficultyName = listOf("Gentle", "Steady", "Challenging", "Advanced")[difficulty.coerceIn(0, 3)]
                        val homeGymStackCount = initial.equipment.machineLoads[Machine.HOME_GYM]?.size ?: 0
                        val equipmentSummary = if (selectedEquip.isEmpty()) {
                            "Just my body"
                        } else {
                            selectedEquip.joinToString(", ") { kind ->
                                when (kind) {
                                    EquipKind.HOME_GYM -> if (homeGymStackCount > 0) {
                                        "${kind.title} ($homeGymStackCount stack weights)"
                                    } else {
                                        "${kind.title} (default stack)"
                                    }
                                    EquipKind.DUMBBELLS -> if (dumbbells.isNotEmpty()) "${kind.title} (${dumbbells.size})" else kind.title
                                    EquipKind.KETTLEBELLS -> if (kettlebells.isNotEmpty()) "${kind.title} (${kettlebells.size})" else kind.title
                                    EquipKind.BANDS -> if (bands.isNotEmpty()) "${kind.title} (${bands.size})" else kind.title
                                    else -> kind.title
                                }
                            }
                        }
                        val hasWeightedGear = selectedEquip.any { kind ->
                            kind == EquipKind.DUMBBELLS || kind == EquipKind.KETTLEBELLS ||
                                kind == EquipKind.BARBELL || kind == EquipKind.HOME_GYM
                        }
                        val strengthCount = strengthSetup.strengthProfile(initial.strength).reported.size
                        val strengthText = if (strengthCount > 0) "$strengthCount saved" else "Estimated automatically"

                        SectionHeader("Training")
                        ReviewRow("Experience", label(experience)) { edit(Step.EXPERIENCE) }
                        ReviewRow("Schedule", "$days a week · " + trainDays.sorted().joinToString(", ") { names[it - 1] }) {
                            edit(Step.DAYS)
                        }
                        ReviewRow("Session length", "$minutes minutes") { edit(Step.MINUTES) }
                        ReviewRow("Difficulty", difficultyName) { edit(Step.DIFFICULTY) }
                        ReviewRow("Focus", label(workoutStyle)) { edit(Step.WORKOUT_STYLE) }

                        Spacer(Modifier.height(Space.xs))
                        SectionHeader("Health & comfort")
                        ReviewRow(
                            "Working around",
                            listOfNotNull(
                                "Bone density".takeIf { bone },
                                "Pelvic floor".takeIf { pelvic },
                                "Heart or blood pressure".takeIf { cardio },
                                joints.joinToString(", ") { label(it) }.takeIf { jointPainOpen && it.isNotEmpty() },
                            ).joinToString(", ").ifEmpty { "Nothing" },
                        ) { edit(Step.HEALTH) }
                        if (cardio && !cardioCleared) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            ) {
                                Text(
                                    "Workouts stay locked until a clinician clears you. You can still preview your plan.",
                                    modifier = Modifier.padding(Space.sm),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        Spacer(Modifier.height(Space.xs))
                        SectionHeader("Equipment")
                        ReviewRow("Equipment", equipmentSummary) { edit(Step.EQUIPMENT) }
                        if (hasWeightedGear) {
                            ReviewRow("Weight unit", label(unit)) { edit(Step.UNIT) }
                        }
                        if (selectedEquip.isNotEmpty()) {
                            ReviewRow("Equipment preference", label(equipmentPreference)) { edit(Step.EQUIPMENT_PREFERENCE) }
                        }

                        Spacer(Modifier.height(Space.xs))
                        SectionHeader("About you & strength")
                        ReviewRow("Age", personAge?.let { "$it years" } ?: "Skipped") { edit(Step.AGE) }
                        ReviewRow("Height", personHeight?.let { "$it cm" } ?: "Skipped") { edit(Step.HEIGHT) }
                        ReviewRow(
                            "Body weight",
                            personWeight?.let { "${inputWeight(it, unit)} ${unit.suffix}" } ?: "Skipped",
                        ) { edit(Step.BODY_WEIGHT) }
                        ReviewRow("Strength baseline", strengthText) { edit(Step.STRENGTH) }

                        Spacer(Modifier.height(Space.xs))
                        SectionHeader("Audio coaching")
                        AppCard {
                            Toggle("Voice cues during workouts", voiceEnabled) { voiceEnabled = it }
                            Text(
                                "Reads warm-ups, rep counts, rest warnings, and next exercises aloud through earbuds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (!WindowInsets.isImeVisible) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.lg, vertical = if (short) Space.xs else Space.md),
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (personalStep) {
                    TextButton(
                        onClick = { advance(skip = true) },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Skip") }
                }
                PrimaryButton(
                    text = when {
                        busy -> "Saving..."
                        last -> "Start my plan"
                        editing -> "Done"
                        step in Step.AGE..Step.BODY_WEIGHT -> "Use this value"
                        else -> "Continue"
                    },
                    enabled = !busy &&
                        (step != Step.JOINTS || joints.isNotEmpty()) &&
                        (step != Step.DAY_PICKER || dayCountOk) &&
                        (step != Step.MINUTES || !customMinutesInvalid) &&
                        (step != Step.STRENGTH || strengthSetup.valid(includeBodyWeight = false)),
                    onClick = { advance() },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** One line of the final summary. Tapping it reopens that question. */
@Composable
private fun ReviewRow(title: String, answer: String, onEdit: () -> Unit) {
    Surface(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(answer, style = MaterialTheme.typography.titleMedium)
            }
            Text("Edit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Full-width answer card. [multi] marks questions that accept several answers. */
@Composable
private fun Option(title: String, subtitle: String?, selected: Boolean, multi: Boolean = false, onClick: () -> Unit) {
    AnswerSurface(selected, multi, Modifier.fillMaxWidth(), onClick) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box(
                Modifier
                    .size(24.dp)
                    .clip(if (multi) MaterialTheme.shapes.extraSmall else CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    RhythmIcon(RhythmSymbol.CHECK, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

/** Compact answer for short values that sit side by side. */
@Composable
private fun Tile(
    title: String,
    caption: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    multi: Boolean = false,
    secondaryHighlight: Boolean = false,
    titleStyle: TextStyle? = null,
    onClick: () -> Unit,
) {
    AnswerSurface(selected, multi, modifier, onClick, secondaryHighlight = secondaryHighlight) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = Space.xxs, vertical = Space.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                title,
                textAlign = TextAlign.Center,
                style = titleStyle
                    ?: if (caption == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium,
            )
            caption?.let {
                Text(
                    it,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AnswerSurface(
    selected: Boolean,
    multi: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    secondaryHighlight: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val behavior = if (multi) {
        Modifier.toggleable(selected, role = Role.Checkbox) { onClick() }
    } else {
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    }
    val containerColor = when {
        selected -> MaterialTheme.colorScheme.primaryContainer
        secondaryHighlight -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = when {
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        secondaryHighlight -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary
        secondaryHighlight -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Surface(
        modifier = modifier.clip(shape).then(behavior),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightPicker(
    unit: WeightUnit,
    stock: List<WeightStock>,
    showPairToggle: Boolean,
    defaultPair: Boolean,
    onChange: (List<WeightStock>) -> Unit,
) {
    var pair by rememberSaveable { mutableStateOf(defaultPair) }
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val format = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 } }
    val presets = if (unit == WeightUnit.LB) {
        listOf(2, 3, 5, 8, 10, 12, 15, 20, 25, 30, 35, 40, 45, 50)
    } else {
        listOf(1, 2, 3, 4, 5, 6, 8, 10, 12, 14, 16, 20, 24)
    }
    // Owned weights outside the presets stay visible so they can be removed.
    val choices = (presets.map { unit.toGrams(it.toDouble()) } + stock.map { it.grams }).distinct().sorted()

    if (showPairToggle) {
        SegmentedPillBar(listOf("Pairs", "Single"), if (pair) 0 else 1, { pair = it == 0 })
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // At least three per row, each row filled edge to edge.
        val columns = ((maxWidth + Space.xs) / 112.dp).toInt().coerceAtLeast(3)
        val tileWidth = (maxWidth - Space.xs * (columns - 1)) / columns - 0.5.dp
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            choices.forEach { grams ->
                val owned = stock.firstOrNull { it.grams == grams }
                val weight = "${format.format(unit.fromGrams(grams))} ${unit.suffix}"
                val targetQty = if (pair) 2 else 1
                val matchesToggle = owned != null && owned.quantity == targetQty
                val ownedOtherQty = owned != null && owned.quantity != targetQty
                Tile(
                    title = weight,
                    caption = owned?.let {
                        when (it.quantity) {
                            1 -> "Single owned"
                            2 -> "Pair owned"
                            else -> "${it.quantity} owned"
                        }
                    },
                    titleStyle = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    selected = matchesToggle,
                    secondaryHighlight = ownedOtherQty,
                    modifier = Modifier.width(tileWidth),
                    multi = true,
                ) {
                    onChange(
                        if (owned != null && owned.quantity == targetQty) stock - owned
                        else stock.filterNot { it.grams == grams } + WeightStock(grams, targetQty),
                    )
                }
            }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { value -> text = value.filter { it.isDigit() || it == '.' || it == ',' }.take(6) },
            label = { Text("Other weight (${unit.suffix})") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        FilledTonalButton(
            onClick = {
                val grams = runCatching { parseWeight(text.replace(',', '.'), unit) }.getOrNull()
                if (grams != null) {
                    onChange(stock.filterNot { it.grams == grams } + WeightStock(grams, if (pair) 2 else 1))
                    text = ""
                    error = null
                } else {
                    error = "Enter a weight above 0, up to ${if (unit == WeightUnit.LB) "1100 lb" else "500 kg"}."
                }
            },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Add") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    if (stock.isEmpty()) {
        Text(
            "Nothing selected yet. Moves that need these weights will be left out.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
