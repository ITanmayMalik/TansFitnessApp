package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.domain.BandStrength
import com.alderrhythm.app.domain.CheckIn
import com.alderrhythm.app.domain.LoadKind
import com.alderrhythm.app.domain.Machine
import com.alderrhythm.app.domain.Prescription
import com.alderrhythm.app.domain.Profile
import com.alderrhythm.app.domain.SessionPhase
import com.alderrhythm.app.domain.SessionPlan
import com.alderrhythm.app.domain.Severity
import com.alderrhythm.app.domain.TargetUnit
import com.alderrhythm.app.domain.WeightUnit
import com.alderrhythm.app.domain.Workout
import com.alderrhythm.app.domain.WorkoutAdjustment
import com.alderrhythm.app.domain.target
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.CustomWorkoutResult
import com.alderrhythm.app.engine.MovementRole
import com.alderrhythm.app.engine.MuscleGroup
import com.alderrhythm.app.engine.effortFor
import com.alderrhythm.app.engine.muscles
import com.alderrhythm.app.engine.musclesFor
import com.alderrhythm.app.engine.plannedSeconds
import com.alderrhythm.app.engine.plannableMovementById
import com.alderrhythm.app.engine.requiresCardiovascularClearance
import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.targetMusclesLabel
import com.alderrhythm.app.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import kotlin.math.roundToInt

private enum class CustomStep { BUILD, PREVIEW }

private data class CustomRequest(
    val profile: Profile?,
    val chosen: Set<MuscleGroup>,
    val minutes: Int,
    val history: List<Workout>,
    val checkIn: CheckIn,
)

private val MINUTE_PRESETS = listOf(5, 10, 15, 20, 30, 45, 60)

private val UPPER_PRESET = setOf(
    MuscleGroup.CHEST,
    MuscleGroup.SHOULDERS,
    MuscleGroup.UPPER_BACK,
    MuscleGroup.LATS,
    MuscleGroup.BICEPS,
    MuscleGroup.TRICEPS,
)

private val LOWER_PRESET = setOf(
    MuscleGroup.QUADRICEPS,
    MuscleGroup.HAMSTRINGS,
    MuscleGroup.GLUTES,
    MuscleGroup.CALVES,
)

private val CORE_PRESET = setOf(
    MuscleGroup.ABDOMINALS,
    MuscleGroup.OBLIQUES,
    MuscleGroup.LOWER_BACK,
)

