package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import java.text.NumberFormat

private enum class EquipKind(val title: String) {
    DUMBBELLS("Dumbbells"),
    BANDS("Resistance bands"),
    KETTLEBELLS("Kettlebells"),
    BENCH("Sturdy bench"),
    BIKE("Stationary bike"),
    BARBELL("Home barbell"),
}

/** One question per screen. Follow-up questions appear only when an earlier answer calls for them. */
private enum class Step(val question: String, val hint: String, val symbol: RhythmSymbol) {
    EXPERIENCE("How active have you been lately?", "This sets your starting level.", RhythmSymbol.BOLT),
    STAGE("Where are you in menopause?", "Optional. Pick the closest answer.", RhythmSymbol.FLAME),
    DAYS("How many days a week can you train?", "Choose what feels doable.", RhythmSymbol.CALENDAR),
    MINUTES("How long should a session be?", "Short sessions count too.", RhythmSymbol.CLOCK),
    HEALTH("Anything we should work around?", "Select all that apply.", RhythmSymbol.HEART),
    BONE_CLEARANCE("Has a clinician cleared you for light impact?", "Until then, plans stay low impact.", RhythmSymbol.CHECK),
    HEART_CLEARANCE("Has a clinician cleared you to exercise?", "Workouts stay locked until you have clearance.", RhythmSymbol.HEART),
    JOINTS("Which joints are sensitive?", "Moves that load them are left out.", RhythmSymbol.PIN),
    EQUIPMENT("What do you have at home?", "Select all that apply. Bodyweight moves are always included.", RhythmSymbol.STAR),
    UNIT("Which weight unit do you use?", "You can change this later.", RhythmSymbol.SWAP),
    DUMBBELL_WEIGHTS("Which dumbbells do you own?", "Plans only suggest weights you select.", RhythmSymbol.CHECK),
    KETTLEBELL_WEIGHTS("Which kettlebells do you own?", "Plans only suggest weights you select.", RhythmSymbol.CHECK),
    BAND_STRENGTHS("Which band strengths do you own?", "Select all that apply.", RhythmSymbol.CHECK),
}

