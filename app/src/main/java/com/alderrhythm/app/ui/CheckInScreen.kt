package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.CheckIn
import com.alderrhythm.app.domain.Severity

@Composable
internal fun CheckInScreen(onPreview: (CheckIn) -> Unit, onRestDay: () -> Unit = {}) {
    var sleep by rememberSaveable { mutableStateOf(Severity.NONE) }
    var energy by rememberSaveable { mutableStateOf(Severity.NONE) }
    var flashes by rememberSaveable { mutableStateOf(Severity.NONE) }
    var pain by rememberSaveable { mutableStateOf(Severity.NONE) }
    val deferred = pain == Severity.HIGH
    val lighter = !deferred && (pain >= Severity.MODERATE || listOf(sleep, energy, flashes).any { it >= Severity.MODERATE })

    Text("How are you today?", style = MaterialTheme.typography.headlineLarge)
    Text(
        "Four quick questions. If you feel rough, today's workout gets lighter. If you feel good, nothing changes.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SeverityChoices("How did you sleep?", sleep, listOf("Well", "A bit off", "Poorly", "Barely slept")) { sleep = it }
    SeverityChoices("How is your energy?", energy, listOf("Good", "A bit low", "Low", "Very low")) { energy = it }
    SeverityChoices("Any hot flashes today?", flashes, listOf("None", "A few", "Quite a few", "Constant")) { flashes = it }
    SeverityChoices("Any joint pain?", pain, listOf("None", "Mild", "Moderate", "Strong")) { pain = it }
    if (deferred) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("High joint pain. Take a rest day", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tan's Fitness App defers sessions when joint pain is high. If symptoms persist or worsen, check with your clinician.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        FilledTonalButton(
            onClick = onRestDay,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text("Return to training plan") }
    } else {
        if (lighter) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    "Today's session will switch to a lighter pace with fewer sets and gentler loads.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Button(
            onClick = { onPreview(CheckIn(sleep, energy, flashes, pain)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text("Preview session") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeverityChoices(title: String, selected: Severity, labels: List<String>, onSelect: (Severity) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Severity.entries.forEachIndexed { index, severity ->
                    SelectionChip(
                        selected = selected == severity,
                        onClick = { onSelect(severity) },
                        label = { Text(labels[index]) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}
