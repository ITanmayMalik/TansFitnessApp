package com.alderrhythm.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.Routes
import com.alderrhythm.app.domain.*
import java.text.NumberFormat

internal enum class RhythmTab(val route: String, val title: String, val symbol: RhythmSymbol) {
    PLAN(Routes.PLAN, "Plan", RhythmSymbol.CALENDAR),
    LIBRARY(Routes.LIBRARY, "Library", RhythmSymbol.BOOK),
    HISTORY(Routes.HISTORY, "Activity", RhythmSymbol.CHART),
    PROFILE(Routes.PROFILE, "Profile", RhythmSymbol.PERSON),
}

internal enum class RhythmSymbol { CALENDAR, BOOK, CHART, PERSON, BACK, NEXT, MARK, CLOCK }

@Composable
internal fun RhythmIcon(symbol: RhythmSymbol, modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(24.dp)) {
        val stroke = Stroke(1.7f, cap = StrokeCap.Round)
        fun line(x: Float, y: Float, endX: Float, endY: Float) =
            drawLine(color, Offset(x, y), Offset(endX, endY), 1.7f, StrokeCap.Round)
        scale(size.width / 24, size.height / 24, pivot = Offset.Zero) {
            when (symbol) {
                RhythmSymbol.CALENDAR -> {
                    drawRoundRect(color, Offset(3f, 5f), Size(18f, 16f), CornerRadius(3f), style = stroke)
                    line(3f, 10f, 21f, 10f)
                    line(8f, 3f, 8f, 7f)
                    line(16f, 3f, 16f, 7f)
                    line(8f, 15f, 10.5f, 17.5f)
                    line(10.5f, 17.5f, 16f, 13.5f)
                }
                RhythmSymbol.BOOK -> {
                    val book = Path().apply {
                        moveTo(12f, 6f)
                        cubicTo(8f, 3f, 5f, 4f, 3f, 5f)
                        lineTo(3f, 19f)
                        cubicTo(6f, 18f, 9f, 18f, 12f, 21f)
                        cubicTo(15f, 18f, 18f, 18f, 21f, 19f)
                        lineTo(21f, 5f)
                        cubicTo(18f, 4f, 15f, 4f, 12f, 6f)
                    }
                    drawPath(book, color, style = stroke)
                    line(12f, 6f, 12f, 21f)
                }
                RhythmSymbol.CHART -> {
                    line(4f, 4f, 4f, 20f)
                    line(4f, 20f, 21f, 20f)
                    line(8f, 15f, 12f, 11f)
                    line(12f, 11f, 15f, 13.5f)
                    line(15f, 13.5f, 21f, 6.5f)
                }
                RhythmSymbol.PERSON -> {
                    drawCircle(color, radius = 3.5f, center = Offset(12f, 7f), style = stroke)
                    drawArc(color, 180f, 180f, false, Offset(4.5f, 13.5f), Size(15f, 13f), style = stroke)
                }
                RhythmSymbol.BACK, RhythmSymbol.NEXT -> {
                    val end = if (symbol == RhythmSymbol.BACK) 5f else 19f
                    val middle = if (symbol == RhythmSymbol.BACK) 11f else 13f
                    line(5f, 12f, 19f, 12f)
                    line(middle, 6f, end, 12f)
                    line(middle, 18f, end, 12f)
                }
                RhythmSymbol.MARK -> {
                    val rise = Path().apply {
                        moveTo(3.5f, 16.5f)
                        cubicTo(7.5f, 16.5f, 8.8f, 11.5f, 12.2f, 11.5f)
                        cubicTo(15.6f, 11.5f, 16.5f, 6.8f, 20.5f, 6.8f)
                    }
                    val arc = Path().apply {
                        moveTo(4.5f, 19.6f)
                        cubicTo(9f, 19.6f, 12f, 15.6f, 19.5f, 14.5f)
                    }
                    drawPath(rise, color, style = Stroke(2.1f, cap = StrokeCap.Round))
                    drawPath(arc, color, style = Stroke(1.5f, cap = StrokeCap.Round))
                    drawCircle(color, 1.5f, Offset(20.1f, 4.4f))
                }
                RhythmSymbol.CLOCK -> {
                    drawCircle(color, radius = 8.5f, center = Offset(12f, 12f), style = stroke)
                    line(12f, 7f, 12f, 12f)
                    line(12f, 12f, 15.5f, 14f)
                }
            }
        }
    }
}

@Composable
internal fun RhythmNavigation(active: String?, onTab: (String) -> Unit) {
    Surface(shadowElevation = 7.dp, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp) {
            for (tab in RhythmTab.entries) {
                NavigationBarItem(
                    selected = active == tab.route,
                    onClick = { onTab(tab.route) },
                    icon = { RhythmIcon(tab.symbol) },
                    label = { Text(tab.title) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun SectionBack(title: String, onBack: () -> Unit) {
    TextButton(onClick = onBack, contentPadding = PaddingValues(end = 14.dp)) {
        RhythmIcon(RhythmSymbol.BACK)
        Spacer(Modifier.width(8.dp))
        Text(title)
    }
}

internal fun label(value: Any): String = when (value) {
    AgeRange.UNDER_40 -> "Under 40"
    AgeRange.AGE_40_49 -> "40–49"
    AgeRange.AGE_50_59 -> "50–59"
    AgeRange.AGE_60_69 -> "60–69"
    AgeRange.AGE_70_PLUS -> "70+"
    WeightUnit.LB -> "Pounds (lb)"
    WeightUnit.KG -> "Kilograms (kg)"
    else -> value.toString().lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

internal fun loadLabel(load: Load, unit: WeightUnit): String = listOfNotNull(
    load.machine?.let(::label) ?: label(load.kind),
    load.grams?.let { grams ->
        val weight = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }.format(unit.fromGrams(grams))
        "$weight ${unit.suffix}"
    },
    load.band?.let(::label),
    if (load.pieces > 1) "× ${load.pieces}" else null,
).joinToString(" · ")

@Composable
internal fun <T> Choices(
    title: String, values: List<T>, selected: T, unit: WeightUnit = WeightUnit.LB, onSelect: (T) -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    values.forEach { value ->
        Row(
            Modifier.fillMaxWidth().selectable(selected == value, role = Role.RadioButton) { onSelect(value) }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (value is Load) loadLabel(value, unit) else label(value as Any), Modifier.weight(1f))
            RadioButton(selected == value, onClick = null)
        }
    }
}

@Composable
internal fun Toggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}
