package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.ExercisePreference
import com.alderrhythm.app.domain.ExerciseReaction
import com.alderrhythm.app.i18n.tr

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseReactionButtons(
    reaction: ExerciseReaction?,
    onReaction: (ExerciseReaction?) -> Unit,
    subject: String,
    enabled: Boolean = true,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        listOf(ExerciseReaction.MORE, ExerciseReaction.LESS).forEach { option ->
            val chosen = reaction == option
            val description = tr(if (option == ExerciseReaction.MORE) "More of $subject" else "Less of $subject")
            SelectionChip(
                selected = chosen,
                enabled = enabled,
                onClick = { onReaction(option.takeUnless { chosen }) },
                modifier = Modifier.semantics { contentDescription = description },
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        RhythmIcon(
                            if (option == ExerciseReaction.MORE) RhythmSymbol.THUMB_UP else RhythmSymbol.THUMB_DOWN,
                            Modifier.size(18.dp),
                        )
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
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text("In future plans", style = MaterialTheme.typography.titleMedium)
        Text(
            "Choose whether to see this exercise more, less, or keep it in Starred.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ExerciseReactionButtons(preference.reaction, onReaction, "this exercise", enabled)
        val starDescription = tr(if (preference.starred) "Remove from Starred" else "Add to Starred")
        SelectionChip(
            selected = preference.starred,
            enabled = enabled,
            onClick = onStar,
            modifier = Modifier.semantics { contentDescription = starDescription },
            label = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    RhythmIcon(RhythmSymbol.STAR, Modifier.size(18.dp))
                    Text(if (preference.starred) "Starred" else "Add to Starred")
                }
            },
        )
    }
}
