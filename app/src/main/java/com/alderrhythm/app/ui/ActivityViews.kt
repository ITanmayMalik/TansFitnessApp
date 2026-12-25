package com.alderrhythm.app.ui

import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.i18n.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.WeekSchedule
import java.time.*
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainingCalendar(state: FitnessState) {
    val dark = LocalIsDark.current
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
    // Calm cool-slate styling so Rest days stand out sharply against warm coral Workout days.
    val restFill = if (dark) Color(0xFF1A202E) else Color(0xFFEEF3F8)
    val restBorder = if (dark) Color(0xFF333D54) else Color(0xFFCBD6E4)
    val restText = if (dark) Color(0xFF93A3BD) else Color(0xFF53637C)

    fun isPlanned(date: LocalDate) = date.dayOfWeek.value in training && date.toString() != state.restDayDate
    val monthActiveCount = remember(completed, month) { completed.count { YearMonth.from(it) == month } }
    val weeks = remember(month) {
        val cells = (List(month.atDay(1).dayOfWeek.value - 1) { 0 } + (1..month.lengthOfMonth())).toMutableList()
        while (cells.size % 7 != 0) cells.add(0)
        cells.chunked(7)
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { offset-- }) { RhythmIcon(RhythmSymbol.BACK) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", AppLanguage.locale)), style = MaterialTheme.typography.titleMedium)
                    Text(
                        "$monthActiveCount active day${if (monthActiveCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { offset++ }) { RhythmIcon(RhythmSymbol.NEXT) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                    Text(
                        it,
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    week.forEach { number ->
                        if (number == 0) Spacer(Modifier.weight(1f).aspectRatio(0.84f)) else {
                            val date = month.atDay(number)
                            val done = date in completed
                            val chosen = date == selectedDay
                            val planned = isPlanned(date)
                            val dayStatus = when {
                                done -> "Completed"
                                planned -> "Workout scheduled"
                                else -> "Rest day"
                            }
                            Surface(
                                onClick = { selected = date.toString() },
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp).aspectRatio(0.84f)
                                    .semantics { contentDescription = tr("$date, $dayStatus") },
                                shape = RoundedCornerShape(12.dp),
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
                                    chosen -> BorderStroke(2.2.dp, if (done) MaterialTheme.colorScheme.onSurface else completedColor)
                                    date == today -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                    planned -> BorderStroke(1.3.dp, workoutBorder)
                                    else -> BorderStroke(1.dp, restBorder)
                                },
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                                ) {
                                    Text(
                                        number.toString(),
                                        fontSize = 13.sp,
                                        fontWeight = if (planned || done) FontWeight.ExtraBold else FontWeight.Medium,
                                    )
                                    when {
                                        done -> RhythmIcon(RhythmSymbol.CHECK, Modifier.size(12.dp))
                                        planned -> RhythmIcon(RhythmSymbol.BOLT, Modifier.size(12.dp), tint = completedColor)
                                        else -> RhythmIcon(RhythmSymbol.MOON, Modifier.size(11.dp), tint = restText.copy(alpha = 0.85f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(selectedDay.format(DateTimeFormatter.ofPattern("EEEE, MMM d", AppLanguage.locale)), style = MaterialTheme.typography.titleSmall)
                val selectedDone = selectedDay in completed
                val selectedPlanned = isPlanned(selectedDay)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = when {
                        selectedDone -> completedColor
                        selectedPlanned -> workoutFill
                        else -> restFill
                    },
                    border = if (!selectedDone) BorderStroke(1.dp, if (selectedPlanned) workoutBorder else restBorder) else null,
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RhythmIcon(
                            when {
                                selectedDone -> RhythmSymbol.CHECK
                                selectedPlanned -> RhythmSymbol.BOLT
                                else -> RhythmSymbol.MOON
                            },
                            Modifier.size(12.dp),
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
                workouts.forEach { Text(it.plan.title, style = MaterialTheme.typography.bodyMedium) }
                routes.forEach { Text(it.title, style = MaterialTheme.typography.bodyMedium, translate = it.title == it.kind.label) }
            } else {
                Text(
                    if (isPlanned(selectedDay)) "Scheduled workout" else "Rest & recovery",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CalendarKey("Completed", completedColor, null, RhythmSymbol.CHECK, MaterialTheme.colorScheme.onPrimary)
                CalendarKey("Workout day", workoutFill, workoutBorder, RhythmSymbol.BOLT, completedColor)
                CalendarKey("Rest day", restFill, restBorder, RhythmSymbol.MOON, restText)
            }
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            modifier = Modifier.size(20.dp),
            shape = RoundedCornerShape(6.dp),
            color = fill,
            border = border?.let { BorderStroke(1.dp, it) },
        ) {
            Box(contentAlignment = Alignment.Center) {
                RhythmIcon(symbol, Modifier.size(11.dp), tint = iconTint)
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun BadgeGrid(records: List<Triple<String, Int, List<Int>>>) {
    val tiers = listOf("Bronze","Silver","Gold","Diamond","Platinum")
    val colors = listOf(Color(0xFFAE7046), Color(0xFF929DAE), Color(0xFFD6A62E), Color(0xFF56A7C9), Color(0xFF718C9D))
    val symbols = listOf(RhythmSymbol.FLAME, RhythmSymbol.TROPHY, RhythmSymbol.BOLT, RhythmSymbol.STAR,
        RhythmSymbol.PIN, RhythmSymbol.CENTER, RhythmSymbol.SHOE, RhythmSymbol.CLOCK, RhythmSymbol.CHECK, RhythmSymbol.CALENDAR)
    val earned = records.count { (_, value, thresholds) -> value >= thresholds.first() }
    Text("$earned / ${records.size} badges earned", style = MaterialTheme.typography.titleLarge)
    var detail by remember { mutableStateOf<Int?>(null) }
    BoxWithConstraints {
        val columns = if (maxWidth >= 540.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            records.withIndex().chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (index, badge) ->
                        val (name,count,thresholds) = badge
                        val tier = thresholds.count { count >= it }
                        val color = if (tier == 0) MaterialTheme.colorScheme.outline else colors[tier-1]
                        val next = thresholds.getOrNull(tier)
                        Surface(onClick = { detail = index }, modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, color.copy(alpha = 0.4f))) {
                            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                BadgeMedallion(color, symbols[index], tier > 0)
                                Text(name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                                Text(if (tier == 0) "Not earned" else tiers[tier-1],
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(if (next == null) "Platinum complete" else "$count / $next",
                                    style = MaterialTheme.typography.bodySmall)
                                LinearProgressIndicator(progress = { if (next == null) 1f else (count.toFloat()/next).coerceIn(0f,1f) },
                                    modifier = Modifier.fillMaxWidth().height(4.dp), color = color)
                            }
                        }
                    }
                    repeat(columns-row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    detail?.let { i ->
        val (name, count, thresholds) = records[i]
        AlertDialog(onDismissRequest = { detail = null }, title = { Text(name) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Your progress: $count")
                thresholds.forEachIndexed { index, target ->
                    Text("${tiers[index]}  /  $target${if (count >= target) "  Earned" else ""}")
                }
            } },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } })
    }
}

@Composable
private fun BadgeMedallion(color: Color, symbol: RhythmSymbol, earned: Boolean) {
    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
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
        Box(Modifier.offset(y = (-7).dp)) { RhythmIcon(symbol, Modifier.size(30.dp), tint = Color.White) }
    }
}
