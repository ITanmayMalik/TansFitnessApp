package com.alderrhythm.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.i18n.tr

/** 8-point spacing scale. [sm] (12) is only for padding inside compact controls. */
internal object Space {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

private val MinTouchTarget = 48.dp

/** Top-of-screen title with an optional supporting line. */
@Composable
internal fun ScreenHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Text(
            title,
            modifier = Modifier.semantics { heading() },
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineLarge,
        )
        if (subtitle != null) {
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** Title of a group of content, with an optional action or value at the end of the row. */
@Composable
internal fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            modifier = Modifier.weight(1f).semantics { heading() },
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleLarge,
        )
        trailing?.invoke()
    }
}

/** Bordered full-width card with 16 dp padding and 8 dp between children. Tappable when [onClick] is given. */
@Composable
internal fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val color = MaterialTheme.colorScheme.surfaceContainerLowest
    val contentColor = MaterialTheme.colorScheme.onSurface
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs), content = content)
    }
    if (onClick == null) {
        Surface(modifier.fillMaxWidth(), shape, color, contentColor, border = border, content = body)
    } else {
        Surface(
            onClick,
            modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
            shape = shape,
            color = color,
            contentColor = contentColor,
            border = border,
            content = body,
        )
    }
}

/** One headline number with its caption. Give it Modifier.weight(1f) to line several up in a row. */
@Composable
internal fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.padding(horizontal = Space.sm, vertical = Space.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                value,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            )
            Text(
                label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** Small read-only tag, such as equipment or duration. */
@Composable
internal fun InfoPill(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = Space.sm, vertical = Space.xxs),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Effort on a 1-5 scale: solid segments for the level, hollow ones for the rest, and the number in words. */
@Composable
internal fun EffortMeter(level: Int, modifier: Modifier = Modifier) {
    val shown = level.coerceIn(1, 5)
    val description = tr("Effort $shown out of 5")
    val shape = RoundedCornerShape(Space.xxs)
    Row(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
            repeat(5) { index ->
                val segment = Modifier.size(width = Space.md, height = Space.xs)
                Box(
                    if (index < shown) segment.background(MaterialTheme.colorScheme.primary, shape)
                    else segment.border(1.dp, MaterialTheme.colorScheme.outline, shape),
                )
            }
        }
        Text(
            "Effort $shown/5",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** The main action of a screen: full width, at least 48 dp tall, and grows with large font sizes. */
@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick,
        modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
    ) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
    }
}
