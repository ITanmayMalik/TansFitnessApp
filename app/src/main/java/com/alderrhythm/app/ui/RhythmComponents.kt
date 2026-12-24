package com.alderrhythm.app.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alderrhythm.app.Routes
import com.alderrhythm.app.domain.*
import java.text.NumberFormat

internal enum class RhythmTab(val route: String, val title: String, val symbol: RhythmSymbol) {
    PLAN(Routes.PLAN, "Plan", RhythmSymbol.CALENDAR),
    TRACK(Routes.TRACK, "Track", RhythmSymbol.PIN),
    LIBRARY(Routes.LIBRARY, "Workouts", RhythmSymbol.PLAY),
    HISTORY(Routes.HISTORY, "Activity", RhythmSymbol.TROPHY),
    PROFILE(Routes.PROFILE, "Profile", RhythmSymbol.PERSON),
}

internal enum class RhythmSymbol {
    CALENDAR,
    BOOK,
    CHART,
    PERSON,
    BACK,
    NEXT,
    MARK,
    CLOCK,
    PIN,
    CENTER,
    EXPAND,
    PLAY,
    TROPHY,
    FLAME,
    SHOE,
    HEART,
    SHARE,
    CHECK,
    STAR,
    THUMB_UP,
    THUMB_DOWN,
    BOLT,
    PLUS,
    SWAP,
    PAUSE,
    MOON,
}

