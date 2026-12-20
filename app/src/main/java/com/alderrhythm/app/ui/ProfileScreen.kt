package com.alderrhythm.app.ui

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
    mapboxToken: String,
    active: Boolean,
    onSave: (Profile, Int) -> Unit,
    onStepGoalChange: (Int) -> Unit,
    onFollowersEnabledChange: (Boolean) -> Unit,
    onMapboxTokenChange: (String) -> Unit,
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
    val buildToken = remember(context) { context.getString(R.string.mapbox_public_token).trim() }

    var stage by rememberSaveable(initial) { mutableStateOf(initial.stage) }
    var experience by rememberSaveable(initial) { mutableStateOf(initial.experience) }
    var unit by rememberSaveable(initial) { mutableStateOf(initial.unit) }
    var days by rememberSaveable(initial) { mutableIntStateOf(initial.daysPerWeek.coerceIn(1, WeekSchedule.MAX_SESSIONS)) }
    var trainDays by rememberSaveable(initial) { mutableStateOf(WeekSchedule.effectiveDays(initial).toList()) }
    var difficulty by rememberSaveable(initial) { mutableIntStateOf(initial.level()) }
    var minutes by rememberSaveable(initial) { mutableIntStateOf(initial.minutesPerSession.coerceIn(5, 120)) }
    var customMinText by rememberSaveable(initial) { mutableStateOf(initial.minutesPerSession.toString()) }
    var rest by rememberSaveable(initialRest) { mutableIntStateOf(initialRest.coerceIn(15, 120)) }
    var stepGoalDraft by rememberSaveable(stepGoal) { mutableIntStateOf(stepGoal) }

    var bone by rememberSaveable(initial) { mutableStateOf(initial.health.boneDensityConcern) }
    var boneCleared by rememberSaveable(initial) { mutableStateOf(initial.health.boneImpactCleared) }
    var pelvic by rememberSaveable(initial) { mutableStateOf(initial.health.pelvicFloorSymptoms) }
    var cardio by rememberSaveable(initial) { mutableStateOf(initial.health.cardiovascularConcern) }
    var cardioCleared by rememberSaveable(initial) { mutableStateOf(initial.health.cardiovascularCleared) }
    var joints by rememberSaveable(initial) { mutableStateOf(initial.health.painfulJoints.toList()) }

    var dumbbells by remember(initial) { mutableStateOf(initial.equipment.dumbbells) }
    var kettlebells by remember(initial) { mutableStateOf(initial.equipment.kettlebells) }
    var bands by rememberSaveable(initial) { mutableStateOf(initial.equipment.bands.toList()) }
    var bench by rememberSaveable(initial) { mutableStateOf(initial.equipment.bench) }
    var bike by rememberSaveable(initial) { mutableStateOf(Machine.STATIONARY_BIKE in initial.equipment.machines) }

    var newWeightText by rememberSaveable { mutableStateOf("") }
    var newQtyText by rememberSaveable { mutableStateOf("2") }
    var addAsKb by rememberSaveable { mutableStateOf(false) }
    var tokenInput by rememberSaveable(mapboxToken) { mutableStateOf(mapboxToken) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    if (showGuidance) {
        GuidanceBottomSheet(onDismiss = { showGuidance = false })
    }

    val nf = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 } }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Pump House Profile Hero
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 2.dp,
        ) {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(pumpHeroGradient()),
                    contentAlignment = Alignment.Center,
                ) {
                    RhythmIcon(RhythmSymbol.MARK, modifier = Modifier.size(34.dp), tint = Color.White)
                }
                Text("Custom Fitness App", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Level ${pointsSummary.level} · ${pointsSummary.levelTitle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${pointsSummary.totalPoints}", style = MaterialTheme.typography.titleLarge)
                        Text("Vitality pts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$unlockedBadges/$totalBadges", style = MaterialTheme.typography.titleLarge)
                        Text("Badges", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${days}d · ${minutes}m", style = MaterialTheme.typography.titleLarge)
                        Text("Schedule", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (!onboarding) {
                    FilledTonalButton(
                        onClick = onOpenOnboarding,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Re-run quick setup wizard") }
                }
            }
        }

        // Schedule & Goals Card
        ProfileCard("Schedule & daily goals") {
            Text("Workouts per week ($days)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..WeekSchedule.MAX_SESSIONS).forEach { d ->
                    FilterChip(
                        selected = days == d,
                        onClick = {
                            days = d
                            val keep = trainDays.size in WeekSchedule.minDaysFor(d)..minOf(d, 7)
                            trainDays = WeekSchedule.effectiveDays(
                                initial.copy(daysPerWeek = d, trainingDays = if (keep) trainDays.toSet() else emptySet()),
                            ).toList()
                        },
                        label = { Text("$d") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Training days (the rest are days off)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { i, name ->
                    val d = i + 1
                    val on = d in trainDays
                    FilterChip(
                        selected = on,
                        onClick = {
                            trainDays = when {
                                on -> trainDays - d
                                trainDays.size < minOf(days, 7) -> trainDays + d
                                else -> trainDays
                            }
                        },
                        label = { Text(name) },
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
                    FilterChip(
                        selected = difficulty == level,
                        onClick = { difficulty = level },
                        label = { Text(name) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Minutes per session ($minutes min)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5, 10, 15, 20, 25, 30, 45, 60).forEach { m ->
                    FilterChip(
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
                    FilterChip(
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
                    FilterChip(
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
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightUnit.entries.forEach { u ->
                    FilterChip(
                        selected = unit == u,
                        onClick = { unit = u },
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
                FilterChip(selected = !addAsKb, onClick = { addAsKb = false }, label = { Text("Dumbbell") }, modifier = Modifier.heightIn(min = 48.dp))
                FilterChip(selected = addAsKb, onClick = { addAsKb = true }, label = { Text("Kettlebell") }, modifier = Modifier.heightIn(min = 48.dp))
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
            Text("Resistance bands", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BandStrength.entries.forEach { band ->
                    val on = band in bands
                    FilterChip(
                        selected = on,
                        onClick = { bands = if (on) bands - band else bands + band },
                        label = { Text(label(band)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Toggle("Sturdy bench", bench) { bench = it }
            Toggle("Stationary bike", bike) { bike = it }
        }

        // Health & Safety Card
        ProfileCard("Health & joint comfort") {
            Text("Experience", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Experience.entries.forEach { exp ->
                    FilterChip(
                        selected = experience == exp,
                        onClick = { experience = exp },
                        label = { Text(label(exp)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text("Stage", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenopauseStage.entries.forEach { st ->
                    FilterChip(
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
                    FilterChip(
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

        // Save Profile Button
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (active) {
            Text(
                "Changing training inputs archives your active workout as a partial session with its logged sets.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(
            enabled = !busy && trainDays.size in WeekSchedule.minDaysFor(days)..minOf(days, 7),
            onClick = {
                val updated = initial.copy(
                    stage = stage,
                    experience = experience,
                    daysPerWeek = days.coerceIn(1, WeekSchedule.MAX_SESSIONS),
                    trainingDays = trainDays.toSet(),
                    difficulty = difficulty,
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
                        bands = bands.toSet(),
                        bench = bench,
                        machines = if (bike) setOf(Machine.STATIONARY_BIKE) else emptySet(),
                    ),
                )
                onSave(updated, rest)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        ) { Text(if (busy) "Saving…" else "Save profile & plan", fontWeight = FontWeight.Bold) }

        // Mapbox Faded & Local Privacy Settings
        ProfileCard("Mapbox Faded GPS & privacy") {
            Text(
                "Style: mapbox://styles/tanmaymalik/cmwn3afx4002m01sr80u4bzdl (Faded)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                when {
                    mapboxToken.isNotBlank() -> "Live token saved locally on this device."
                    buildToken.isNotBlank() -> "Live token loaded from local.properties."
                    else -> "No key set yet — Track tab uses the built-in offline Faded route map."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text("Mapbox public token (pk.…)") },
                placeholder = { Text("pk.eyJ1…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FilledTonalButton(
                onClick = { onMapboxTokenChange(tokenInput.trim()) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Save Mapbox key locally") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Toggle("Optional local followers circle", followersEnabled, onFollowersEnabledChange)
            Text(
                "100% local on-device — zero backend servers or cloud accounts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Toggle("Reduced motion for animated coach", initialReducedMotion, onReducedMotionChange)
            Text("Appearance", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("LIGHT" to "Light", "DARK" to "Dark", "SYSTEM" to "System default").forEach { (mode, label) ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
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

@Composable
private fun ProfileCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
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
