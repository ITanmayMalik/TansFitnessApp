package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.engine.WeekSchedule

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkoutsPerWeekPicker(selected: Int, onChange: (Int) -> Unit, enabled: Boolean = true) {
    var showCustom by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf("") }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..7).forEach { count ->
            FilterChip(
                selected = selected == count, onClick = { onChange(count) }, enabled = enabled,
                label = { Text(count.toString()) }, modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        FilterChip(
            selected = selected > 7, enabled = enabled,
            onClick = { custom = selected.takeIf { it > 7 }?.toString().orEmpty(); showCustom = true },
            label = { Text(if (selected > 7) "$selected (custom)" else "+ Custom") },
            modifier = Modifier.heightIn(min = 48.dp),
        )
    }
    if (showCustom) {
        val count = custom.toIntOrNull()?.takeIf { it in 8..WeekSchedule.MAX_SESSIONS }
        AlertDialog(
            onDismissRequest = { showCustom = false },
            title = { Text("Custom workouts per week") },
            text = {
                OutlinedTextField(
                    value = custom, onValueChange = { custom = it.filter(Char::isDigit).take(2) },
                    label = { Text("8 to ${WeekSchedule.MAX_SESSIONS} workouts") },
                    supportingText = { Text("Some days will have two sessions.") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                Button(
                    onClick = { count?.let(onChange); showCustom = false }, enabled = count != null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Use count") }
            },
            dismissButton = {
                TextButton(onClick = { showCustom = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            },
        )
    }
}
