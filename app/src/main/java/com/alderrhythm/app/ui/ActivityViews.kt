package com.alderrhythm.app.ui

import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.i18n.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.WeekSchedule
import java.time.*
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainingCalendar(state: FitnessState) {
    val today = rememberToday()
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val month = remember(today, offset) { YearMonth.from(today).plusMonths(offset.toLong()) }
    var selected by rememberSaveable(month.toString()) {
        mutableStateOf((if (YearMonth.from(today) == month) today else month.atDay(1)).toString())
    }
    val selectedDay = remember(selected) { LocalDate.parse(selected) }
    val zone = remember { ZoneId.systemDefault() }
    val completed = remember(state.history, state.gpsSessions) {
        (state.history.mapNotNull { it.finishedAt } + state.gpsSessions.map { it.startedAt })
            .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            .toSet()
    }
    val training = remember(state.profile) { state.profile?.let(WeekSchedule::effectiveDays).orEmpty() }
    val completedColor = MaterialTheme.colorScheme.primary
    val workoutFill = MaterialTheme.colorScheme.primaryContainer
    val workoutBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    val workoutText = MaterialTheme.colorScheme.onPrimaryContainer
    val restFill = MaterialTheme.colorScheme.surfaceContainer
    val restBorder = MaterialTheme.colorScheme.outlineVariant
    val restText = MaterialTheme.colorScheme.onSurfaceVariant

    fun isPlanned(date: LocalDate) = date.dayOfWeek.value in training && date.toString() != state.restDayDate
    val monthActiveCount = remember(completed, month) { completed.count { YearMonth.from(it) == month } }
    val weeks = remember(month) {
        val cells = (List(month.atDay(1).dayOfWeek.value - 1) { 0 } + (1..month.lengthOfMonth())).toMutableList()
        while (cells.size % 7 != 0) cells.add(0)
        cells.chunked(7)
    }

    AppCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset-- }, modifier = Modifier.size(Space.xxl)
                .semantics { contentDescription = tr("Previous month") }) { RhythmIcon(RhythmSymbol.BACK) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", AppLanguage.locale)), style = MaterialTheme.typography.titleMedium)
                Text(
                    "$monthActiveCount active day${if (monthActiveCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { offset++ }, modifier = Modifier.size(Space.xxl)
                .semantics { contentDescription = tr("Next month") }) { RhythmIcon(RhythmSymbol.NEXT) }
        }
        // Keep distinct 48 dp targets, even inside a narrow parent. Scroll the grid as one unit.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gridWidth = maxOf(maxWidth, Space.xxl * 7 + Space.xxs * 6)
            Column(Modifier.horizontalScroll(rememberScrollState()).width(gridWidth),
                verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                        Text(
                            it,
                            Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                weeks.forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                        week.forEach { number ->
                            if (number == 0) Spacer(Modifier.weight(1f)) else {
                                val date = month.atDay(number)
                                val done = date in completed
                                val chosen = date == selectedDay
                                val planned = isPlanned(date)
                                val dayStatus = when {
                                    done -> "Completed"
                                    planned -> "Workout scheduled"
                                    else -> "Rest day"
                                }
                                val todaySuffix = if (date == today) ", ${tr("Today")}" else ""
                                Surface(
                                    onClick = { selected = date.toString() },
                                    modifier = Modifier.weight(1f).heightIn(min = Space.xxl)
                                        .semantics { contentDescription = "$date$todaySuffix, ${tr(dayStatus)}"; this.selected = chosen },
                                    shape = MaterialTheme.shapes.small,
                                    color = when {
                                        done -> completedColor
                                        planned -> workoutFill
                                        else -> restFill
                                    },
                                    contentColor = when {
                                        done -> MaterialTheme.colorScheme.onPrimary
                                        planned -> workoutText
                                        else -> restText
                                    },
                                    border = when {
                                        chosen -> BorderStroke(2.dp, if (done) MaterialTheme.colorScheme.onSurface else completedColor)
                                        date == today -> BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
                                        planned -> BorderStroke(1.dp, workoutBorder)
                                        else -> BorderStroke(1.dp, restBorder)
                                    },
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = Space.xxs),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(Space.xxs, Alignment.CenterVertically),
                                    ) {
                                        Text(
                                            number.toString(),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = if (planned || done) FontWeight.ExtraBold else FontWeight.Medium,
                                        )
                                        when {
                                            done -> RhythmIcon(RhythmSymbol.CHECK, Modifier.size(Space.md))
                                            planned -> RhythmIcon(RhythmSymbol.BOLT, Modifier.size(Space.md), tint = completedColor)
                                            else -> RhythmIcon(RhythmSymbol.MOON, Modifier.size(Space.md), tint = restText)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(selectedDay.format(DateTimeFormatter.ofPattern("EEEE, MMM d", AppLanguage.locale)), style = MaterialTheme.typography.titleSmall)
            val selectedDone = selectedDay in completed
            val selectedPlanned = isPlanned(selectedDay)
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = when {
                    selectedDone -> completedColor
                    selectedPlanned -> workoutFill
                    else -> restFill
                },
                border = if (!selectedDone) BorderStroke(1.dp, if (selectedPlanned) workoutBorder else restBorder) else null,
            ) {
                Row(
                    Modifier.padding(horizontal = Space.sm, vertical = Space.xxs),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RhythmIcon(
                        when {
                            selectedDone -> RhythmSymbol.CHECK
                            selectedPlanned -> RhythmSymbol.BOLT
                            else -> RhythmSymbol.MOON
                        },
                        Modifier.size(Space.md),
                        tint = when {
                            selectedDone -> MaterialTheme.colorScheme.onPrimary
                            selectedPlanned -> completedColor
                            else -> restText
                        },
                    )
                    Text(
                        when {
                            selectedDone -> "Completed"
                            selectedPlanned -> "Workout day"
                            else -> "Rest day"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            selectedDone -> MaterialTheme.colorScheme.onPrimary
                            selectedPlanned -> workoutText
                            else -> restText
                        },
                    )
                }
            }
        }
        val workouts = remember(state.history, selectedDay) {
            state.history.filter { w -> w.finishedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } == selectedDay }
        }
        val routes = remember(state.gpsSessions, selectedDay) {
            state.gpsSessions.filter { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() == selectedDay }
        }
        if (workouts.isNotEmpty() || routes.isNotEmpty()) {
            workouts.forEach {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Text(it.plan.title, style = MaterialTheme.typography.titleSmall)
                    val setsLabel = if (it.sets.size == 1) "1 set" else "${it.sets.size} sets"
                    Text(
                        "${it.activeMinutes()} min · $setsLabel",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            routes.forEach {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Text(
                        it.title,
                        style = MaterialTheme.typography.titleSmall,
                        translate = it.title == it.kind.label,
                    )
                    Text(
                        "${formatClock(it.durationSeconds)} · ${"%.2f".format(it.distanceMeters / 1000.0)} km",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Text(
                if (isPlanned(selectedDay)) "Scheduled workout" else "Rest & recovery",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            CalendarKey("Completed", completedColor, null, RhythmSymbol.CHECK, MaterialTheme.colorScheme.onPrimary)
            CalendarKey("Workout day", workoutFill, workoutBorder, RhythmSymbol.BOLT, completedColor)
            CalendarKey("Rest day", restFill, restBorder, RhythmSymbol.MOON, restText)
        }
    }
}

@Composable
private fun CalendarKey(
    label: String,
    fill: Color,
    border: Color?,
    symbol: RhythmSymbol,
    iconTint: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        Surface(
            modifier = Modifier.size(Space.lg),
            shape = MaterialTheme.shapes.extraSmall,
            color = fill,
            border = border?.let { BorderStroke(1.dp, it) },
        ) {
            Box(contentAlignment = Alignment.Center) {
                RhythmIcon(symbol, Modifier.size(Space.md), tint = iconTint)
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BadgeGrid(records: List<Triple<String, Int, List<Int>>>) {
    val tiers = listOf("Bronze", "Silver", "Gold", "Diamond", "Platinum")
    val colors = listOf(Color(0xFFAE7046), Color(0xFF929DAE), Color(0xFFD6A62E), Color(0xFF56A7C9), Color(0xFF718C9D))
    val symbols = listOf(RhythmSymbol.FLAME, RhythmSymbol.TROPHY, RhythmSymbol.BOLT, RhythmSymbol.STAR,
        RhythmSymbol.PIN, RhythmSymbol.CENTER, RhythmSymbol.SHOE, RhythmSymbol.CLOCK, RhythmSymbol.CHECK, RhythmSymbol.CALENDAR)
    val earned = records.count { (_, value, thresholds) -> thresholds.firstOrNull()?.let { value >= it } == true }
    SectionHeader("$earned / ${records.size} badges earned")
    if (records.isEmpty()) {
        AppCard {
            Text(
                "Complete a workout or route to start earning badges.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    var detail by rememberSaveable { mutableStateOf<Int?>(null) }
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints {
        val columns = (maxWidth.value / (160f * fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 3)
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            records.withIndex().chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    row.forEach { (index, badge) ->
                        val (name, count, thresholds) = badge
                        val tier = thresholds.count { count >= it }
                        val symbol = symbols[index % symbols.size]
                        val color = if (tier == 0) MaterialTheme.colorScheme.outline else colors[(tier - 1).coerceAtMost(colors.lastIndex)]
                        val tierLabel = if (tier == 0) "Not earned" else tiers[(tier - 1).coerceAtMost(tiers.lastIndex)]
                        val next = thresholds.getOrNull(tier)
                        val progress = if (next == null) 1f else (count.toFloat() / next.coerceAtLeast(1)).coerceIn(0f, 1f)
                        AppCard(onClick = { detail = index }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Column(
                                Modifier.fillMaxWidth().weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Space.xs),
                            ) {
                                BadgeMedallion(color, symbol, tier > 0)
                                Text(name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                                Text(
                                    tierLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (tier > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    if (next == null) "Platinum complete" else "$count / $next",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth().height(Space.xs).clip(RoundedCornerShape(Space.xxs)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                )
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    detail?.let(records::getOrNull)?.let { (name, count, thresholds) ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(
                        "Your progress: $count",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    thresholds.forEachIndexed { index, target ->
                        val reached = count >= target
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = if (reached) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = if (reached) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        ) {
                            FlowRow(
                                Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(Space.xxs),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (reached) {
                                        RhythmIcon(RhythmSymbol.CHECK, Modifier.size(Space.md), tint = MaterialTheme.colorScheme.primary)
                                    }
                                    Text(tiers.getOrElse(index) { "Tier ${index + 1}" }, style = MaterialTheme.typography.titleSmall)
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(target.toString(), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                                    if (reached) InfoPill("Earned")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detail = null }, modifier = Modifier.heightIn(min = Space.xxl)) { Text("Close") }
            },
        )
    }
}

@Composable
private fun BadgeMedallion(color: Color, symbol: RhythmSymbol, earned: Boolean) {
    Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val ribbon = Path().apply {
                moveTo(w*.24f,w*.60f); lineTo(w*.12f,w*.98f); lineTo(w*.33f,w*.88f); lineTo(w*.44f,w)
                lineTo(w*.51f,w*.63f); close()
                moveTo(w*.49f,w*.63f); lineTo(w*.56f,w); lineTo(w*.67f,w*.88f); lineTo(w*.88f,w*.98f)
                lineTo(w*.76f,w*.60f); close()
            }
            drawPath(ribbon, color.copy(alpha = if (earned) 0.85f else 0.3f))
            drawCircle(Brush.linearGradient(listOf(color.copy(alpha = 0.55f),color,color.copy(alpha = 0.7f))),
                radius = w*.37f, center = Offset(w*.5f,w*.42f))
            drawCircle(Color.White.copy(alpha = 0.65f), radius = w*.30f, center = Offset(w*.5f,w*.42f), style = Stroke(w*.025f))
        }
        Surface(Modifier.offset(y = -Space.xs).size(Space.xl), shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface) {
            Box(contentAlignment = Alignment.Center) { RhythmIcon(symbol, Modifier.size(Space.lg)) }
        }
    }
}
