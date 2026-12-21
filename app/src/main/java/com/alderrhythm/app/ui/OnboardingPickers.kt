package com.alderrhythm.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun OnboardingNameCard(name: String, onNameChange: (String) -> Unit) {
    val displayName = name.trim()
    val initials = displayName.split(Regex("""\s+""")).take(2)
        .mapNotNull { it.firstOrNull()?.uppercase() }.joinToString("")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(76.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (initials.isEmpty()) RhythmIcon(RhythmSymbol.PERSON, Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer)
                else Text(initials, style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(
                if (displayName.isEmpty()) "Your profile" else "Hi, $displayName",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            OutlinedTextField(
                name, onNameChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Preferred name") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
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
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f).height(rowHeight * 5).clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(rowHeight)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)))
                LazyColumn(
                    state = state,
                    flingBehavior = rememberSnapFlingBehavior(state),
                    contentPadding = PaddingValues(vertical = rowHeight * 2),
                    modifier = Modifier.fillMaxSize().semantics { contentDescription = "$label wheel" },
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
                            Modifier.fillMaxWidth().height(rowHeight)
                                .selectable(selected = selected, onClick = { moveTo(index) }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(format(values.first + index),
                                modifier = Modifier.padding(horizontal = 4.dp).graphicsLayer {
                                    val away = (distance / 2f).coerceIn(0f, 1f)
                                    scaleX = 1f - away * 0.24f
                                    scaleY = scaleX
                                    alpha = 1f - away * 0.30f
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = lerp(centerColor, edgeColor, distance.coerceIn(0f, 1f)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(
                    enabled = centerIndex > 0,
                    onClick = { moveTo(centerIndex - 1) },
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Decrease $label" },
                ) { RhythmIcon(RhythmSymbol.BACK, Modifier.graphicsLayer { rotationZ = 90f }) }
                FilledTonalIconButton(
                    enabled = centerIndex < values.last - values.first,
                    onClick = { moveTo(centerIndex + 1) },
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Increase $label" },
                ) { RhythmIcon(RhythmSymbol.NEXT, Modifier.graphicsLayer { rotationZ = 90f }) }
            }
        }
    }
}
