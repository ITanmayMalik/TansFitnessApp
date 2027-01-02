package com.alderrhythm.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.i18n.tr
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun OnboardingNameCard(name: String, onNameChange: (String) -> Unit) {
    val displayName = name.trim()
    val initials = displayName.split(Regex("""\s+""")).take(2)
        .mapNotNull { it.firstOrNull()?.uppercase() }.joinToString("")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(Space.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Box(
                Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (initials.isEmpty()) {
                    RhythmIcon(
                        RhythmSymbol.PERSON,
                        Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                } else {
                    Text(
                        initials,
                        translate = false,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            if (displayName.isEmpty()) {
                Text(
                    "Your profile",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    "${tr("Hi")}, $displayName",
                    translate = false,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Preferred name") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        }
    }
}

/** A bounded, snapping wheel with tap and step controls as alternatives to swiping. */
@Composable
internal fun OnboardingWheel(
    label: String,
    values: IntRange,
    initialValue: Int,
    format: (Int) -> String,
    onValueChange: (Int) -> Unit,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initialValue.coerceIn(values) - values.first)
    val scope = rememberCoroutineScope()
    val updatedOnChange by rememberUpdatedState(onValueChange)
    val rowHeight = (48 * LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp
    val wheelDescription = tr("$label wheel")
    val decreaseDescription = tr("Decrease $label")
    val increaseDescription = tr("Increase $label")
    val centerIndex by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
                ?: state.firstVisibleItemIndex
        }
    }
    LaunchedEffect(state, values) {
        var previous = initialValue.coerceIn(values) - values.first
        snapshotFlow { centerIndex }.collect { index ->
            if (index != previous) {
                previous = index
                updatedOnChange(values.first + index)
            }
        }
    }

    fun moveTo(index: Int) {
        scope.launch { state.animateScrollToItem(index.coerceIn(0, values.last - values.first)) }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.padding(horizontal = Space.sm, vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Box(
                Modifier.weight(1f).height(rowHeight * 5).clip(MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
                )
                LazyColumn(
                    state = state,
                    flingBehavior = rememberSnapFlingBehavior(state),
                    contentPadding = PaddingValues(vertical = rowHeight * 2),
                    modifier = Modifier.fillMaxSize().semantics { contentDescription = wheelDescription },
                ) {
                    items(values.last - values.first + 1) { index ->
                        val selected = index == centerIndex
                        val centerColor = MaterialTheme.colorScheme.onPrimaryContainer
                        val edgeColor = MaterialTheme.colorScheme.onSurfaceVariant
                        val distance by remember(state, index) {
                            derivedStateOf {
                                val info = state.layoutInfo
                                val item = info.visibleItemsInfo.firstOrNull { it.index == index }
                                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                                item?.let { abs(it.offset + it.size / 2f - center) / it.size.coerceAtLeast(1) }
                                    ?: 2f
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(rowHeight)
                                .selectable(selected = selected, onClick = { moveTo(index) }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                format(values.first + index),
                                modifier = Modifier.padding(horizontal = Space.xxs).graphicsLayer {
                                    val away = (distance / 2f).coerceIn(0f, 1f)
                                    scaleX = 1f - away * 0.24f
                                    scaleY = scaleX
                                    alpha = 1f - away * 0.30f
                                },
                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                color = lerp(centerColor, edgeColor, distance.coerceIn(0f, 1f)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                FilledTonalIconButton(
                    enabled = centerIndex > 0,
                    onClick = { moveTo(centerIndex - 1) },
                    modifier = Modifier.size(48.dp).semantics { contentDescription = decreaseDescription },
                ) { RhythmIcon(RhythmSymbol.BACK, Modifier.graphicsLayer { rotationZ = 90f }) }
                FilledTonalIconButton(
                    enabled = centerIndex < values.last - values.first,
                    onClick = { moveTo(centerIndex + 1) },
                    modifier = Modifier.size(48.dp).semantics { contentDescription = increaseDescription },
                ) { RhythmIcon(RhythmSymbol.NEXT, Modifier.graphicsLayer { rotationZ = 90f }) }
            }
        }
    }
}