private val CHIP_GROUPS: List<Pair<String, List<MuscleGroup>>> = listOf(
    "Upper body" to listOf(
        MuscleGroup.NECK,
        MuscleGroup.TRAPS,
        MuscleGroup.SHOULDERS,
        MuscleGroup.CHEST,
        MuscleGroup.BICEPS,
        MuscleGroup.TRICEPS,
        MuscleGroup.FOREARMS,
        MuscleGroup.UPPER_BACK,
        MuscleGroup.LATS,
    ),
    "Core" to listOf(
        MuscleGroup.ABDOMINALS,
        MuscleGroup.OBLIQUES,
        MuscleGroup.LOWER_BACK,
    ),
    "Lower body" to listOf(
        MuscleGroup.GLUTES,
        MuscleGroup.ABDUCTORS,
        MuscleGroup.ADDUCTORS,
        MuscleGroup.QUADRICEPS,
        MuscleGroup.HAMSTRINGS,
        MuscleGroup.CALVES,
    ),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CustomWorkoutScreen(
    profile: Profile?,
    history: List<Workout>,
    engine: AlderPlanEngine,
    reducedMotion: Boolean,
    hasActiveDraft: Boolean,
    busy: Boolean,
    onBack: () -> Unit,
    onStartWorkout: (SessionPlan) -> Unit,
    initialMuscles: Set<String> = emptySet(),
    onResumeWorkout: (() -> Unit)? = null,
) {
    val startKeys = remember {
        ArrayList(initialMuscles.mapNotNull { MuscleGroup.fromKey(it)?.key }.distinct())
    }
    var selectedKeys by rememberSaveable { mutableStateOf(startKeys) }
    var minutes by rememberSaveable {
        mutableIntStateOf(profile?.minutesPerSession?.coerceIn(5, 120) ?: 20)
    }
    var showCustomMinutes by rememberSaveable { mutableStateOf(minutes !in MINUTE_PRESETS) }
    var customMinutesText by rememberSaveable { mutableStateOf(minutes.toString()) }
    var bodyViewTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Both, 1 = Front, 2 = Back
    var lighterToday by rememberSaveable { mutableStateOf(false) }
    var adjustmentName by rememberSaveable { mutableStateOf<String?>(null) }
    var stepName by rememberSaveable { mutableStateOf(CustomStep.BUILD.name) }
    var inspectedSlot by rememberSaveable { mutableIntStateOf(-1) }

    val chosenMuscles = remember(selectedKeys) {
        selectedKeys.mapNotNullTo(linkedSetOf(), MuscleGroup::fromKey)
    }
    val step = CustomStep.entries.firstOrNull { it.name == stepName } ?: CustomStep.BUILD
    val clearancePending = profile?.health?.requiresCardiovascularClearance() == true
    val harderAllowed = !lighterToday &&
        profile != null &&
        !profile.health.pelvicFloorSymptoms &&
        !profile.health.cardiovascularConcern
    val requestedAdjustment = adjustmentName?.let { name ->
        WorkoutAdjustment.entries.firstOrNull { it.name == name }
    }
    val effectiveAdjustment = requestedAdjustment?.takeIf {
        harderAllowed || (it != WorkoutAdjustment.HARDER && it != WorkoutAdjustment.HEAVIER_FEWER_REPS)
    }
    val checkIn = remember(lighterToday, effectiveAdjustment) {
        CheckIn(
            lowEnergy = if (lighterToday) Severity.MODERATE else Severity.NONE,
            adjustment = effectiveAdjustment,
        )
    }

    val request = remember(profile, chosenMuscles, minutes, history, checkIn) {
        CustomRequest(profile, chosenMuscles, minutes, history, checkIn)
    }
    var computedResult by remember { mutableStateOf<CustomWorkoutResult?>(null) }
    var computedRequest by remember { mutableStateOf<CustomRequest?>(null) }
    var computing by remember { mutableStateOf(false) }

    LaunchedEffect(request, engine) {
        val currentProfile = request.profile
        if (currentProfile == null || request.chosen.isEmpty() || currentProfile.health.requiresCardiovascularClearance()) {
            computedResult = null
            computedRequest = request
            computing = false
            return@LaunchedEffect
        }
        computing = true
        val built = withContext(Dispatchers.Default) {
            engine.customWorkout(currentProfile, request.chosen, request.minutes, request.history, request.checkIn)
        }
        coroutineContext.ensureActive()
        computedResult = built
        computedRequest = request
        computing = false
    }

    val isCurrentResult = computedRequest == request
    val currentResult = if (isCurrentResult) computedResult else null
    val currentPlan = currentResult?.plan

    fun toggleMuscle(key: String) {
        val canonical = MuscleGroup.fromKey(key)?.key ?: return
        val next = ArrayList(selectedKeys)
        if (canonical in next) next.remove(canonical) else next.add(canonical)
        selectedKeys = next
    }

    fun applyPreset(preset: Set<MuscleGroup>) {
        val keys = preset.map { it.key }
        val allSelected = keys.all { it in selectedKeys }
        selectedKeys = if (allSelected) {
            ArrayList(selectedKeys.filterNot { it in keys })
        } else {
            ArrayList((selectedKeys + keys).distinct())
        }
    }

    fun bumpMinutes(delta: Int) {
        val next = (minutes + delta).coerceIn(5, 120)
        minutes = next
        customMinutesText = next.toString()
        showCustomMinutes = next !in MINUTE_PRESETS
    }

    val showPreview = step == CustomStep.PREVIEW && currentPlan != null && profile != null
    BackHandler(enabled = showPreview) {
        inspectedSlot = -1
        stepName = CustomStep.BUILD.name
    }

    if (showPreview && currentPlan != null && profile != null) {
        val inspectedRx = currentPlan.exercises.getOrNull(inspectedSlot)
        if (inspectedRx != null) {
            val detailScroll = key(inspectedRx.exercise.id) { rememberScrollState() }
            ModalBottomSheet(
                onDismissRequest = { inspectedSlot = -1 },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                ExerciseDetailSheet(
                    rx = inspectedRx,
                    profile = profile,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.verticalScroll(detailScroll),
                    onClose = { inspectedSlot = -1 },
                )
            }
        }

        CustomWorkoutPreviewView(
            plan = currentPlan,
            result = currentResult,
            profile = profile,
            minutes = minutes,
            reducedMotion = reducedMotion,
            hasActiveDraft = hasActiveDraft,
            busy = busy,
            computing = computing,
            onBackToBuild = {
                inspectedSlot = -1
                stepName = CustomStep.BUILD.name
            },
            onAddMinutes = { bumpMinutes(10) },
            onInspect = { slot -> inspectedSlot = slot },
            onResumeWorkout = onResumeWorkout,
            onStart = { onStartWorkout(currentPlan) },
        )
    } else {
        CustomWorkoutBuildView(
            profile = profile,
            clearancePending = clearancePending,
            hasActiveDraft = hasActiveDraft,
            chosenMuscles = chosenMuscles,
            selectedKeySet = selectedKeys.toSet(),
            bodyViewTab = bodyViewTab,
            onBodyViewTab = { bodyViewTab = it },
            onToggleMuscle = ::toggleMuscle,
            onApplyPreset = ::applyPreset,
            onClearMuscles = { selectedKeys = ArrayList() },
            minutes = minutes,
            showCustomMinutes = showCustomMinutes,
            customMinutesText = customMinutesText,
            onSelectPresetMinutes = { preset ->
                minutes = preset
                customMinutesText = preset.toString()
                showCustomMinutes = false
            },
            onToggleCustomMinutes = { showCustomMinutes = !showCustomMinutes },
            onCustomMinutesChange = { raw ->
                val digits = raw.filter(Char::isDigit).take(3)
                customMinutesText = digits
                digits.toIntOrNull()?.takeIf { it in 5..120 }?.let { minutes = it }
            },
            lighterToday = lighterToday,
            onLighterChange = { lighterToday = it },
            harderAllowed = harderAllowed,
            effectiveAdjustment = effectiveAdjustment,
            onAdjustmentSelect = { adjustmentName = it?.name },
            computing = computing,
            result = currentResult,
            onAddMinutes = { bumpMinutes(10) },
            onBack = onBack,
            onResumeWorkout = onResumeWorkout,
            onPreview = {
                if (currentPlan != null && !computing) {
                    inspectedSlot = -1
                    stepName = CustomStep.PREVIEW.name
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomWorkoutBuildView(
    profile: Profile?,
    clearancePending: Boolean,
    hasActiveDraft: Boolean,
    chosenMuscles: Set<MuscleGroup>,
    selectedKeySet: Set<String>,
    bodyViewTab: Int,
    onBodyViewTab: (Int) -> Unit,
    onToggleMuscle: (String) -> Unit,
    onApplyPreset: (Set<MuscleGroup>) -> Unit,
    onClearMuscles: () -> Unit,
    minutes: Int,
    showCustomMinutes: Boolean,
    customMinutesText: String,
    onSelectPresetMinutes: (Int) -> Unit,
    onToggleCustomMinutes: () -> Unit,
    onCustomMinutesChange: (String) -> Unit,
    lighterToday: Boolean,
    onLighterChange: (Boolean) -> Unit,
    harderAllowed: Boolean,
    effectiveAdjustment: WorkoutAdjustment?,
    onAdjustmentSelect: (WorkoutAdjustment?) -> Unit,
    computing: Boolean,
    result: CustomWorkoutResult?,
    onAddMinutes: () -> Unit,
    onBack: () -> Unit,
    onResumeWorkout: (() -> Unit)?,
    onPreview: () -> Unit,
) {
    val sideways = isShortLandscape()
    val customMinutesError = remember(showCustomMinutes, customMinutesText) {
        if (!showCustomMinutes || customMinutesText.isEmpty()) null
        else {
            val parsed = customMinutesText.toIntOrNull()
            if (parsed == null || parsed !in 5..120) "Enter a length between 5 and 120 minutes." else null
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            SectionBack("Back", onBack)
            ScreenHeader(
                title = "Custom workout",
                subtitle = "Pick muscles on the body or chips below. Only exercises targeting those muscles are used.",
            )

            if (profile == null) {
                NoticeCard(
                    title = "Finish setup first",
                    body = "Save your profile so custom workouts match your equipment and joint comfort.",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            } else if (clearancePending) {
                NoticeCard(
                    title = "Clinician clearance pending",
                    body = "Custom workouts stay paused until you confirm clinician clearance in Profile.",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }

            if (hasActiveDraft) {
                NoticeCard(
                    title = "Workout in progress",
                    body = "You can preview a custom session now. Finish or end your active workout before starting a new one.",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    actionLabel = if (onResumeWorkout != null) "Resume active workout" else null,
                    onAction = onResumeWorkout,
                )
            }

            // Body figure card
            AppCard {
                SectionHeader(
                    title = "Target muscles",
                    trailing = {
                        if (chosenMuscles.isNotEmpty()) {
                            InfoPill("${chosenMuscles.size} selected")
                        }
                    },
                )
                SegmentedPillBar(
                    options = listOf("Both", "Front", "Back"),
                    selectedIndex = bodyViewTab,
                    onSelect = onBodyViewTab,
                )
                val mapModifier = if (sideways) Modifier.fillMaxWidth().height(260.dp) else Modifier.fillMaxWidth()
                when (bodyViewTab) {
                    1 -> Box(mapModifier, contentAlignment = Alignment.Center) {
                        BodyFigure(
                            side = BodySide.FRONT,
                            modifier = if (sideways) Modifier.height(260.dp) else Modifier.fillMaxWidth(0.62f),
                            selected = selectedKeySet,
                            onSelect = onToggleMuscle,
                            heatMap = false,
                        )
                    }
                    2 -> Box(mapModifier, contentAlignment = Alignment.Center) {
                        BodyFigure(
                            side = BodySide.BACK,
                            modifier = if (sideways) Modifier.height(260.dp) else Modifier.fillMaxWidth(0.62f),
                            selected = selectedKeySet,
                            onSelect = onToggleMuscle,
                            heatMap = false,
                        )
                    }
                    else -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        BodyMap(
                            modifier = if (sideways) Modifier.widthIn(max = 280.dp) else Modifier.fillMaxWidth(),
                            selected = selectedKeySet,
                            onSelect = onToggleMuscle,
                            heatMap = false,
                        )
                    }
                }
                if (chosenMuscles.isNotEmpty()) {
                    Text(
                        chosenMuscles.joinToString(", ") { tr(it.label) },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        translate = false,
                    )
                } else {
                    Text(
                        "Tap any muscle group on the figure or select chips below.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // Quick presets and grouped muscle chips
            AppCard {
                SectionHeader(
                    title = "Muscle chips",
                    trailing = if (chosenMuscles.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = onClearMuscles,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Clear all") }
                        }
                    } else null,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    SelectionChip(
                        selected = UPPER_PRESET.all { it in chosenMuscles },
                        onClick = { onApplyPreset(UPPER_PRESET) },
                        label = { Text("Upper body") },
                    )
                    SelectionChip(
                        selected = LOWER_PRESET.all { it in chosenMuscles },
                        onClick = { onApplyPreset(LOWER_PRESET) },
                        label = { Text("Lower body") },
                    )
                    SelectionChip(
                        selected = CORE_PRESET.all { it in chosenMuscles },
                        onClick = { onApplyPreset(CORE_PRESET) },
                        label = { Text("Core") },
                    )
                }
                CHIP_GROUPS.forEach { (groupTitle, muscles) ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        groupTitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        muscles.forEach { muscle ->
                            SelectionChip(
                                selected = muscle in chosenMuscles,
                                onClick = { onToggleMuscle(muscle.key) },
                                label = { Text(muscle.label) },
                            )
                        }
                    }
                }
            }

            // Session length
            AppCard {
                SectionHeader(
                    title = "Session length",
                    trailing = { InfoPill("$minutes min") },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    MINUTE_PRESETS.forEach { preset ->
                        SelectionChip(
                            selected = !showCustomMinutes && minutes == preset,
                            onClick = { onSelectPresetMinutes(preset) },
                            label = { Text("$preset min") },
                        )
                    }
                    SelectionChip(
                        selected = showCustomMinutes,
                        onClick = onToggleCustomMinutes,
                        label = { Text("Custom") },
                    )
                }
                if (showCustomMinutes) {
                    OutlinedTextField(
                        value = customMinutesText,
                        onValueChange = onCustomMinutesChange,
                        label = { Text("Minutes (5 to 120)") },
                        isError = customMinutesError != null,
                        supportingText = customMinutesError?.let { msg -> { Text(msg) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Feeling / pace adjustments
            AppCard {
                SectionHeader(title = "Pace and feel")
                Toggle("Lighter session today", lighterToday, onLighterChange)
                Text(
                    "Adjust sets, reps, or weight before you begin.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    SelectionChip(
                        selected = effectiveAdjustment == null,
                        onClick = { onAdjustmentSelect(null) },
                        label = { Text("Standard") },
                    )
                    SelectionChip(
                        selected = effectiveAdjustment == WorkoutAdjustment.EASIER,
                        onClick = { onAdjustmentSelect(WorkoutAdjustment.EASIER) },
                        label = { Text("Easier") },
                    )
                    SelectionChip(
                        selected = effectiveAdjustment == WorkoutAdjustment.LIGHTER_MORE_REPS,
                        onClick = { onAdjustmentSelect(WorkoutAdjustment.LIGHTER_MORE_REPS) },
                        label = { Text("Lighter, more reps") },
                    )
                    if (harderAllowed) {
                        SelectionChip(
                            selected = effectiveAdjustment == WorkoutAdjustment.HEAVIER_FEWER_REPS,
                            onClick = { onAdjustmentSelect(WorkoutAdjustment.HEAVIER_FEWER_REPS) },
                            label = { Text("Heavier, fewer reps") },
                        )
                        SelectionChip(
                            selected = effectiveAdjustment == WorkoutAdjustment.HARDER,
                            onClick = { onAdjustmentSelect(WorkoutAdjustment.HARDER) },
                            label = { Text("Harder") },
                        )
                    }
                }
                if (!harderAllowed && profile != null) {
                    Text(
                        when {
                            lighterToday -> "Harder options are hidden while lighter session is turned on."
                            profile.health.cardiovascularConcern -> "Harder options are turned off based on your heart or blood pressure preference."
                            else -> "Harder options are turned off based on your pelvic floor preference."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // Live generation feedback
            if (chosenMuscles.isNotEmpty() && profile != null && !clearancePending) {
                if (computing) {
                    AppCard {
                        Text(
                            "Building workout for your equipment and joint comfort...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                } else if (result != null) {
                    if (result.uncoverable.isNotEmpty()) {
                        val names = result.uncoverable.joinToString(", ") { tr(it.label) }
                        NoticeCard(
                            title = "No matching exercise available",
                            body = "No exercise fits your current equipment, joints, or health settings for: $names.",
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    if (result.outOfTime.isNotEmpty()) {
                        val names = result.outOfTime.joinToString(", ") { tr(it.label) }
                        NoticeCard(
                            title = "Not enough time for every muscle",
                            body = "In $minutes min, there is not enough room for: $names.",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            actionLabel = if (minutes < 120) "Add 10 min" else null,
                            onAction = if (minutes < 120) onAddMinutes else null,
                        )
                    }
                    if (result.plan == null && result.uncoverable.isEmpty() && result.outOfTime.isEmpty()) {
                        NoticeCard(
                            title = "No workout could be built",
                            body = "Try adding more time or selecting a different muscle group.",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Spacer(Modifier.height(Space.xs))
        }

        // Sticky bottom action bar
        Surface(
            tonalElevation = 2.dp,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Space.md, vertical = if (sideways) Space.xs else Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                val plan = result?.plan
                val summary = when {
                    profile == null -> "Complete setup to build a workout."
                    clearancePending -> "Clinician clearance required before starting."
                    chosenMuscles.isEmpty() -> "Pick at least one muscle to start."
                    computing -> "Checking matching exercises..."
                    plan != null -> {
                        val estMin = ((plan.exercises.plannedSeconds() + 59) / 60).coerceAtLeast(1)
                        val count = plan.exercises.size
                        "$estMin min · $count ${if (count == 1) "exercise" else "exercises"} ready"
                    }
                    else -> "Adjust muscles, time, or equipment to build a workout."
                }
                Text(
                    summary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                PrimaryButton(
                    text = "Preview workout",
                    onClick = onPreview,
                    enabled = plan != null && !computing && !clearancePending && profile != null,
                )
            }
        }
    }
}

@Composable
private fun CustomWorkoutPreviewView(
    plan: SessionPlan,
    result: CustomWorkoutResult?,
    profile: Profile,
    minutes: Int,
    reducedMotion: Boolean,
    hasActiveDraft: Boolean,
    busy: Boolean,
    computing: Boolean,
    onBackToBuild: () -> Unit,
    onAddMinutes: () -> Unit,
    onInspect: (Int) -> Unit,
    onResumeWorkout: (() -> Unit)?,
    onStart: () -> Unit,
) {
    val sideways = isShortLandscape()
    val estimatedMinutes = remember(plan) {
        ((plan.exercises.plannedSeconds() + 59) / 60).coerceAtLeast(1)
    }
    val averageEffort = remember(plan, profile) {
        val main = plan.exercises.filter { roleFor(it) == MovementRole.MAIN }
        val pool = main.ifEmpty { plan.exercises }
        if (pool.isEmpty()) 1 else pool.map { profile.effortFor(it) }.average().roundToInt().coerceIn(1, 5)
    }
    val musclesWorked = remember(plan) { plan.muscles(includeWarmUpAndCoolDown = false) }
    val getReadyItems = remember(plan, profile.unit) { buildGetReadyItems(plan, profile.unit) }
    val grouped = remember(plan) {
        val indexed = plan.exercises.withIndex().toList()
        listOf(
            "Warm-up" to indexed.filter { roleFor(it.value) == MovementRole.WARM_UP },
            "Main workout" to indexed.filter { roleFor(it.value) == MovementRole.MAIN },
            "Cool-down" to indexed.filter { roleFor(it.value) == MovementRole.COOL_DOWN },
        ).filter { it.second.isNotEmpty() }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            SectionBack("Edit workout", onBackToBuild)
            ScreenHeader(
                title = "Custom workout",
                subtitle = if (musclesWorked.primary.isNotEmpty()) {
                    "Targeting " + musclesWorked.primary.joinToString(", ") { tr(it.label) }
                } else {
                    "Review your plan before you start."
                },
            )

            // Hero summary card
            AppCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    StatTile("$estimatedMinutes min", "Duration", Modifier.weight(1f))
                    StatTile("${plan.exercises.size}", "Exercises", Modifier.weight(1f))
                    StatTile("$averageEffort / 5", "Effort", Modifier.weight(1f))
                }
                EffortMeter(averageEffort)
                if (musclesWorked.secondary.isNotEmpty()) {
                    Text(
                        "Also works: " + musclesWorked.secondary.joinToString(", ") { tr(it.label) },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        translate = false,
                    )
                }
            }

            if (plan.lighter) {
                NoticeCard(
                    title = "Lighter pace applied",
                    body = "Sets and intensity are scaled down based on your selection for today.",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            if (result != null && result.uncoverable.isNotEmpty()) {
                val names = result.uncoverable.joinToString(", ") { tr(it.label) }
                NoticeCard(
                    title = "Skipped muscles",
                    body = "No safe matching exercise fits your equipment and joints for: $names.",
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }

            if (result != null && result.outOfTime.isNotEmpty()) {
                val names = result.outOfTime.joinToString(", ") { tr(it.label) }
                NoticeCard(
                    title = "Left out for time",
                    body = "There was not enough room in $minutes min for: $names.",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    actionLabel = if (minutes < 120) "Add 10 min" else null,
                    onAction = if (minutes < 120) onAddMinutes else null,
                )
            }

            if (hasActiveDraft) {
                NoticeCard(
                    title = "Workout in progress",
                    body = "Finish or end your active workout before starting this custom session.",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    actionLabel = if (onResumeWorkout != null) "Resume active workout" else null,
                    onAction = onResumeWorkout,
                )
            }

            // Get ready equipment checklist
            AppCard {
                SectionHeader(title = "Get ready")
                if (getReadyItems.isEmpty()) {
                    Text(
                        "No equipment needed: just a clear floor space.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Text(
                        "Set these out before you press start:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        getReadyItems.forEach { item ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RhythmIcon(
                                    RhythmSymbol.CHECK,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    item,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    translate = false,
                                )
                            }
                        }
                    }
                }
            }

            // Grouped exercises
            grouped.forEach { (sectionTitle, items) ->
                SectionHeader(
                    title = sectionTitle,
                    trailing = { InfoPill("${items.size}") },
                )
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    items.forEach { (slot, rx) ->
                        CustomExerciseCard(
                            rx = rx,
                            profile = profile,
                            reducedMotion = reducedMotion,
                            animate = slot < 2,
                            onClick = { onInspect(slot) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(Space.xs))
        }

        // Sticky start bar
        Surface(
            tonalElevation = 2.dp,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Space.md, vertical = if (sideways) Space.xs else Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                PrimaryButton(
                    text = when {
                        busy -> "Starting..."
                        hasActiveDraft -> "Workout in progress"
                        else -> "Start workout"
                    },
                    onClick = onStart,
                    enabled = !busy && !hasActiveDraft && !computing,
                )
            }
        }
    }
}

@Composable
private fun CustomExerciseCard(
    rx: Prescription,
    profile: Profile,
    reducedMotion: Boolean,
    animate: Boolean,
    onClick: () -> Unit,
) {
    val effort = remember(rx, profile) { profile.effortFor(rx) }
    val rxUnit = if (rx.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
    val prescriptionHeadline = "${rx.sets} x ${rx.target()} $rxUnit"
    val loadText = remember(rx.load, profile.unit) { loadLabel(rx.load, profile.unit) }
    val hasDemo = remember(rx.exercise.id, rx.exercise.name) {
        CoachCatalog.findExact(rx.exercise.id, rx.exercise.name) != null
    }

    AppCard(onClick = onClick) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasDemo) {
                AnimatedCoachThumbnail(
                    exerciseId = rx.exercise.id,
                    exerciseName = rx.exercise.name,
                    reducedMotion = reducedMotion,
                    animate = animate,
                    modifier = Modifier.size(64.dp),
                )
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Space.xxs),
            ) {
                Text(
                    targetMusclesLabel(rx.exercise),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    rx.exercise.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    prescriptionHeadline,
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
                Text(
                    loadText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    translate = false,
                )
            }
            RhythmIcon(
                RhythmSymbol.NEXT,
                modifier = Modifier
                    .size(20.dp)
                    .semantics { contentDescription = tr("Open exercise details") },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EffortMeter(effort)
            val rest = rx.restSeconds
            if (rx.sets > 1 && rest != null && rest > 0) {
                Text(
                    "$rest sec rest",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseDetailSheet(
    rx: Prescription,
    profile: Profile,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
) {
    val muscles = remember(rx.exercise.id) { musclesFor(rx.exercise) }
    val rxUnit = if (rx.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
    val effort = remember(rx, profile) { profile.effortFor(rx) }
    val hasDemo = remember(rx.exercise.id, rx.exercise.name) {
        CoachCatalog.findExact(rx.exercise.id, rx.exercise.name) != null
    }

    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Space.md)
            .padding(bottom = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Text(
            rx.exercise.name,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineMedium,
        )
        if (hasDemo) {
            AnimatedCoachCard(
                exerciseId = rx.exercise.id,
                exerciseName = rx.exercise.name,
                reducedMotion = reducedMotion,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            StatTile("${rx.sets} x ${rx.target()} $rxUnit", "Target", Modifier.weight(1f))
            StatTile(
                if (rx.sets > 1 && rx.restSeconds != null) "${rx.restSeconds} s" else "Single set",
                "Rest",
                Modifier.weight(1f),
            )
        }
        EffortMeter(effort)
        Text(
            loadLabel(rx.load, profile.unit),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            translate = false,
        )
        if (muscles != null && muscles.primary.isNotEmpty()) {
            Text(
                "Primary muscles",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                muscles.primary.forEach { InfoPill(it.label) }
            }
        }
        if (muscles != null && muscles.secondary.isNotEmpty()) {
            Text(
                "Secondary muscles",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                muscles.secondary.forEach { InfoPill(it.label) }
            }
        }
        Text(
            "How to do it",
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            rx.exercise.directions,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        PrimaryButton(text = "Close", onClick = onClose)
    }
}

@Composable
private fun NoticeCard(
    title: String,
    body: String,
    containerColor: Color,
    contentColor: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = Space.xs),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(actionLabel, color = contentColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun roleFor(rx: Prescription): MovementRole {
    plannableMovementById(rx.exercise.id)?.role?.let { return it }
    return when (sessionPhase(rx.exercise)) {
        SessionPhase.WARM_UP -> MovementRole.WARM_UP
        SessionPhase.COOL_DOWN -> MovementRole.COOL_DOWN
        else -> MovementRole.MAIN
    }
}

private fun buildGetReadyItems(plan: SessionPlan, unit: WeightUnit): List<String> {
    val formatter = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }
    fun fmtWeight(grams: Int): String = "${formatter.format(unit.fromGrams(grams))} ${unit.suffix}"

    val dumbbells = linkedSetOf<Pair<Int, Int>>()
    val kettlebells = linkedSetOf<Pair<Int, Int>>()
    val barbells = sortedSetOf<Int>()
    val bands = linkedSetOf<BandStrength>()
    val homeGymLoads = sortedSetOf<Int>()
    val otherMachines = linkedSetOf<Machine>()
    var needsBench = false

    plan.exercises.forEach { rx ->
        if (plannableMovementById(rx.exercise.id)?.requiresBench == true) {
            needsBench = true
        }
        val load = rx.load
        when (load.kind) {
            LoadKind.DUMBBELL -> load.grams?.let { dumbbells += it to load.pieces.coerceAtLeast(1) }
            LoadKind.KETTLEBELL -> load.grams?.let { kettlebells += it to load.pieces.coerceAtLeast(1) }
            LoadKind.BARBELL -> load.grams?.let { barbells += it }
            LoadKind.BAND -> load.band?.let { bands += it }
            LoadKind.MACHINE -> {
                val machine = load.machine
                if (machine == Machine.HOME_GYM) {
                    load.grams?.let { homeGymLoads += it }
                } else if (machine != null) {
                    otherMachines += machine
                }
            }
            LoadKind.BODYWEIGHT -> Unit
        }
    }

    return buildList {
        dumbbells.sortedWith(compareBy({ it.first }, { it.second })).forEach { (grams, pieces) ->
            val word = if (pieces == 1) "dumbbell" else "dumbbells"
            add("${pieces}x ${fmtWeight(grams)} $word")
        }
        kettlebells.sortedWith(compareBy({ it.first }, { it.second })).forEach { (grams, pieces) ->
            val word = if (pieces == 1) "kettlebell" else "kettlebells"
            add("${pieces}x ${fmtWeight(grams)} $word")
        }
        barbells.forEach { grams ->
            add("Barbell set to ${fmtWeight(grams)} total")
        }
        bands.sortedBy { it.ordinal }.forEach { band ->
            add("${label(band)} resistance band")
        }
        if (homeGymLoads.isNotEmpty()) {
            add("Home gym pin settings: " + homeGymLoads.joinToString(", ") { fmtWeight(it) })
        }
        otherMachines.forEach { machine ->
            add(label(machine))
        }
        if (needsBench) {
            add("Sturdy bench")
        }
    }
}
