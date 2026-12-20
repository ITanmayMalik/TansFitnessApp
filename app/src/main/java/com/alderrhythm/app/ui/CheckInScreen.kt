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
internal fun CheckInScreen(onPreview: (CheckIn) -> Unit) {
    var sleep by rememberSaveable { mutableStateOf(Severity.NONE) }
    var energy by rememberSaveable { mutableStateOf(Severity.NONE) }
    var flashes by rememberSaveable { mutableStateOf(Severity.NONE) }
    var pain by rememberSaveable { mutableStateOf(Severity.NONE) }

    Text("How are you today?", style = MaterialTheme.typography.headlineLarge)
    Text("Your answers help set the pace for this session.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    SeverityChoices("Poor sleep", sleep) { sleep = it }
    SeverityChoices("Low energy", energy) { energy = it }
    SeverityChoices("Hot flashes", flashes) { flashes = it }
    SeverityChoices("Joint pain", pain) { pain = it }
    Button(
        onClick = { onPreview(CheckIn(sleep, energy, flashes, pain)) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) { Text("Preview session") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeverityChoices(title: String, selected: Severity, onSelect: (Severity) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Severity.entries.forEach { severity ->
                    FilterChip(selected = selected == severity, onClick = { onSelect(severity) }, label = { Text(label(severity)) })
                }
            }
        }
    }
}
