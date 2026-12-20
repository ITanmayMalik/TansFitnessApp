@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.R
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.gradualWeeklyMinutesGoal
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private enum class OnboardingStep(val title: String) {
    WELCOME("Welcome"),
    PACE("Your pace"),
    HEALTH("Health & comfort"),
    EQUIPMENT("Home equipment"),
    READY("Your plan"),
}

private val onboardingProfileSaver = Saver<Profile, String>(
    save = { Json.encodeToString(it) },
    restore = { Json.decodeFromString<Profile>(it) },
)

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
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var profile by rememberSaveable(initial, stateSaver = onboardingProfileSaver) { mutableStateOf(initial) }
    var restSeconds by rememberSaveable(initialRest) { mutableIntStateOf(initialRest.coerceIn(15, 120)) }
    var reducedMotion by rememberSaveable(initialReducedMotion) { mutableStateOf(initialReducedMotion) }
    var dumbbells by rememberSaveable(initial) { mutableStateOf(stockText(initial.equipment.dumbbells, initial.unit)) }
    var kettlebells by rememberSaveable(initial) { mutableStateOf(stockText(initial.equipment.kettlebells, initial.unit)) }
    var plates by rememberSaveable(initial) { mutableStateOf(stockText(initial.equipment.plates, initial.unit)) }
    var bar by rememberSaveable(initial) { mutableStateOf(initial.equipment.barbellGrams?.let { inputWeight(it, initial.unit) }.orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var showSources by remember { mutableStateOf(false) }

    val step = OnboardingStep.entries[stepIndex]
    BackHandler(enabled = stepIndex > 0 || onCancel != null) {
        if (stepIndex > 0) {
            error = null
            stepIndex--
        } else {
            onCancel?.invoke()
        }
    }

    fun switchUnit(target: WeightUnit) {
        val from = profile.unit
        if (from == target) return
        dumbbells = convertWeights(dumbbells, from, target, counted = true)
        kettlebells = convertWeights(kettlebells, from, target, counted = true)
        plates = convertWeights(plates, from, target, counted = true)
        bar = convertWeights(bar, from, target)
        profile = profile.copy(unit = target)
    }

    fun buildEquipment(): Result<Equipment> = runCatching {
        val unit = profile.unit
        profile.equipment.copy(
            dumbbells = parseStock(dumbbells, unit),
            kettlebells = parseStock(kettlebells, unit),
            barbellGrams = bar.takeIf(String::isNotBlank)?.let { parseWeight(it, unit) },
            plates = parseStock(plates, unit),
        )
    }

    fun advance() {
        error = null
        if (step == OnboardingStep.EQUIPMENT) {
            val eq = buildEquipment()
            if (eq.isFailure) {
                error = "Check your weights and counts (e.g. 5:2 for two 5 ${profile.unit.suffix} weights)."
                return
            }
            profile = profile.copy(equipment = eq.getOrThrow())
        }
        if (stepIndex < OnboardingStep.entries.lastIndex) {
            stepIndex++
        } else {
            val finalEq = buildEquipment().getOrElse { profile.equipment }
            onComplete(profile.copy(equipment = finalEq), restSeconds.coerceIn(15, 120), reducedMotion)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Top header with step progress
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stepIndex > 0) {
                    SectionBack("Back") { error = null; stepIndex-- }
                } else if (onCancel != null) {
                    TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) { RhythmIcon(RhythmSymbol.MARK, Modifier.size(20.dp)) }
                        }
                        Text("SteadyRise", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    "Step ${stepIndex + 1} of ${OnboardingStep.entries.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            LinearProgressIndicator(
                progress = { (stepIndex + 1).toFloat() / OnboardingStep.entries.size },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)),
            )
        }

        // Scrollable step body
        key(step) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (step) {
                    OnboardingStep.WELCOME -> {
                        Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(Color(0xFF351429))) {
                            Image(
                                painterResource(R.drawable.alder_training_hero),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.CenterEnd,
                                modifier = Modifier.matchParentSize(),
                            )
                            Box(
                                Modifier.matchParentSize().background(
                                    Brush.horizontalGradient(0f to Color(0xF5271023), 0.58f to Color(0xD836142C), 1f to Color(0x18301027)),
                                ),
                            )
                            CompositionLocalProvider(LocalContentColor provides Color(0xFFFFEFF7)) {
                                Column(
                                    Modifier.fillMaxWidth(0.76f).heightIn(min = 196.dp).padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                                ) {
                                    Text("SteadyRise", style = MaterialTheme.typography.headlineLarge)
                                    Text(
                                        "Strength, walking & restorative movement built for perimenopause and postmenopause.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFFF5D4E3),
                                    )
                                }
                            }
                        }
                        PillarCard(
                            "Structured strength",
                            "Home routines working major muscle groups 2–3 days/week with warm-up, rest, and cool-down.",
                        )
                        PillarCard(
                            "Walking & gradual cardio",
                            "Progress steadily toward NHS 150 min/week guidance at a pace that fits your energy.",
                        )
                        PillarCard(
                            "Animated coach & no guilt",
                            "Every workout movement has a live animated coach, form cues, reduced-motion mode, and swap/skip options.",
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("100% offline & private", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Your health profile, equipment, and workouts stay solely on this phone.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        if (!isRevisit) {
                            OutlinedButton(
                                onClick = onImport,
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { Text("Import an existing backup") }
                        }
                    }

                    OnboardingStep.PACE -> {
                        Text("Your starting pace", style = MaterialTheme.typography.headlineLarge)
                        Text(
                            "Start comfortably — you can always adjust time, experience, or rest later.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("Menopause stage", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MenopauseStage.entries.forEach { item ->
                                FilterChip(profile.stage == item, { profile = profile.copy(stage = item) }, label = { Text(label(item)) })
                            }
                        }
                        Text("Strength experience", style = MaterialTheme.typography.titleMedium)
                        listOf(
                            Experience.NEW to "Starting fresh — gentle sets, chair/wall options, and a 60 min/week gradual goal.",
                            Experience.RETURNING to "Getting back into it — balanced progression and a 100 min/week gradual goal.",
                            Experience.REGULAR to "Training steadily — full equipment options and a 150 min/week gradual goal.",
                        ).forEach { (exp, desc) ->
                            val selected = profile.experience == exp
                            Surface(
                                onClick = { profile = profile.copy(experience = exp) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(label(exp), style = MaterialTheme.typography.titleSmall)
                                    Text(desc, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Text("Days per week", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 3).forEach { d ->
                                FilterChip(profile.daysPerWeek == d, { profile = profile.copy(daysPerWeek = d) }, label = { Text("$d days") })
                            }
                        }
                        Text("Minutes per session", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15, 20, 25, 30, 40, 45).forEach { m ->
                                FilterChip(profile.minutesPerSession == m, { profile = profile.copy(minutesPerSession = m) }, label = { Text("$m min") })
                            }
                        }
                        Text("Weight unit", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WeightUnit.entries.forEach { u ->
                                FilterChip(profile.unit == u, { switchUnit(u) }, label = { Text(label(u)) })
                            }
                        }
                        HorizontalDivider()
                        Toggle("Reduced motion for coach", reducedMotion) { reducedMotion = it }
                        Text(
                            "When on, the animated coach starts paused so you can step through key poses at your own pace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OnboardingStep.HEALTH -> {
                        val health = profile.health
                        Text("Health & comfort", style = MaterialTheme.typography.headlineLarge)
                        Text(
                            "SteadyRise filters exercises and loads based on your answers. For medical or pelvic-floor concerns, check with a clinician or pelvic-health physiotherapist.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Toggle("Osteoporosis or osteopenia", health.boneDensityConcern) {
                            profile = profile.copy(health = health.copy(boneDensityConcern = it, boneImpactCleared = it && health.boneImpactCleared))
                        }
                        if (health.boneDensityConcern) {
                            Toggle("Clinician cleared impact exercise", health.boneImpactCleared) {
                                profile = profile.copy(health = health.copy(boneImpactCleared = it))
                            }
                        }
                        Toggle("Pelvic floor or prolapse symptoms", health.pelvicFloorSymptoms) {
                            profile = profile.copy(health = health.copy(pelvicFloorSymptoms = it))
                        }
                        Toggle("Heart or blood pressure concerns", health.cardiovascularConcern) {
                            profile = profile.copy(health = health.copy(cardiovascularConcern = it, cardiovascularCleared = it && health.cardiovascularCleared))
                        }
                        if (health.cardiovascularConcern) {
                            Toggle("Clinician cleared exercise", health.cardiovascularCleared) {
                                profile = profile.copy(health = health.copy(cardiovascularCleared = it))
                            }
                        }
                        HorizontalDivider()
                        Text("Painful joints (tap any to avoid)", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Joint.entries.forEach { joint ->
                                val selected = joint in health.painfulJoints
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val joints = if (selected) health.painfulJoints - joint else health.painfulJoints + joint
                                        profile = profile.copy(health = health.copy(painfulJoints = joints))
                                    },
                                    label = { Text(label(joint)) },
                                )
                            }
                        }
                        TextButton(onClick = { showSources = true }) { Text("View research & medical guidance") }
                    }

                    OnboardingStep.EQUIPMENT -> {
                        val eq = profile.equipment
                        val unit = profile.unit.suffix
                        Text("Home equipment", style = MaterialTheme.typography.headlineLarge)
                        Text(
                            "No equipment is required — bodyweight routines work everywhere. Add only weights you actually own.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = {
                                dumbbells = ""
                                kettlebells = ""
                                plates = ""
                                bar = ""
                                profile = profile.copy(equipment = Equipment())
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Use bodyweight only") }
                        val dbPresets = if (profile.unit == WeightUnit.LB) listOf("3:2", "5:2", "8:2", "10:2", "12:2", "15:2")
                        else listOf("2:2", "3:2", "5:2", "8:2", "10:2")
                        EquipmentEntry("Dumbbells ($unit)", dumbbells, "5:2, 10:2", profile.unit, counted = true) { dumbbells = it }
                        OnboardingStockChips("Quick-add dumbbell pairs", dbPresets, dumbbells, profile.unit) { dumbbells = it }
                        val kbPresets = if (profile.unit == WeightUnit.LB) listOf("10:1", "15:1", "20:1")
                        else listOf("4:1", "8:1", "12:1")
                        EquipmentEntry("Kettlebells ($unit)", kettlebells, "8:1, 12:1", profile.unit, counted = true) { kettlebells = it }
                        OnboardingStockChips("Quick-add kettlebells", kbPresets, kettlebells, profile.unit) { kettlebells = it }
                        Toggle("Sturdy workout bench", eq.bench) { profile = profile.copy(equipment = eq.copy(bench = it)) }
                        Text("Resistance bands", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BandStrength.entries.forEach { band ->
                                val selected = band in eq.bands
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val next = if (selected) eq.bands - band else eq.bands + band
                                        profile = profile.copy(equipment = eq.copy(bands = next))
                                    },
                                    label = { Text(label(band)) },
                                )
                            }
                        }
                        Toggle("Stationary bike at home", Machine.STATIONARY_BIKE in eq.machines) { checked ->
                            val machines = if (checked) eq.machines + Machine.STATIONARY_BIKE else eq.machines - Machine.STATIONARY_BIKE
                            profile = profile.copy(equipment = eq.copy(machines = machines))
                        }
                        if (profile.experience == Experience.REGULAR) {
                            HorizontalDivider()
                            EquipmentEntry("Barbell weight ($unit)", bar, "20", profile.unit, counted = false) { bar = it }
                            EquipmentEntry("Plates ($unit)", plates, "2.5:2, 5:2", profile.unit, counted = true) { plates = it }
                        }
                    }

                    OnboardingStep.READY -> {
                        val goal = gradualWeeklyMinutesGoal(profile.experience)
                        Text("Ready to begin", style = MaterialTheme.typography.headlineLarge)
                        Text(
                            "Here is your starting home routine — adjust anytime from Profile.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "${profile.daysPerWeek} structured sessions/week · ~${profile.minutesPerSession} min",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    "Every session flows through Warm-up → Strength → Walking & cardio → Balance & Mobility → Cool-down.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        PillarCard(
                            "Gradual weekly activity goal: $goal min/week",
                            "Based on your experience, building gently toward NHS 150 min/week guidance. This is a flexible goal, never a mandatory starting requirement.",
                        )
                        val notes = buildList {
                            if (profile.health.boneDensityConcern) add("Bone-density aware: low-impact, no loaded spinal bending/twisting.")
                            if (profile.health.pelvicFloorSymptoms) add("Pelvic-floor aware: lighter loads, exhale on effort, no jumping.")
                            if (profile.health.cardiovascularConcern && !profile.health.cardiovascularCleared) {
                                add("Heart/BP notice: clinician clearance needed before starting new plans.")
                            }
                            if (profile.health.painfulJoints.isNotEmpty()) {
                                add("Avoiding painful joints: ${profile.health.painfulJoints.joinToString(", ", transform = ::label)}.")
                            }
                            if (reducedMotion) add("Reduced motion enabled for the animated coach.")
                        }
                        if (notes.isNotEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Your adaptations", style = MaterialTheme.typography.titleSmall)
                                    notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                        }
                        TextButton(onClick = { showSources = true }) { Text("Research & medical guidance") }
                    }
                }
            }
        }

        // Bottom CTA
        Surface(tonalElevation = 2.dp) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                Button(
                    onClick = ::advance,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Text(
                        when {
                            busy -> "Saving…"
                            step == OnboardingStep.WELCOME -> "Personalize my plan"
                            step == OnboardingStep.READY -> if (isRevisit) "Update my plan" else "Build my plan"
                            else -> "Continue"
                        },
                    )
                }
            }
        }
    }

    if (showSources) GuidanceSourcesDialog { showSources = false }
}

@Composable
private fun PillarCard(title: String, body: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EquipmentEntry(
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
            onFailure = { "Use weight:count (e.g. 5:2)" to true },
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
private fun OnboardingStockChips(
    title: String,
    presets: List<String>,
    currentValue: String,
    unit: WeightUnit,
    onChange: (String) -> Unit,
) {
    val existing = currentValue.split(',').map(String::trim).filter(String::isNotEmpty)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.forEach { preset ->
                val selected = preset in existing
                val parts = preset.split(':')
                FilterChip(
                    selected = selected,
                    onClick = {
                        val updated = if (selected) existing - preset else existing + preset
                        onChange(updated.joinToString(", "))
                    },
                    label = { Text("${parts[0]} ${unit.suffix} ×${parts[1]}") },
                )
            }
        }
    }
}
