package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseReactionButtons(
    reaction: ExerciseReaction?,
    onReaction: (ExerciseReaction?) -> Unit,
    subject: String,
    enabled: Boolean = true,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(ExerciseReaction.MORE, ExerciseReaction.LESS).forEach { option ->
            val chosen = reaction == option
            SelectionChip(
                selected = chosen,
                enabled = enabled,
                onClick = { onReaction(option.takeUnless { chosen }) },
                modifier = Modifier.semantics {
                    contentDescription = if (option == ExerciseReaction.MORE) "More of $subject" else "Less of $subject"
                },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RhythmIcon(if (option == ExerciseReaction.MORE) RhythmSymbol.THUMB_UP else RhythmSymbol.THUMB_DOWN,
                            Modifier.size(18.dp))
                        Text(if (option == ExerciseReaction.MORE) "More" else "Less")
                    }
                },
            )
        }
    }
}

@Composable
internal fun ExercisePreferenceControls(
    preference: ExercisePreference,
    onStar: () -> Unit,
    onReaction: (ExerciseReaction?) -> Unit,
    enabled: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("In future plans", style = MaterialTheme.typography.labelLarge)
        ExerciseReactionButtons(preference.reaction, onReaction, "this exercise", enabled)
        SelectionChip(
            selected = preference.starred, enabled = enabled, onClick = onStar,
            label = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RhythmIcon(RhythmSymbol.STAR, Modifier.size(18.dp))
                    Text(if (preference.starred) "Starred" else "Add to Starred")
                }
            },
        )
    }
}