private val stockSaver = listSaver<MutableState<List<WeightStock>>, Int>(
    save = { state -> state.value.flatMap { listOf(it.grams, it.quantity) } },
    restore = { flat -> mutableStateOf(flat.chunked(2).map { WeightStock(it[0], it[1]) }) },
)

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
    var step by rememberSaveable { mutableStateOf(Step.EXPERIENCE) }
    var experience by rememberSaveable { mutableStateOf(initial.experience) }
    var stage by rememberSaveable { mutableStateOf(initial.stage) }
    var days by rememberSaveable { mutableIntStateOf(initial.daysPerWeek.coerceIn(1, 7)) }
    var minutes by rememberSaveable { mutableIntStateOf(initial.minutesPerSession.coerceIn(5, 120)) }
    val presetMinutes = listOf(5, 10, 15, 20, 25, 30, 45, 60)
    var showCustomMin by rememberSaveable { mutableStateOf(minutes !in presetMinutes) }
    var customMinText by rememberSaveable { mutableStateOf(if (minutes !in presetMinutes) "$minutes" else "") }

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
                if (initial.equipment.bands.isNotEmpty()) add(EquipKind.BANDS)
                if (initial.equipment.kettlebells.isNotEmpty()) add(EquipKind.KETTLEBELLS)
                if (initial.equipment.bench) add(EquipKind.BENCH)
                if (Machine.STATIONARY_BIKE in initial.equipment.machines) add(EquipKind.BIKE)
                if (initial.equipment.barbellGrams != null) add(EquipKind.BARBELL)
            },
        )
    }
    var dumbbells by rememberSaveable(saver = stockSaver) { mutableStateOf(initial.equipment.dumbbells) }
    var kettlebells by rememberSaveable(saver = stockSaver) { mutableStateOf(initial.equipment.kettlebells) }
    var bands by rememberSaveable { mutableStateOf(initial.equipment.bands.toList()) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }

    val steps = Step.entries.filter {
        when (it) {
            Step.BONE_CLEARANCE -> bone
            Step.HEART_CLEARANCE -> cardio
            Step.JOINTS -> jointPainOpen
            Step.UNIT -> selectedEquip.any { kind ->
                kind == EquipKind.DUMBBELLS || kind == EquipKind.KETTLEBELLS || kind == EquipKind.BARBELL
            }
            Step.DUMBBELL_WEIGHTS -> EquipKind.DUMBBELLS in selectedEquip
            Step.KETTLEBELL_WEIGHTS -> EquipKind.KETTLEBELLS in selectedEquip
            Step.BAND_STRENGTHS -> EquipKind.BANDS in selectedEquip
            else -> true
        }
    }
    val index = steps.indexOf(step).coerceAtLeast(0)
    val last = index == steps.lastIndex

    fun buildProfile() = Profile(
        stage = stage,
        age = initial.age,
        experience = experience,
        daysPerWeek = days.coerceIn(1, 7),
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
        equipment = Equipment(
            dumbbells = if (EquipKind.DUMBBELLS in selectedEquip) dumbbells else emptyList(),
            kettlebells = if (EquipKind.KETTLEBELLS in selectedEquip) kettlebells else emptyList(),
            barbellGrams = if (EquipKind.BARBELL in selectedEquip) {
                initial.equipment.barbellGrams ?: unit.toGrams(if (unit == WeightUnit.LB) 45.0 else 20.0)
            } else {
                null
            },
            plates = if (EquipKind.BARBELL in selectedEquip) initial.equipment.plates else emptyList(),
            bands = if (EquipKind.BANDS in selectedEquip) bands.toSet().ifEmpty { setOf(BandStrength.LIGHT) } else emptySet(),
            bench = EquipKind.BENCH in selectedEquip,
            machines = if (EquipKind.BIKE in selectedEquip) setOf(Machine.STATIONARY_BIKE) else emptySet(),
            machineLoads = emptyMap(),
        ),
    )

    BackHandler(enabled = index > 0) { step = steps[index - 1] }

    if (showGuidance) {
        GuidanceBottomSheet(onDismiss = { showGuidance = false })
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) {
                    IconButton(
                        onClick = { step = steps[index - 1] },
                        modifier = Modifier.semantics { contentDescription = "Back" },
                    ) { RhythmIcon(RhythmSymbol.BACK) }
                }
                Spacer(Modifier.weight(1f))
                if (!isRevisit && index == 0) {
                    TextButton(onClick = onImport, modifier = Modifier.heightIn(min = 48.dp)) { Text("Import backup") }
                }
                if (onCancel != null) {
                    TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
                }
            }
            // Measured against every possible question so follow-ups never move the bar backwards.
            val progress by animateFloatAsState((step.ordinal + 1f) / (Step.entries.size + 1), label = "Onboarding progress")
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(8.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "Question ${index + 1} of ${steps.size}" },
                color = PumpCoral,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
            )
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "Onboarding step",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { current ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    RhythmIcon(current.symbol, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(current.question, style = MaterialTheme.typography.headlineLarge)
                Text(
                    current.hint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))

                when (current) {
                    Step.EXPERIENCE -> {
                        Option("New to it", "Little or no regular exercise", experience == Experience.NEW) { experience = Experience.NEW }
                        Option("Getting back into it", "I've exercised before", experience == Experience.RETURNING) { experience = Experience.RETURNING }
                        Option("Training regularly", "I work out most weeks", experience == Experience.REGULAR) { experience = Experience.REGULAR }
                    }

                    Step.STAGE -> {
                        Option("Perimenopause", null, stage == MenopauseStage.PERIMENOPAUSE) { stage = MenopauseStage.PERIMENOPAUSE }
                        Option("Postmenopause", null, stage == MenopauseStage.POSTMENOPAUSE) { stage = MenopauseStage.POSTMENOPAUSE }
                        Option("Not sure or prefer not to say", null, stage == MenopauseStage.UNSURE) { stage = MenopauseStage.UNSURE }
                    }

                    Step.DAYS -> (1..7).chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { d ->
                                Tile("$d", if (d == 1) "day" else "days", days == d, Modifier.weight(1f)) { days = d }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }

                    Step.MINUTES -> {
                        presetMinutes.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { m ->
                                    Tile("$m", "minutes", minutes == m && !showCustomMin, Modifier.weight(1f)) {
                                        minutes = m
                                        showCustomMin = false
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
                                label = { Text("Minutes (5–120)") },
                                supportingText = { Text("Your sessions: $minutes minutes") },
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

                    Step.JOINTS -> Joint.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { joint ->
                                Tile(label(joint), null, joint in joints, Modifier.weight(1f), multi = true) {
                                    joints = if (joint in joints) joints - joint else joints + joint
                                }
                            }
                        }
                    }

                    Step.EQUIPMENT -> {
                        EquipKind.entries.forEach { kind ->
                            Option(kind.title, null, kind in selectedEquip, multi = true) {
                                selectedEquip = if (kind in selectedEquip) selectedEquip - kind else selectedEquip + kind
                            }
                        }
                        Option("Nothing, just my body", null, selectedEquip.isEmpty(), multi = true) { selectedEquip = emptyList() }
                    }

                    Step.UNIT -> WeightUnit.entries.forEach { u ->
                        Option(label(u), null, unit == u) { unit = u }
                    }

                    Step.DUMBBELL_WEIGHTS -> WeightPicker(unit, dumbbells, pairs = true) { dumbbells = it }

                    Step.KETTLEBELL_WEIGHTS -> WeightPicker(unit, kettlebells, pairs = false) { kettlebells = it }

                    Step.BAND_STRENGTHS -> BandStrength.entries.forEach { band ->
                        Option(label(band), null, band in bands, multi = true) {
                            bands = if (band in bands) bands - band else bands + band
                        }
                    }
                }
            }
        }

        Button(
            enabled = !busy && (step != Step.JOINTS || joints.isNotEmpty()),
            onClick = { if (last) onComplete(buildProfile(), initialRest, initialReducedMotion) else step = steps[index + 1] },
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .heightIn(min = 56.dp),
        ) {
            Text(
                when {
                    busy -> "Saving…"
                    !last -> "Continue"
                    else -> "Start my plan"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Full-width answer card. [multi] marks questions that accept several answers. */
@Composable
private fun Option(title: String, subtitle: String?, selected: Boolean, multi: Boolean = false, onClick: () -> Unit) {
    AnswerSurface(selected, multi, Modifier.fillMaxWidth(), onClick) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp).heightIn(min = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box(
                Modifier
                    .size(26.dp)
                    .clip(if (multi) RoundedCornerShape(8.dp) else CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) RhythmIcon(RhythmSymbol.CHECK, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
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
    onClick: () -> Unit,
) {
    AnswerSurface(selected, multi, modifier, onClick) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = if (caption == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium)
            caption?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val behavior = if (multi) {
        Modifier.toggleable(selected, role = Role.Checkbox) { onClick() }
    } else {
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    }
    Surface(
        modifier = modifier.clip(shape).then(behavior),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightPicker(unit: WeightUnit, stock: List<WeightStock>, pairs: Boolean, onChange: (List<WeightStock>) -> Unit) {
    var pair by rememberSaveable { mutableStateOf(pairs) }
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val format = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    val presets = if (unit == WeightUnit.LB) listOf(2, 3, 5, 8, 10, 12, 15, 20, 25) else listOf(1, 2, 3, 4, 5, 6, 8, 10, 12)
    // Owned weights outside the presets stay visible so they can be removed.
    val choices = (presets.map { unit.toGrams(it.toDouble()) } + stock.map { it.grams }).distinct().sorted()

    if (pairs) {
        SegmentedPillBar(listOf("Pairs", "Single"), if (pair) 0 else 1, { pair = it == 0 })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        choices.forEach { grams ->
            val owned = stock.firstOrNull { it.grams == grams }
            val weight = "${format.format(unit.fromGrams(grams))} ${unit.suffix}"
            Tile(
                title = if (owned != null && owned.quantity > 1) "$weight ×${owned.quantity}" else weight,
                caption = null,
                selected = owned != null,
                modifier = Modifier.width(104.dp),
                multi = true,
            ) {
                onChange(if (owned != null) stock - owned else stock + WeightStock(grams, if (pair) 2 else 1))
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = { value -> text = value.filter { it.isDigit() || it == '.' }.take(6) },
            label = { Text("Other weight (${unit.suffix})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        FilledTonalButton(
            onClick = {
                val grams = runCatching { parseWeight(text, unit) }.getOrNull()
                if (grams != null) {
                    onChange(stock.filterNot { it.grams == grams } + WeightStock(grams, if (pair) 2 else 1))
                    text = ""
                    error = null
                } else {
                    error = "Enter a weight above 0, up to 500 kg."
                }
            },
            modifier = Modifier.heightIn(min = 52.dp),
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
