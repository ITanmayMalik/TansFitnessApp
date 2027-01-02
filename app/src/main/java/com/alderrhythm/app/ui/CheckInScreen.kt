package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.CheckIn
import com.alderrhythm.app.domain.Severity
import com.alderrhythm.app.domain.WorkoutAdjustment

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CheckInScreen(
    onStart: (CheckIn) -> Unit,
    onRestDay: () -> Unit = {},
    /** False when no exercise in today's workout has a heavier weight to step up to. */
    heavierAvailable: Boolean = true,
) {
    var sleep by rememberSaveable { mutableStateOf(Severity.NONE) }
    var energy by rememberSaveable { mutableStateOf(Severity.NONE) }
    var flashes by rememberSaveable { mutableStateOf(Severity.NONE) }
    var pain by rememberSaveable { mutableStateOf(Severity.NONE) }
    var adjustment by rememberSaveable { mutableStateOf<WorkoutAdjustment?>(null) }

    val deferred = pain == Severity.HIGH
    val lighter = !deferred && (pain >= Severity.MODERATE || listOf(sleep, energy, flashes).any { it >= Severity.MODERATE })
    val canGoHarder = !deferred && !lighter && pain == Severity.NONE
    val noHeavier = !heavierAvailable && adjustment == WorkoutAdjustment.HEAVIER_FEWER_REPS
    val effectiveAdjustment = if (!canGoHarder && adjustment.isHarderOption() || noHeavier) null else adjustment
    val anySymptom = listOf(sleep, energy, flashes, pain).any { it != Severity.NONE }

    LaunchedEffect(canGoHarder) {
        if (!canGoHarder && adjustment.isHarderOption()) adjustment = null
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        ScreenHeader(
            title = "How are you today?",
            subtitle = "Four quick questions. If you feel rough, today's workout gets lighter. If you feel good, nothing changes.",
        )

        SectionHeader(
            title = "Today's check-in",
            trailing = if (anySymptom) {
                {
                    TextButton(
                        onClick = {
                            sleep = Severity.NONE
                            energy = Severity.NONE
                            flashes = Severity.NONE
                            pain = Severity.NONE
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Reset")
                    }
                }
            } else {
                { InfoPill("All good") }
            },
        )

        SeverityChoices(
            title = "How did you sleep?",
            selected = sleep,
            labels = listOf("Well", "A bit off", "Poorly", "Barely slept"),
            onSelect = { sleep = it },
        )
        SeverityChoices(
            title = "How is your energy?",
            selected = energy,
            labels = listOf("Good", "A bit low", "Low", "Very low"),
            onSelect = { energy = it },
        )
        SeverityChoices(
            title = "Any hot flashes today?",
            selected = flashes,
            labels = listOf("None", "A few", "Quite a few", "Constant"),
            onSelect = { flashes = it },
        )
        SeverityChoices(
            title = "Any joint pain?",
            selected = pain,
            labels = listOf("None", "Mild", "Moderate", "Strong"),
            onSelect = { pain = it },
        )

        if (!deferred) {
            SectionHeader(
                title = "Session tweak",
                trailing = { InfoPill("Optional") },
            )
            AppCard {
                Text(
                    "Adjust sets, reps, or weights for today's workout.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    SelectionChip(
                        selected = effectiveAdjustment == null,
                        onClick = { adjustment = null },
                        label = { Text("As planned") },
                    )
                    SelectionChip(
                        selected = effectiveAdjustment == WorkoutAdjustment.EASIER,
                        onClick = {
                            adjustment = if (adjustment == WorkoutAdjustment.EASIER) null else WorkoutAdjustment.EASIER
                        },
                        label = { Text("Easier") },
                    )
                    SelectionChip(
                        selected = effectiveAdjustment == WorkoutAdjustment.LIGHTER_MORE_REPS,
                        onClick = {
                            adjustment = if (adjustment == WorkoutAdjustment.LIGHTER_MORE_REPS) null else WorkoutAdjustment.LIGHTER_MORE_REPS
                        },
                        label = { Text("Lighter, more reps") },
                    )
                    SelectionChip(
                        selected = effectiveAdjustment == WorkoutAdjustment.HEAVIER_FEWER_REPS,
                        onClick = {
                            adjustment = if (adjustment == WorkoutAdjustment.HEAVIER_FEWER_REPS) null else WorkoutAdjustment.HEAVIER_FEWER_REPS
                        },
                        enabled = canGoHarder && heavierAvailable,
                        label = { Text("Heavier, fewer reps") },
                    )
                    SelectionChip(
                        selected = effectiveAdjustment == WorkoutAdjustment.HARDER,
                        onClick = {
                            adjustment = if (adjustment == WorkoutAdjustment.HARDER) null else WorkoutAdjustment.HARDER
                        },
                        enabled = canGoHarder,
                        label = { Text("Harder") },
                    )
                }
                Text(
                    adjustmentExplanation(effectiveAdjustment, canGoHarder),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (canGoHarder && !heavierAvailable) Text(
                    "No heavier weight is available for today's workout.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (deferred) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ) {
                Column(
                    Modifier.padding(Space.md),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Text("High joint pain. Take a rest day", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tan's Fitness App defers sessions when joint pain is high. If symptoms persist or worsen, check with your clinician.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            FilledTonalButton(
                onClick = onRestDay,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
            ) {
                Text("Return to training plan", style = MaterialTheme.typography.labelLarge)
            }
        } else {
            val highlighted = lighter || effectiveAdjustment != null
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                contentColor = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    Modifier.padding(Space.md),
                    verticalArrangement = Arrangement.spacedBy(Space.xxs),
                ) {
                    Text(
                        sessionOutcomeTitle(lighter, effectiveAdjustment),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        sessionOutcomeBody(lighter, effectiveAdjustment, flashes == Severity.MILD && energy >= Severity.MILD),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            PrimaryButton(
                text = "Start",
                onClick = { onStart(CheckIn(sleep, energy, flashes, pain, effectiveAdjustment)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeverityChoices(
    title: String,
    selected: Severity,
    labels: List<String>,
    onSelect: (Severity) -> Unit,
) {
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(Space.xs))
            Text(
                labels[selected.ordinal],
                style = MaterialTheme.typography.labelMedium,
                color = if (selected == Severity.NONE) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.primary,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Severity.entries.forEachIndexed { index, severity ->
                SelectionChip(
                    selected = selected == severity,
                    onClick = { onSelect(severity) },
                    label = { Text(labels[index]) },
                )
            }
        }
    }
}

private fun WorkoutAdjustment?.isHarderOption(): Boolean =
    this == WorkoutAdjustment.HARDER || this == WorkoutAdjustment.HEAVIER_FEWER_REPS

private fun adjustmentExplanation(adjustment: WorkoutAdjustment?, canGoHarder: Boolean): String = when (adjustment) {
    WorkoutAdjustment.EASIER -> "Lowers sets and steps down weight where available."
    WorkoutAdjustment.HARDER -> "Adds a set or extra reps to today's main exercises."
    WorkoutAdjustment.LIGHTER_MORE_REPS -> "Steps down weight and adds reps so total work stays steady."
    WorkoutAdjustment.HEAVIER_FEWER_REPS -> "Steps up weight and lowers reps for strength-focused sets."
    null -> if (canGoHarder) "Keep your planned sets, reps, and weights."
    else "Harder options pause when symptoms or joint pain are present."
}

private fun sessionOutcomeTitle(lighter: Boolean, adjustment: WorkoutAdjustment?): String = when {
    lighter -> "Lighter session ready"
    adjustment == WorkoutAdjustment.EASIER -> "Easier pace selected"
    adjustment == WorkoutAdjustment.HARDER -> "Extra challenge selected"
    adjustment == WorkoutAdjustment.LIGHTER_MORE_REPS -> "Lighter weight, more reps"
    adjustment == WorkoutAdjustment.HEAVIER_FEWER_REPS -> "Heavier weight, fewer reps"
    else -> "Standard session ready"
}

private fun sessionOutcomeBody(
    lighter: Boolean,
    adjustment: WorkoutAdjustment?,
    mildCombo: Boolean,
): String = when {
    lighter && adjustment == WorkoutAdjustment.EASIER ->
        "Today's session switches to a lighter pace with fewer sets and gentler loads."
    lighter && adjustment == WorkoutAdjustment.LIGHTER_MORE_REPS ->
        "Today's session switches to a lighter pace, trading a step down in weight for extra reps."
    lighter ->
        "Today's session will switch to a lighter pace with fewer sets and gentler loads."
    adjustment == WorkoutAdjustment.EASIER ->
        "Sets and weights step down slightly so you can move comfortably today."
    adjustment == WorkoutAdjustment.HARDER ->
        "Main exercises step up in sets and reps within your equipment and health limits."
    adjustment == WorkoutAdjustment.LIGHTER_MORE_REPS ->
        "Loaded exercises step down in weight with extra reps per set."
    adjustment == WorkoutAdjustment.HEAVIER_FEWER_REPS ->
        "Loaded exercises step up safely in weight with fewer reps per set."
    mildCombo ->
        "Mild hot flashes and lower energy may soften today's pace depending on your profile."
    else ->
        "Your planned sets, reps, and weights stay right on track."
}
