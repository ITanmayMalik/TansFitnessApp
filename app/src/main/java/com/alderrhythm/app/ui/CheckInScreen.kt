package com.alderrhythm.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.Routes
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.domain.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CheckInScreen(onPreview: (CheckIn) -> Unit) {
    var c by remember { mutableStateOf(CheckIn()) }
    Text("How are you today?", style = MaterialTheme.typography.headlineLarge)
    Text("Your answers adapt this session.")
    SeverityChoices("Poor sleep", c.sleep) { c = c.copy(sleep = it) }
    SeverityChoices("Low energy", c.lowEnergy) { c = c.copy(lowEnergy = it) }
    SeverityChoices("Hot flashes", c.hotFlashes) { c = c.copy(hotFlashes = it) }
    SeverityChoices("Joint pain", c.jointPain) { c = c.copy(jointPain = it) }
    Button(onClick = { onPreview(c) }, modifier = Modifier.fillMaxWidth()) { Text("Preview session") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeverityChoices(title: String, selected: Severity, onSelect: (Severity) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Severity.entries.forEach { severity ->
            FilterChip(selected = selected == severity, onClick = { onSelect(severity) }, label = { Text(label(severity)) })
        }
    }
}
