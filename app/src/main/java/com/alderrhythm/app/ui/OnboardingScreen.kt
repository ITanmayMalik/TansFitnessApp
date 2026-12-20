package com.alderrhythm.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import java.text.NumberFormat

private enum class EquipKind(val title: String) {
    DUMBBELLS("Dumbbells"),
    BANDS("Bands"),
    KETTLEBELLS("Kettlebells"),
    BENCH("Sturdy bench"),
    BIKE("Stationary bike"),
    BARBELL("Home barbell"),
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
    // 4 short, single-focus screens (no marketing welcome screen).
    var step by rememberSaveable { mutableIntStateOf(0) }
    var experience by rememberSaveable { mutableStateOf(initial.experience) }
    var stage by rememberSaveable { mutableStateOf(initial.stage) }
    var days by rememberSaveable { mutableIntStateOf(initial.daysPerWeek.coerceIn(1, 7)) }
    var minutes by rememberSaveable { mutableIntStateOf(initial.minutesPerSession.coerceIn(5, 120)) }
    var customMinText by rememberSaveable { mutableStateOf("") }
    var showCustomMin by rememberSaveable { mutableStateOf(false) }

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
            buildSet {
                if (initial.equipment.dumbbells.isNotEmpty()) add(EquipKind.DUMBBELLS)
                if (initial.equipment.bands.isNotEmpty()) add(EquipKind.BANDS)
                if (initial.equipment.kettlebells.isNotEmpty()) add(EquipKind.KETTLEBELLS)
                if (initial.equipment.bench) add(EquipKind.BENCH)
                if (Machine.STATIONARY_BIKE in initial.equipment.machines) add(EquipKind.BIKE)
                if (initial.equipment.barbellGrams != null) add(EquipKind.BARBELL)
            }.toList(),
        )
    }
    var dumbbells by remember { mutableStateOf(initial.equipment.dumbbells) }
    var kettlebells by remember { mutableStateOf(initial.equipment.kettlebells) }
    var bands by rememberSaveable { mutableStateOf(initial.equipment.bands.toList()) }
    var dumbbellPair by rememberSaveable { mutableStateOf(true) }
    var manualWeightText by rememberSaveable { mutableStateOf("") }
    var manualQtyText by rememberSaveable { mutableStateOf("2") }
    var manualTargetDb by rememberSaveable { mutableStateOf(true) }
    var showManualWeight by rememberSaveable { mutableStateOf(false) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun buildProfile(): Profile {
        val machines = if (EquipKind.BIKE in selectedEquip) setOf(Machine.STATIONARY_BIKE) else emptySet()
        return Profile(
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
                barbellGrams = if (EquipKind.BARBELL in selectedEquip) initial.equipment.barbellGrams ?: unit.toGrams(if (unit == WeightUnit.LB) 45.0 else 20.0) else null,
                plates = if (EquipKind.BARBELL in selectedEquip) initial.equipment.plates else emptyList(),
                bands = if (EquipKind.BANDS in selectedEquip) bands.toSet().ifEmpty { setOf(BandStrength.LIGHT) } else emptySet(),
                bench = EquipKind.BENCH in selectedEquip,
                machines = machines,
                machineLoads = emptyMap(),
            ),
        )
    }

    if (showGuidance) {
        GuidanceBottomSheet(onDismiss = { showGuidance = false })
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Compact header with step progress + Import Backup
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Custom Fitness App",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isRevisit && step == 0) {
                        FilledTonalButton(
                            onClick = onImport,
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) { Text("Import backup") }
                    }
                    if (onCancel != null) {
                        TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Close")
                        }
                    }
                }
            }
            LinearProgressIndicator(
                progress = { (step + 1) / 4f },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                color = PumpCoral,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Step ${step + 1} of 4", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (step in 1..2) {
                    TextButton(
                        onClick = { step++ },
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    ) { Text("Skip") }
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "Onboarding step",
            ) { current ->
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    when (current) {
                        0 -> {
                            Text("Quick start", style = MaterialTheme.typography.headlineLarge)
                            Text(
                                "Pick a quick-fill preset or choose your starting level.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("Quick-fill presets", style = MaterialTheme.typography.titleMedium)
                            QuickPresetCard(
                                title = "5-Min Beginner Start",
                                subtitle = "New · 5 days/week · 5 min/session",
                                onClick = {
                                    experience = Experience.NEW
                                    days = 5
                                    minutes = 5
                                },
                            )
                            QuickPresetCard(
                                title = "Steady Home Strength",
                                subtitle = "Returning · 3 days/week · 20 min/session",
                                onClick = {
                                    experience = Experience.RETURNING
                                    days = 3
                                    minutes = 20
                                },
                            )
                            QuickPresetCard(
                                title = "Active Strength & Cardio",
                                subtitle = "Regular · 4 days/week · 30 min/session",
                                onClick = {
                                    experience = Experience.REGULAR
                                    days = 4
                                    minutes = 30
                                },
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("Your experience", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    Experience.NEW to "New",
                                    Experience.RETURNING to "Returning",
                                    Experience.REGULAR to "Regular",
                                ).forEach { (exp, text) ->
                                    FilterChip(
                                        selected = experience == exp,
                                        onClick = { experience = exp },
                                        label = { Text(text) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                            Text("Life stage (optional)", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    MenopauseStage.PERIMENOPAUSE to "Perimenopause",
                                    MenopauseStage.POSTMENOPAUSE to "Postmenopause",
                                    MenopauseStage.UNSURE to "Unsure / Skip",
                                ).forEach { (st, text) ->
                                    FilterChip(
                                        selected = stage == st,
                                        onClick = { stage = st },
                                        label = { Text(text) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }

                        1 -> {
                            Text("Your weekly rhythm", style = MaterialTheme.typography.headlineLarge)
                            Text(
                                "Choose how many days and minutes feel doable.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("Quick-fill schedule", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(onClick = { days = 2; minutes = 20 }, label = { Text("2 days · 20m") }, modifier = Modifier.heightIn(min = 48.dp))
                                AssistChip(onClick = { days = 3; minutes = 25 }, label = { Text("3 days · 25m") }, modifier = Modifier.heightIn(min = 48.dp))
                                AssistChip(onClick = { days = 5; minutes = 10 }, label = { Text("5 days · 10m") }, modifier = Modifier.heightIn(min = 48.dp))
                            }
                            Text("Days per week ($days)", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                (1..7).forEach { d ->
                                    FilterChip(
                                        selected = days == d,
                                        onClick = { days = d },
                                        label = { Text("$d") },
                                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp),
                                    )
                                }
                            }
                            Text("Minutes per session ($minutes min)", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(5, 10, 15, 20, 25, 30, 45, 60).forEach { m ->
                                    FilterChip(
                                        selected = minutes == m && !showCustomMin,
                                        onClick = { minutes = m; showCustomMin = false },
                                        label = { Text("${m}m") },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                                FilterChip(
                                    selected = showCustomMin,
                                    onClick = { showCustomMin = !showCustomMin },
                                    label = { Text("+ Custom") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                            if (showCustomMin) {
                                OutlinedTextField(
                                    value = customMinText,
                                    onValueChange = { value ->
                                        customMinText = value.filter { it.isDigit() }.take(3)
                                        customMinText.toIntOrNull()?.takeIf { it in 5..120 }?.let { minutes = it }
                                    },
                                    label = { Text("Custom minutes (5–120)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        2 -> {
                            Text("Comfort & safety", style = MaterialTheme.typography.headlineLarge)
                            Text(
                                "Select all that apply so plans avoid unsafe movements.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = {
                                    bone = false; boneCleared = false
                                    pelvic = false
                                    cardio = false; cardioCleared = false
                                    jointPainOpen = false; joints = emptyList()
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { Text("All clear — none apply") }

                            SelectAllSafetyRow("Bone density or osteoporosis", "Keeps movements spine-neutral & low impact", bone) { bone = it }
                            if (bone) {
                                Toggle("Clinician cleared light impact", boneCleared) { boneCleared = it }
                            }
                            SelectAllSafetyRow("Pelvic floor symptoms", "Uses light effort and steady exhale cues", pelvic) { pelvic = it }
                            SelectAllSafetyRow("Heart or blood pressure concern", "Adds clearance reminder before starting", cardio) { cardio = it }
                            if (cardio) {
                                Toggle("Clinician cleared me to exercise", cardioCleared) { cardioCleared = it }
                            }
                            SelectAllSafetyRow("Sensitive or painful joints", "Tap joints below to filter out", jointPainOpen) {
                                jointPainOpen = it
                                if (!it) joints = emptyList()
                            }
                            if (jointPainOpen) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Joint.entries.forEach { joint ->
                                        val selected = joint in joints
                                        FilterChip(
                                            selected = selected,
                                            onClick = { joints = if (selected) joints - joint else joints + joint },
                                            label = { Text(label(joint)) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                    }
                                }
                            }
                            TextButton(
                                onClick = { showGuidance = true },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Read research & medical guidance") }
                        }

                        else -> {
                            Text("Home equipment", style = MaterialTheme.typography.headlineLarge)
                            Text(
                                "Select all you own — workouts only recommend your weights.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                WeightUnit.entries.forEach { u ->
                                    FilterChip(
                                        selected = unit == u,
                                        onClick = { unit = u },
                                        label = { Text(label(u)) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                            Text("Quick-fill kits", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(
                                    onClick = { selectedEquip = emptyList(); dumbbells = emptyList(); kettlebells = emptyList(); bands = emptyList() },
                                    label = { Text("Bodyweight only") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                                AssistChip(
                                    onClick = {
                                        selectedEquip = listOf(EquipKind.DUMBBELLS)
                                        val w1 = if (unit == WeightUnit.LB) 5.0 else 2.0
                                        val w2 = if (unit == WeightUnit.LB) 10.0 else 4.0
                                        dumbbells = listOf(WeightStock(unit.toGrams(w1), 2), WeightStock(unit.toGrams(w2), 2))
                                    },
                                    label = { Text(if (unit == WeightUnit.LB) "5 & 10 lb set" else "2 & 4 kg set") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                                AssistChip(
                                    onClick = {
                                        selectedEquip = listOf(EquipKind.DUMBBELLS, EquipKind.BANDS)
                                        val w1 = if (unit == WeightUnit.LB) 8.0 else 4.0
                                        val w2 = if (unit == WeightUnit.LB) 12.0 else 6.0
                                        dumbbells = listOf(WeightStock(unit.toGrams(w1), 2), WeightStock(unit.toGrams(w2), 2))
                                        bands = listOf(BandStrength.LIGHT, BandStrength.MEDIUM)
                                    },
                                    label = { Text("Dumbbells + Bands") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }

                            Text("Select all that apply", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                EquipKind.entries.forEach { kind ->
                                    val active = kind in selectedEquip
                                    FilterChip(
                                        selected = active,
                                        onClick = { selectedEquip = if (active) selectedEquip - kind else selectedEquip + kind },
                                        label = { Text(kind.title) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }

                            if (EquipKind.DUMBBELLS in selectedEquip || EquipKind.KETTLEBELLS in selectedEquip) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("Tap weights you own", style = MaterialTheme.typography.titleMedium)
                                            FilterChip(
                                                selected = dumbbellPair,
                                                onClick = { dumbbellPair = !dumbbellPair },
                                                label = { Text(if (dumbbellPair) "Pair (×2)" else "Single (×1)") },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            )
                                        }
                                        val presets = if (unit == WeightUnit.LB) listOf(2, 3, 5, 8, 10, 12, 15, 20, 25) else listOf(1, 2, 3, 4, 5, 6, 8, 10, 12)
                                        if (EquipKind.DUMBBELLS in selectedEquip) {
                                            Text("Dumbbells (${unit.suffix})", style = MaterialTheme.typography.labelLarge)
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                presets.forEach { w ->
                                                    val grams = unit.toGrams(w.toDouble())
                                                    val existing = dumbbells.firstOrNull { it.grams == grams }
                                                    FilterChip(
                                                        selected = existing != null,
                                                        onClick = {
                                                            dumbbells = if (existing != null) dumbbells - existing
                                                            else dumbbells + WeightStock(grams, if (dumbbellPair) 2 else 1)
                                                        },
                                                        label = { Text(if (existing != null) "$w×${existing.quantity}" else "$w") },
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (EquipKind.KETTLEBELLS in selectedEquip) {
                                            Text("Kettlebells (${unit.suffix})", style = MaterialTheme.typography.labelLarge)
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                presets.forEach { w ->
                                                    val grams = unit.toGrams(w.toDouble())
                                                    val existing = kettlebells.firstOrNull { it.grams == grams }
                                                    FilterChip(
                                                        selected = existing != null,
                                                        onClick = {
                                                            kettlebells = if (existing != null) kettlebells - existing
                                                            else kettlebells + WeightStock(grams, 1)
                                                        },
                                                        label = { Text("$w") },
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                    )
                                                }
                                            }
                                        }
                                        TextButton(
                                            onClick = { showManualWeight = !showManualWeight },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) { Text("+ Add manual weight") }
                                        if (showManualWeight) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedTextField(
                                                        value = manualWeightText,
                                                        onValueChange = { manualWeightText = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                                                        label = { Text("Weight (${unit.suffix})") },
                                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                        singleLine = true,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    OutlinedTextField(
                                                        value = manualQtyText,
                                                        onValueChange = { manualQtyText = it.filter { c -> c.isDigit() }.take(2) },
                                                        label = { Text("Qty") },
                                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                        singleLine = true,
                                                        modifier = Modifier.width(84.dp),
                                                    )
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    if (EquipKind.DUMBBELLS in selectedEquip && EquipKind.KETTLEBELLS in selectedEquip) {
                                                        FilterChip(
                                                            selected = manualTargetDb,
                                                            onClick = { manualTargetDb = true },
                                                            label = { Text("Dumbbell") },
                                                            modifier = Modifier.heightIn(min = 48.dp),
                                                        )
                                                        FilterChip(
                                                            selected = !manualTargetDb,
                                                            onClick = { manualTargetDb = false },
                                                            label = { Text("Kettlebell") },
                                                            modifier = Modifier.heightIn(min = 48.dp),
                                                        )
                                                    }
                                                    Button(
                                                        onClick = {
                                                            val w = manualWeightText.toDoubleOrNull()
                                                            val qty = manualQtyText.toIntOrNull()?.coerceIn(1, 20) ?: 1
                                                            if (w != null && w > 0.0 && w <= 500.0) {
                                                                val stock = WeightStock(unit.toGrams(w), qty)
                                                                if (EquipKind.DUMBBELLS in selectedEquip && (manualTargetDb || EquipKind.KETTLEBELLS !in selectedEquip)) {
                                                                    dumbbells = dumbbells.filterNot { it.grams == stock.grams } + stock
                                                                } else {
                                                                    kettlebells = kettlebells.filterNot { it.grams == stock.grams } + stock
                                                                }
                                                                manualWeightText = ""
                                                                error = null
                                                            } else {
                                                                error = "Enter a weight between 0.5 and 500 ${unit.suffix}."
                                                            }
                                                        },
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                    ) { Text("Add") }
                                                }
                                            }
                                        }
                                        if (dumbbells.isNotEmpty() || kettlebells.isNotEmpty()) {
                                            val nf = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                                            Text(
                                                "Saved: " + (dumbbells.map { "DB ${nf.format(unit.fromGrams(it.grams))} ${unit.suffix} ×${it.quantity}" } +
                                                    kettlebells.map { "KB ${nf.format(unit.fromGrams(it.grams))} ${unit.suffix} ×${it.quantity}" }).joinToString(", "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            if (EquipKind.BANDS in selectedEquip) {
                                Text("Band strengths (select all that apply)", style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BandStrength.entries.forEach { band ->
                                        val selected = band in bands
                                        FilterChip(
                                            selected = selected,
                                            onClick = { bands = if (selected) bands - band else bands + band },
                                            label = { Text(label(band)) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(28.dp))
                }
            }
        }

        Surface(tonalElevation = 3.dp, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        modifier = Modifier.heightIn(min = 52.dp).weight(0.9f),
                    ) { Text("Back") }
                }
                Button(
                    enabled = !busy,
                    onClick = {
                        if (step < 3) {
                            step++
                        } else {
                            onComplete(buildProfile(), initialRest, initialReducedMotion)
                        }
                    },
                    modifier = Modifier.heightIn(min = 52.dp).weight(1.4f),
                ) {
                    Text(
                        when {
                            busy -> "Saving…"
                            step < 3 -> "Continue"
                            else -> "Start my plan"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPresetCard(title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp).heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Apply", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SelectAllSafetyRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onChange(!checked) },
        shape = RoundedCornerShape(18.dp),
        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp).heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
