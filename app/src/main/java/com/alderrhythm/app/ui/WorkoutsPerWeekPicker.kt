package com.alderrhythm.app.ui

import androidx.compose.ui.text.style.TextAlign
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (1..8).chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { count ->
                    SelectionChip(
                        selected = if (count == 8) selected > 7 else selected == count,
                        enabled = enabled,
                        onClick = {
                            if (count == 8) {
                                custom = selected.takeIf { it > 7 }?.toString().orEmpty()
                                showCustom = true
                            } else onChange(count)
                        },
                        label = {
                            Text(if (count == 8) if (selected > 7) selected.toString() else "+" else count.toString(),
                                Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                }
            }
        }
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