@Composable
internal fun RhythmIcon(symbol: RhythmSymbol, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Canvas(modifier.size(22.dp)) {
        val stroke = Stroke(2.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x: Float, y: Float, endX: Float, endY: Float, w: Float = 2.05f) =
            drawLine(tint, Offset(x, y), Offset(endX, endY), w, StrokeCap.Round)
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            when (symbol) {
                RhythmSymbol.CENTER -> {
                    drawCircle(tint, radius = 7f, center = Offset(12f, 12f), style = stroke)
                    drawCircle(tint, radius = 2.5f, center = Offset(12f, 12f))
                    line(12f, 1f, 12f, 5f); line(12f, 19f, 12f, 23f)
                    line(1f, 12f, 5f, 12f); line(19f, 12f, 23f, 12f)
                }
                RhythmSymbol.EXPAND -> {
                    line(3f, 9f, 3f, 3f); line(3f, 3f, 9f, 3f)
                    line(15f, 3f, 21f, 3f); line(21f, 3f, 21f, 9f)
                    line(21f, 15f, 21f, 21f); line(21f, 21f, 15f, 21f)
                    line(9f, 21f, 3f, 21f); line(3f, 21f, 3f, 15f)
                }
                RhythmSymbol.CALENDAR -> {
                    drawRoundRect(tint, Offset(3.5f, 5f), Size(17f, 15.5f), CornerRadius(3.5f), style = stroke)
                    line(3.5f, 10f, 20.5f, 10f)
                    line(8f, 3f, 8f, 7f)
                    line(16f, 3f, 16f, 7f)
                    line(8.2f, 14.8f, 10.6f, 17.2f)
                    line(10.6f, 17.2f, 15.8f, 13f)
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
                    drawPath(book, tint, style = stroke)
                    line(12f, 6f, 12f, 21f)
                }
                RhythmSymbol.CHART -> {
                    line(4f, 4f, 4f, 20f)
                    line(4f, 20f, 20.5f, 20f)
                    line(8f, 15f, 12f, 11f)
                    line(12f, 11f, 15f, 13.5f)
                    line(15f, 13.5f, 20.5f, 6.5f)
                }
                RhythmSymbol.PERSON -> {
                    drawCircle(tint, radius = 3.6f, center = Offset(12f, 7.3f), style = stroke)
                    drawArc(tint, 180f, 180f, false, Offset(4.5f, 13.6f), Size(15f, 12.6f), style = stroke)
                }
                RhythmSymbol.BACK, RhythmSymbol.NEXT -> {
                    val end = if (symbol == RhythmSymbol.BACK) 5f else 19f
                    val middle = if (symbol == RhythmSymbol.BACK) 11f else 13f
                    line(5f, 12f, 19f, 12f)
                    line(middle, 6f, end, 12f)
                    line(middle, 18f, end, 12f)
                }
                RhythmSymbol.MARK -> {
                    val wave = Path().apply {
                        moveTo(2.5f, 13.5f)
                        lineTo(6.5f, 13.5f)
                        lineTo(9.2f, 6.5f)
                        lineTo(13.2f, 18f)
                        lineTo(16.2f, 10.5f)
                        lineTo(18.5f, 13.5f)
                        lineTo(21.5f, 13.5f)
                    }
                    drawPath(wave, tint, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                RhythmSymbol.CLOCK -> {
                    drawCircle(tint, radius = 8.5f, center = Offset(12f, 12f), style = stroke)
                    line(12f, 7f, 12f, 12f)
                    line(12f, 12f, 15.5f, 14.2f)
                }
                RhythmSymbol.PIN -> {
                    val pin = Path().apply {
                        moveTo(12f, 21f)
                        cubicTo(7.8f, 16.4f, 5.2f, 12.8f, 5.2f, 9.6f)
                        cubicTo(5.2f, 5.8f, 8.2f, 3f, 12f, 3f)
                        cubicTo(15.8f, 3f, 18.8f, 5.8f, 18.8f, 9.6f)
                        cubicTo(18.8f, 12.8f, 16.2f, 16.4f, 12f, 21f)
                        close()
                    }
                    drawPath(pin, tint, style = stroke)
                    drawCircle(tint, radius = 2.6f, center = Offset(12f, 9.6f), style = stroke)
                }
                RhythmSymbol.PLAY -> {
                    val tri = Path().apply {
                        moveTo(8.5f, 6f)
                        lineTo(18.5f, 12f)
                        lineTo(8.5f, 18f)
                        close()
                    }
                    drawPath(tri, tint, style = Stroke(1.9f, join = StrokeJoin.Round))
                }
                RhythmSymbol.TROPHY -> {
                    val cup = Path().apply {
                        moveTo(7f, 4.5f)
                        lineTo(17f, 4.5f)
                        lineTo(16f, 11.2f)
                        cubicTo(15.6f, 13.8f, 13.8f, 15f, 12f, 15f)
                        cubicTo(10.2f, 15f, 8.4f, 13.8f, 8f, 11.2f)
                        close()
                    }
                    drawPath(cup, tint, style = stroke)
                    drawArc(tint, 90f, 180f, false, Offset(4f, 6f), Size(4.2f, 5.4f), style = stroke)
                    drawArc(tint, -90f, 180f, false, Offset(15.8f, 6f), Size(4.2f, 5.4f), style = stroke)
                    line(12f, 15f, 12f, 19.2f)
                    line(8.2f, 19.5f, 15.8f, 19.5f)
                }
                RhythmSymbol.FLAME -> {
                    val flame = Path().apply {
                        moveTo(12.2f, 3.2f)
                        cubicTo(15.4f, 6.4f, 18f, 9.4f, 18f, 13.4f)
                        cubicTo(18f, 17.4f, 15.4f, 20.5f, 12f, 20.5f)
                        cubicTo(8.6f, 20.5f, 6f, 17.4f, 6f, 13.6f)
                        cubicTo(6f, 11f, 7.2f, 9f, 8.6f, 7.6f)
                        cubicTo(8.9f, 9.4f, 9.7f, 10.2f, 10.4f, 10.2f)
                        cubicTo(10f, 7.4f, 10.8f, 5f, 12.2f, 3.2f)
                        close()
                    }
                    drawPath(flame, tint, style = stroke)
                }
                RhythmSymbol.SHOE -> {
                    val shoe = Path().apply {
                        moveTo(4f, 16.5f)
                        lineTo(19.5f, 16.5f)
                        cubicTo(20.6f, 16.5f, 20.8f, 14.5f, 19.2f, 13.6f)
                        lineTo(14.5f, 11f)
                        lineTo(11f, 7.2f)
                        lineTo(7.4f, 9.2f)
                        lineTo(5.6f, 7.6f)
                        lineTo(4f, 11.4f)
                        close()
                    }
                    drawPath(shoe, tint, style = stroke)
                    line(4f, 19.3f, 19.5f, 19.3f)
                }
                RhythmSymbol.HEART -> {
                    val heart = Path().apply {
                        moveTo(12f, 19.5f)
                        cubicTo(7f, 15.8f, 3.8f, 13f, 3.8f, 9.2f)
                        cubicTo(3.8f, 6.6f, 5.8f, 4.8f, 8.2f, 4.8f)
                        cubicTo(9.9f, 4.8f, 11.3f, 5.7f, 12f, 7.1f)
                        cubicTo(12.7f, 5.7f, 14.1f, 4.8f, 15.8f, 4.8f)
                        cubicTo(18.2f, 4.8f, 20.2f, 6.6f, 20.2f, 9.2f)
                        cubicTo(20.2f, 13f, 17f, 15.8f, 12f, 19.5f)
                        close()
                    }
                    drawPath(heart, tint, style = stroke)
                }
                RhythmSymbol.SHARE -> {
                    line(12f, 15f, 12f, 4f)
                    line(8f, 8f, 12f, 4f)
                    line(16f, 8f, 12f, 4f)
                    val tray = Path().apply {
                        moveTo(5f, 13.5f)
                        lineTo(5f, 19f)
                        lineTo(19f, 19f)
                        lineTo(19f, 13.5f)
                    }
                    drawPath(tray, tint, style = stroke)
                }
                RhythmSymbol.CHECK -> {
                    line(5f, 12.6f, 10f, 17.5f, 2.3f)
                    line(10f, 17.5f, 19.5f, 6.8f, 2.3f)
                }
                RhythmSymbol.THUMB_UP, RhythmSymbol.THUMB_DOWN -> {
                    val thumb = Path().apply {
                        moveTo(8f, 20f); lineTo(8f, 10f); lineTo(12f, 3f)
                        cubicTo(15f, 3f, 15f, 5f, 14f, 9f)
                        lineTo(20f, 9f); cubicTo(22f, 9f, 22f, 11f, 21f, 13f)
                        lineTo(19f, 19f); lineTo(17f, 20f); close()
                        moveTo(3f, 10f); lineTo(6f, 10f); lineTo(6f, 20f); lineTo(3f, 20f); close()
                    }
                    if (symbol == RhythmSymbol.THUMB_DOWN) {
                        withTransform({ rotate(180f, Offset(12f, 12f)) }) { drawPath(thumb, tint, style = stroke) }
                    } else drawPath(thumb, tint, style = stroke)
                }
                RhythmSymbol.STAR -> {
                    val star = Path().apply {
                        moveTo(12f, 3.5f)
                        lineTo(14.6f, 8.8f)
                        lineTo(20.4f, 9.6f)
                        lineTo(16.2f, 13.6f)
                        lineTo(17.2f, 19.4f)
                        lineTo(12f, 16.6f)
                        lineTo(6.8f, 19.4f)
                        lineTo(7.8f, 13.6f)
                        lineTo(3.6f, 9.6f)
                        lineTo(9.4f, 8.8f)
                        close()
                    }
                    drawPath(star, tint, style = stroke)
                }
                RhythmSymbol.BOLT -> {
                    val bolt = Path().apply {
                        moveTo(13.4f, 3f)
                        lineTo(5.8f, 13.2f)
                        lineTo(11.6f, 13.2f)
                        lineTo(10.6f, 21f)
                        lineTo(18.2f, 10.8f)
                        lineTo(12.4f, 10.8f)
                        close()
                    }
                    drawPath(bolt, tint, style = stroke)
                }
                RhythmSymbol.PLUS -> {
                    line(12f, 5f, 12f, 19f, 2.2f)
                    line(5f, 12f, 19f, 12f, 2.2f)
                }
                RhythmSymbol.SWAP -> {
                    line(4.5f, 8.5f, 19.5f, 8.5f)
                    line(16f, 5f, 19.5f, 8.5f)
                    line(19.5f, 15.5f, 4.5f, 15.5f)
                    line(8f, 19f, 4.5f, 15.5f)
                }
                RhythmSymbol.PAUSE -> {
                    line(8.5f, 5.5f, 8.5f, 18.5f, 2.6f)
                    line(15.5f, 5.5f, 15.5f, 18.5f, 2.6f)
                }
                RhythmSymbol.MOON -> {
                    val moon = Path().apply {
                        moveTo(15.6f, 4.2f)
                        cubicTo(10.5f, 4.4f, 6.4f, 8.6f, 6.4f, 13.7f)
                        cubicTo(6.4f, 17.5f, 9.5f, 20.5f, 13.4f, 20.5f)
                        cubicTo(16.7f, 20.5f, 19.5f, 18.4f, 20.4f, 15.4f)
                        cubicTo(16.7f, 16.0f, 13.3f, 13.0f, 13.5f, 9.2f)
                        cubicTo(13.6f, 7.2f, 14.4f, 5.5f, 15.6f, 4.2f)
                        close()
                    }
                    drawPath(moon, tint, style = stroke)
                }
            }
        }
    }
}

@Composable
internal fun RhythmNavigation(active: String?, onTab: (String) -> Unit) {
    val iconsOnly = isShortLandscape()
    // Five labels share one row, so their text stops growing before "Workouts" would be cut off.
    val labelSize = (12f * minOf(1f, 1.1f / LocalDensity.current.fontScale)).sp
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 14.dp,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
            contentAlignment = Alignment.Center,
        ) {
        Row(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = if (iconsOnly) 4.dp else 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (tab in RhythmTab.entries) {
                val selected = active == tab.route
                val iconTint by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "Tab icon",
                )
                val pillColor by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    label = "Tab pill",
                )
                val textTint by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "Tab label",
                )
                val isCenter = tab == RhythmTab.LIBRARY
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = if (iconsOnly) 48.dp else 66.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = rippleOrNull(),
                            role = Role.Tab,
                            onClick = { onTab(tab.route) },
                        )
                        .semantics { contentDescription = tab.title }
                        .padding(vertical = if (iconsOnly) 2.dp else 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    if (isCenter) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .then(
                                    if (selected) Modifier.background(pumpHeroGradient())
                                    else Modifier.background(MaterialTheme.colorScheme.secondary),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            RhythmIcon(
                                tab.symbol,
                                modifier = Modifier.size(21.dp),
                                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSecondary,
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(pillColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            RhythmIcon(tab.symbol, modifier = Modifier.size(24.dp), tint = iconTint)
                        }
                    }
                    if (!iconsOnly) Text(
                        tab.title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = labelSize,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        ),
                        color = textTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun rippleOrNull() = ripple(bounded = true)

@Composable
internal fun SegmentedPillBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { index, title ->
                val selected = index == selectedIndex
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .selectable(selected, role = Role.Tab) { onSelect(index) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shadowElevation = if (selected) 2.dp else 0.dp,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionBack(title: String, onBack: () -> Unit) {
    TextButton(
        onClick = onBack,
        contentPadding = PaddingValues(end = 14.dp),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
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
    WorkoutStyle.BALANCED -> "Balanced mix"
    WorkoutStyle.STRENGTH -> "Strength focus"
    WorkoutStyle.FULL_BODY -> "Full body"
    WorkoutStyle.UPPER_LOWER -> "Upper & lower split"
    WorkoutStyle.CORE_MOBILITY -> "Core & mobility"
    WorkoutStyle.CARDIO_CONDITIONING -> "Cardio & conditioning"
    EquipmentPreference.BALANCED -> "Balanced mix"
    EquipmentPreference.MORE_EQUIPMENT -> "More equipment"
    EquipmentPreference.MORE_DUMBBELLS -> "More dumbbells"
    EquipmentPreference.MORE_KETTLEBELLS -> "More kettlebells"
    EquipmentPreference.MOSTLY_BODYWEIGHT -> "Mostly bodyweight"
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
