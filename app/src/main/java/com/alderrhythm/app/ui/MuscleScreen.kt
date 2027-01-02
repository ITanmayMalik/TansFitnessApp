package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.Exercise
import com.alderrhythm.app.domain.TargetUnit
import com.alderrhythm.app.domain.WeightUnit
import com.alderrhythm.app.domain.Workout
import com.alderrhythm.app.engine.DEFAULT_WEEKLY_SET_TARGET
import com.alderrhythm.app.engine.MovementRole
import com.alderrhythm.app.engine.MuscleGroup
import com.alderrhythm.app.engine.MuscleWeeklyStats
import com.alderrhythm.app.engine.musclesFor
import com.alderrhythm.app.engine.plannableMovementById
import com.alderrhythm.app.engine.weeklyMuscleIntensity
import com.alderrhythm.app.engine.weeklyMuscleStats
import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.i18n.tr
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToLong

private data class ExerciseContribution(
    val exercise: Exercise,
    val primarySets: Int,
    val secondarySets: Int,
    val volumeGrams: Long,
) {
    val effectiveSets: Double get() = primarySets + secondarySets * 0.5
    val totalSets: Int get() = primarySets + secondarySets
}

private data class MuscleDetailData(
    val contributions: List<ExerciseContribution>,
    val lastEverExercise: Exercise?,
    val lastTrainedAt: Long?,
)

private data class WeekTrendPoint(
    val shortLabel: String,
    val fullLabel: String,
    val effectiveSets: Double,
    val volumeGrams: Long,
)

private const val TREND_WEEKS = 6

@Composable
internal fun MuscleScreen(
    history: List<Workout>,
    unit: WeightUnit = WeightUnit.LB,
    onBack: (() -> Unit)? = null,
    onTrainMuscle: ((String) -> Unit)? = null,
) {
    val today = rememberToday()
    val zone = remember { ZoneId.systemDefault() }
    val statsByMuscle = remember(history, today, zone) {
        weeklyMuscleStats(history, today, zone)
    }
    val intensity = remember(history, today, zone) {
        weeklyMuscleIntensity(history, today, zone)
    }

    var selectedMuscleKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSideName by rememberSaveable { mutableStateOf<String?>(null) }
    var overviewTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Both, 1 = Front, 2 = Back
    var trendMetric by rememberSaveable { mutableIntStateOf(0) } // 0 = Sets, 1 = Volume

    val selectedRegion = selectedMuscleKey?.let(BodyRegion::fromKey)
    val selectedMuscle = selectedMuscleKey?.let(MuscleGroup::fromKey)

    BackHandler(enabled = selectedRegion != null && selectedMuscle != null) {
        selectedMuscleKey = null
    }

    fun openMuscle(region: BodyRegion, side: BodySide? = null) {
        selectedMuscleKey = region.key
        selectedSideName = (side?.takeIf { it in region.sides() } ?: region.defaultSide()).name
    }

    if (selectedRegion != null && selectedMuscle != null) {
        val preferredSide = selectedSideName?.let { name ->
            BodySide.entries.firstOrNull { it.name == name }
        }?.takeIf { it in selectedRegion.sides() } ?: selectedRegion.defaultSide()

        val muscleStats = statsByMuscle[selectedMuscle] ?: MuscleWeeklyStats(selectedMuscle)
        val detail = remember(history, selectedMuscle, today, zone) {
            buildMuscleDetail(history, selectedMuscle, today, zone)
        }
        val trend = remember(history, selectedMuscle, today, zone) {
            buildSixWeekTrend(history, selectedMuscle, today, zone)
        }

        MuscleDetailView(
            region = selectedRegion,
            muscle = selectedMuscle,
            stats = muscleStats,
            detail = detail,
            trend = trend,
            intensity = intensity,
            activeSide = preferredSide,
            onToggleSide = { nextSide -> selectedSideName = nextSide.name },
            trendMetric = trendMetric,
            onTrendMetricChange = { trendMetric = it },
            unit = unit,
            today = today,
            zone = zone,
            onBack = { selectedMuscleKey = null },
            onTrainMuscle = onTrainMuscle,
        )
    } else {
        MuscleOverviewView(
            statsByMuscle = statsByMuscle,
            intensity = intensity,
            overviewTab = overviewTab,
            onOverviewTabChange = { overviewTab = it },
            unit = unit,
            today = today,
            zone = zone,
            onBack = onBack,
            onSelectRegion = ::openMuscle,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleOverviewView(
    statsByMuscle: Map<MuscleGroup, MuscleWeeklyStats>,
    intensity: Map<String, Float>,
    overviewTab: Int,
    onOverviewTabChange: (Int) -> Unit,
    unit: WeightUnit,
    today: LocalDate,
    zone: ZoneId,
    onBack: (() -> Unit)?,
    onSelectRegion: (BodyRegion, BodySide?) -> Unit,
) {
    val sideways = isShortLandscape()
    val totalMuscles = MuscleGroup.entries.size
    val trained = remember(statsByMuscle) {
        statsByMuscle.values
            .filter { it.totalSets > 0 }
            .sortedWith(
                compareByDescending<MuscleWeeklyStats> { it.effectiveSets }
                    .thenByDescending { it.volumeGrams }
                    .thenByDescending { it.lastTrainedAt ?: 0L }
                    .thenBy { it.muscle.label },
            )
    }
    val untrained = remember(statsByMuscle) {
        MuscleGroup.entries.filter { (statsByMuscle[it]?.totalSets ?: 0) == 0 }
    }
    val weeklyEffectiveSets = remember(trained) {
        trained.sumOf { it.effectiveSets }
    }
    val weeklyVolume = remember(trained) {
        trained.sumOf { it.volumeGrams }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (onBack != null) SectionBack("Back", onBack)
        ScreenHeader(
            title = "Muscles",
            subtitle = "This week's heat map. Tap any muscle for sets, volume, and trend.",
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            StatTile("${trained.size} / $totalMuscles", "Trained", Modifier.weight(1f))
            StatTile(formatSetsNumber(weeklyEffectiveSets), "Effective sets", Modifier.weight(1f))
            StatTile(formatVolume(weeklyVolume, unit), "Volume", Modifier.weight(1f))
        }
        if (weeklyVolume == 0L && trained.isNotEmpty()) {
            Text(
                "Only bodyweight sets were logged this week, so loaded volume is 0 ${unit.suffix}.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                translate = false,
            )
        }

        // Body heat map card
        AppCard {
            SegmentedPillBar(
                options = listOf("Both", "Front", "Back"),
                selectedIndex = overviewTab,
                onSelect = onOverviewTabChange,
            )
            val mapModifier = if (sideways) Modifier.fillMaxWidth().height(260.dp) else Modifier.fillMaxWidth()
            when (overviewTab) {
                1 -> Box(mapModifier, contentAlignment = Alignment.Center) {
                    BodyFigure(
                        side = BodySide.FRONT,
                        modifier = if (sideways) Modifier.height(260.dp) else Modifier.fillMaxWidth(0.62f),
                        intensity = intensity,
                        heatMap = true,
                        onSelect = { key -> BodyRegion.fromKey(key)?.let { onSelectRegion(it, BodySide.FRONT) } },
                    )
                }
                2 -> Box(mapModifier, contentAlignment = Alignment.Center) {
                    BodyFigure(
                        side = BodySide.BACK,
                        modifier = if (sideways) Modifier.height(260.dp) else Modifier.fillMaxWidth(0.62f),
                        intensity = intensity,
                        heatMap = true,
                        onSelect = { key -> BodyRegion.fromKey(key)?.let { onSelectRegion(it, BodySide.BACK) } },
                    )
                }
                else -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    BodyMap(
                        modifier = if (sideways) Modifier.widthIn(max = 280.dp) else Modifier.fillMaxWidth(),
                        intensity = intensity,
                        heatMap = true,
                        onSelectRegion = { region, side -> onSelectRegion(region, side) },
                    )
                }
            }
            BodyHeatLegend()
            Text(
                "Primary sets count 1.0 and secondary sets count 0.5 toward the 10-set weekly guide.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (trained.isEmpty()) {
            AppCard {
                Text(
                    "No sets logged this week yet",
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Complete a workout and your muscle heat map will light up here. Tap any muscle below to inspect its history.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            SectionHeader(
                title = "Trained this week",
                trailing = { InfoPill("${trained.size}") },
            )
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                trained.forEach { stats ->
                    MuscleSummaryRow(
                        stats = stats,
                        unit = unit,
                        today = today,
                        zone = zone,
                        onClick = {
                            BodyRegion.fromKey(stats.muscle.key)?.let { onSelectRegion(it, null) }
                        },
                    )
                }
            }
        }

        if (untrained.isNotEmpty()) {
            SectionHeader(
                title = if (trained.isEmpty()) "All muscles" else "Rested this week",
                trailing = { InfoPill("${untrained.size}") },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                untrained.forEach { muscle ->
                    SelectionChip(
                        selected = false,
                        onClick = {
                            BodyRegion.fromKey(muscle.key)?.let { onSelectRegion(it, null) }
                        },
                        label = { Text(muscle.label) },
                    )
                }
            }
        }

        Spacer(Modifier.height(Space.xs))
    }
}

@Composable
private fun MuscleSummaryRow(
    stats: MuscleWeeklyStats,
    unit: WeightUnit,
    today: LocalDate,
    zone: ZoneId,
    onClick: () -> Unit,
) {
    val progress = (stats.effectiveSets / DEFAULT_WEEKLY_SET_TARGET).toFloat().coerceIn(0f, 1f)
    val setsText = formatSetsNumber(stats.effectiveSets)
    val lastText = formatLastTrained(stats.lastTrainedAt, today, zone)
    val roleLine = buildString {
        append("${stats.primarySets} primary")
        if (stats.secondarySets > 0) append(" · ${stats.secondarySets} secondary")
    }

    AppCard(onClick = onClick) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Text(
                    stats.muscle.label,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    roleLine,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    translate = false,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "$setsText sets",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                )
                Text(
                    lastText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    translate = false,
                )
            }
            RhythmIcon(
                RhythmSymbol.NEXT,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HeatProgressBar(progress = progress, color = MaterialTheme.colorScheme.primary)
        if (stats.volumeGrams > 0L) {
            Text(
                "Volume: ${formatVolume(stats.volumeGrams, unit)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                translate = false,
            )
        }
    }
}

@Composable
private fun MuscleDetailView(
    region: BodyRegion,
    muscle: MuscleGroup,
    stats: MuscleWeeklyStats,
    detail: MuscleDetailData,
    trend: List<WeekTrendPoint>,
    intensity: Map<String, Float>,
    activeSide: BodySide,
    onToggleSide: (BodySide) -> Unit,
    trendMetric: Int,
    onTrendMetricChange: (Int) -> Unit,
    unit: WeightUnit,
    today: LocalDate,
    zone: ZoneId,
    onBack: () -> Unit,
    onTrainMuscle: ((String) -> Unit)?,
) {
    val sideways = isShortLandscape()
    val availableSides = remember(region) { region.sides() }
    val heatLevel = intensity[muscle.key] ?: 0f
    val statusText = when {
        heatLevel <= 0f -> "Rested this week"
        heatLevel < 0.34f -> "Lightly trained"
        heatLevel < 0.67f -> "Moderately trained"
        else -> "Trained hard"
    }
    val volumeDisplay = when {
        stats.volumeGrams > 0L -> formatVolume(stats.volumeGrams, unit)
        stats.totalSets > 0 -> "Bodyweight"
        else -> formatVolume(0L, unit)
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionBack("Muscles", onBack)
                if (availableSides.size > 1) {
                    val nextSide = if (activeSide == BodySide.FRONT) BodySide.BACK else BodySide.FRONT
                    SelectionChip(
                        selected = false,
                        onClick = { onToggleSide(nextSide) },
                        label = { Text(if (nextSide == BodySide.FRONT) "Show front" else "Show back") },
                    )
                }
            }

            // Zoomed hero card
            AppCard {
                BodyMuscleZoom(
                    region = region,
                    intensity = intensity,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (sideways) 180.dp else 220.dp),
                    preferredSide = activeSide,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                        Text(
                            muscle.label,
                            color = MaterialTheme.colorScheme.onBackground,
                            style = MaterialTheme.typography.headlineLarge,
                        )
                        Text(
                            statusText,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    InfoPill("${formatSetsNumber(stats.effectiveSets)} sets/wk")
                }
            }

            // 2x2 stat grid so large fonts and narrow phones never clip
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    StatTile("${detail.contributions.size}", "Exercises", Modifier.weight(1f))
                    StatTile(formatSetsNumber(stats.effectiveSets), "Weekly sets", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    StatTile(volumeDisplay, "Volume", Modifier.weight(1f))
                    StatTile(formatLastTrained(detail.lastTrainedAt, today, zone), "Last trained", Modifier.weight(1f))
                }
            }

            // Primary vs secondary contribution card
            if (stats.totalSets > 0) {
                AppCard {
                    SectionHeader(title = "Weekly breakdown")
                    val totalRaw = stats.totalSets.coerceAtLeast(1)
                    val primaryShare = stats.primarySets.toFloat() / totalRaw
                    val secondaryShare = stats.secondarySets.toFloat() / totalRaw
                    val secondaryColor = lerp(
                        MaterialTheme.colorScheme.outline,
                        MaterialTheme.colorScheme.primary,
                        0.45f,
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Primary sets (1.0x)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${stats.primarySets}",
                            style = MaterialTheme.typography.titleMedium,
                            translate = false,
                        )
                    }
                    HeatProgressBar(progress = primaryShare, color = MaterialTheme.colorScheme.primary)

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Secondary sets (0.5x)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${stats.secondarySets}",
                            style = MaterialTheme.typography.titleMedium,
                            translate = false,
                        )
                    }
                    HeatProgressBar(progress = secondaryShare, color = secondaryColor)

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val guideProgress = (stats.effectiveSets / DEFAULT_WEEKLY_SET_TARGET).toFloat().coerceIn(0f, 1f)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Weekly guide (10 effective sets)",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            "${formatSetsNumber(stats.effectiveSets)} / 10",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            translate = false,
                        )
                    }
                    HeatProgressBar(progress = guideProgress, color = MaterialTheme.colorScheme.primary)
                }
            }

            // Exercises contributing this week
            AppCard {
                SectionHeader(
                    title = "Exercises this week",
                    trailing = if (detail.contributions.isNotEmpty()) {
                        { InfoPill("${detail.contributions.size}") }
                    } else null,
                )
                if (detail.contributions.isEmpty()) {
                    val lastEx = detail.lastEverExercise
                    if (lastEx != null) {
                        Text(
                            "Not trained in the past 7 days.",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "Most recent: ${lastEx.name} (${formatLastTrained(detail.lastTrainedAt, today, zone)})",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            translate = false,
                        )
                    } else {
                        Text(
                            "No exercises logged yet for this muscle.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    val topEffective = detail.contributions.maxOf { it.effectiveSets }.coerceAtLeast(0.5)
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        detail.contributions.forEachIndexed { index, item ->
                            if (index > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            val roleLabel = when {
                                item.primarySets > 0 && item.secondarySets > 0 -> "Primary and secondary"
                                item.primarySets > 0 -> "Primary"
                                else -> "Secondary"
                            }
                            val barColor = if (item.primarySets > 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                lerp(MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.primary, 0.45f)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        item.exercise.name,
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${item.totalSets} ${if (item.totalSets == 1) "set" else "sets"}",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelLarge,
                                        translate = false,
                                    )
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        roleLabel,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    if (item.volumeGrams > 0L) {
                                        Text(
                                            formatVolume(item.volumeGrams, unit),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelSmall,
                                            translate = false,
                                        )
                                    }
                                }
                                HeatProgressBar(
                                    progress = (item.effectiveSets / topEffective).toFloat().coerceIn(0f, 1f),
                                    color = barColor,
                                )
                            }
                        }
                    }
                }
            }

            // 6-week trend card
            AppCard {
                SectionHeader(title = "6-week trend")
                SegmentedPillBar(
                    options = listOf("Sets", "Volume"),
                    selectedIndex = trendMetric,
                    onSelect = onTrendMetricChange,
                )
                TrendLineChart(
                    points = trend,
                    showVolume = trendMetric == 1,
                    unit = unit,
                )
            }

            Spacer(Modifier.height(Space.xs))
        }

        if (onTrainMuscle != null) {
            Surface(
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = Space.md, vertical = if (sideways) Space.xs else Space.sm),
                ) {
                    PrimaryButton(
                        text = "Build workout for ${muscle.label}",
                        onClick = { onTrainMuscle(muscle.key) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val clamped = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Canvas(
        modifier
            .fillMaxWidth()
            .height(Space.xs)
            .clip(RoundedCornerShape(Space.xxs))
            .clearAndSetSemantics { },
    ) {
        drawRect(track)
        if (clamped > 0f) {
            drawRect(color, size = size.copy(width = size.width * clamped))
        }
    }
}

@Composable
private fun TrendLineChart(
    points: List<WeekTrendPoint>,
    showVolume: Boolean,
    unit: WeightUnit,
) {
    val values = remember(points, showVolume, unit) {
        points.map { point ->
            if (showVolume) point.volumeGrams / unit.gramsPerUnit
            else point.effectiveSets
        }
    }
    val maxVal = values.maxOrNull() ?: 0.0
    val hasData = maxVal > 0.0
    val chartDescription = remember(points, values, showVolume, unit) {
        val metric = if (showVolume) "volume" else "effective sets"
        val items = points.zip(values).joinToString(", ") { (point, value) ->
            val formatted = if (showVolume) formatVolume(point.volumeGrams, unit) else formatSetsNumber(value)
            "${point.fullLabel}: $formatted"
        }
        tr("6-week $metric trend.") + " $items"
    }

    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val pointSurface = MaterialTheme.colorScheme.surfaceContainerLowest
    val fillTop = lineColor.copy(alpha = 0.24f)
    val fillBottom = lineColor.copy(alpha = 0.02f)

    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (!hasData) {
            Text(
                if (showVolume) "No loaded volume logged in the past 6 weeks."
                else "No sets logged in the past 6 weeks.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            val topLabel = if (showVolume) {
                formatVolume(points.maxOf { it.volumeGrams }, unit)
            } else {
                "${formatSetsNumber(maxVal)} sets"
            }
            val latestPoint = points.last()
            val latestLabel = if (showVolume) {
                "This week: ${formatVolume(latestPoint.volumeGrams, unit)}"
            } else {
                "This week: ${formatSetsNumber(latestPoint.effectiveSets)} sets"
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Peak: $topLabel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    translate = false,
                )
                Text(
                    latestLabel,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    translate = false,
                )
            }
        }

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(144.dp)
                .semantics { contentDescription = chartDescription },
        ) {
            val padX = 12.dp.toPx()
            val padTop = 12.dp.toPx()
            val padBottom = 12.dp.toPx()
            val drawW = (size.width - padX * 2f).coerceAtLeast(1f)
            val drawH = (size.height - padTop - padBottom).coerceAtLeast(1f)
            val bottomY = padTop + drawH

            // Horizontal reference lines
            repeat(3) { step ->
                val y = padTop + drawH * (step / 2f)
                drawLine(gridColor, Offset(padX, y), Offset(padX + drawW, y), strokeWidth = 1.dp.toPx())
            }

            if (points.isEmpty()) return@Canvas
            val coords = values.mapIndexed { index, value ->
                val x = if (points.size == 1) padX + drawW / 2f
                else padX + drawW * index / (points.size - 1).toFloat()
                val ratio = if (!hasData) 0f else (value / maxVal).toFloat().coerceIn(0f, 1f)
                val y = bottomY - drawH * ratio
                Offset(x, y)
            }

            if (hasData && coords.size >= 2) {
                val area = Path().apply {
                    moveTo(coords.first().x, bottomY)
                    coords.forEach { lineTo(it.x, it.y) }
                    lineTo(coords.last().x, bottomY)
                    close()
                }
                drawPath(
                    area,
                    Brush.verticalGradient(listOf(fillTop, fillBottom), startY = padTop, endY = bottomY),
                )
                val strokePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    coords.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    strokePath,
                    color = lineColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            } else if (!hasData) {
                drawLine(
                    color = gridColor,
                    start = Offset(padX, bottomY),
                    end = Offset(padX + drawW, bottomY),
                    strokeWidth = 2.dp.toPx(),
                )
            }

            coords.forEachIndexed { index, point ->
                val isCurrent = index == coords.lastIndex
                val radius = if (isCurrent) 5.5.dp.toPx() else 3.5.dp.toPx()
                if (hasData) {
                    drawCircle(pointSurface, radius = radius + 2.dp.toPx(), center = point)
                    drawCircle(lineColor, radius = radius, center = point)
                } else {
                    drawCircle(gridColor, radius = 3.dp.toPx(), center = point)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            points.forEachIndexed { index, point ->
                Text(
                    point.shortLabel,
                    color = if (index == points.lastIndex) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.labelSmall,
                    translate = false,
                )
            }
        }
    }
}

private fun isWarmUpOrCoolDownId(exerciseId: String): Boolean {
    val role = plannableMovementById(exerciseId)?.role
    return role == MovementRole.WARM_UP || role == MovementRole.COOL_DOWN
}

private fun setVolumeGrams(amount: Int, unit: TargetUnit, grams: Int?, pieces: Int): Long =
    if (unit == TargetUnit.REPS && grams != null && grams > 0 && amount > 0) {
        grams.toLong() * pieces.coerceAtLeast(1) * amount.toLong()
    } else {
        0L
    }

private fun buildMuscleDetail(
    history: List<Workout>,
    muscle: MuscleGroup,
    today: LocalDate,
    zone: ZoneId,
): MuscleDetailData {
    val weekStart = today.minusDays(6)
    var lastTrainedAt: Long? = null
    var lastEverExercise: Exercise? = null
    val perExercise = LinkedHashMap<String, ExerciseContribution>()

    val finished = history
        .asSequence()
        .filter { it.finishedAt != null && it.sets.isNotEmpty() }
        .sortedByDescending { it.finishedAt ?: 0L }

    for (workout in finished) {
        val finishedAt = workout.finishedAt ?: continue
        for (set in workout.sets.sortedByDescending { it.loggedAt }) {
            if (isWarmUpOrCoolDownId(set.exercise.id)) continue
            val targets = musclesFor(set.exercise.id) ?: continue
            val isPrimary = muscle in targets.primary
            val isSecondary = muscle in targets.secondary
            if (!isPrimary && !isSecondary) continue

            val timestamp = set.loggedAt.takeIf { it > 0L } ?: finishedAt
            if (lastTrainedAt == null || timestamp > lastTrainedAt) {
                lastTrainedAt = timestamp
                lastEverExercise = set.exercise
            }
            val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
            if (date.isBefore(weekStart) || date.isAfter(today)) continue

            val volume = if (isPrimary) {
                setVolumeGrams(set.amount, set.exercise.targetUnit, set.load.grams, set.load.pieces)
            } else {
                0L
            }
            val existing = perExercise[set.exercise.id]
            perExercise[set.exercise.id] = if (existing == null) {
                ExerciseContribution(
                    exercise = set.exercise,
                    primarySets = if (isPrimary) 1 else 0,
                    secondarySets = if (isSecondary) 1 else 0,
                    volumeGrams = volume,
                )
            } else {
                existing.copy(
                    primarySets = existing.primarySets + if (isPrimary) 1 else 0,
                    secondarySets = existing.secondarySets + if (isSecondary) 1 else 0,
                    volumeGrams = existing.volumeGrams + volume,
                )
            }
        }
    }

    val sorted = perExercise.values.sortedWith(
        compareByDescending<ExerciseContribution> { it.effectiveSets }
            .thenByDescending { it.volumeGrams }
            .thenBy { it.exercise.name },
    )
    return MuscleDetailData(sorted, lastEverExercise, lastTrainedAt)
}

private fun buildSixWeekTrend(
    history: List<Workout>,
    muscle: MuscleGroup,
    today: LocalDate,
    zone: ZoneId,
): List<WeekTrendPoint> {
    val setsBuckets = DoubleArray(TREND_WEEKS)
    val volumeBuckets = LongArray(TREND_WEEKS)
    val labelFormatter = DateTimeFormatter.ofPattern("d MMM", AppLanguage.locale)

    for (workout in history) {
        val finishedAt = workout.finishedAt ?: continue
        if (workout.sets.isEmpty()) continue
        for (set in workout.sets) {
            if (isWarmUpOrCoolDownId(set.exercise.id)) continue
            val targets = musclesFor(set.exercise.id) ?: continue
            val isPrimary = muscle in targets.primary
            val isSecondary = muscle in targets.secondary
            if (!isPrimary && !isSecondary) continue

            val timestamp = set.loggedAt.takeIf { it > 0L } ?: finishedAt
            val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
            val daysAgo = ChronoUnit.DAYS.between(date, today).toInt()
            if (daysAgo !in 0 until TREND_WEEKS * 7) continue

            val bucket = TREND_WEEKS - 1 - (daysAgo / 7)
            if (isPrimary) {
                setsBuckets[bucket] += 1.0
                volumeBuckets[bucket] += setVolumeGrams(
                    set.amount,
                    set.exercise.targetUnit,
                    set.load.grams,
                    set.load.pieces,
                )
            } else {
                setsBuckets[bucket] += 0.5
            }
        }
    }

    return (0 until TREND_WEEKS).map { index ->
        val weeksAgo = TREND_WEEKS - 1 - index
        val endDate = today.minusDays(weeksAgo * 7L)
        val shortLabel = if (weeksAgo == 0) "Now" else "${weeksAgo}w"
        val fullLabel = if (weeksAgo == 0) "This week" else "Week ending ${endDate.format(labelFormatter)}"
        WeekTrendPoint(
            shortLabel = shortLabel,
            fullLabel = fullLabel,
            effectiveSets = setsBuckets[index],
            volumeGrams = volumeBuckets[index],
        )
    }
}

private fun formatSetsNumber(value: Double): String {
    val rounded = (value * 10.0).roundToLong() / 10.0
    return if (abs(rounded - rounded.toLong().toDouble()) < 0.05) {
        rounded.toLong().toString()
    } else {
        NumberFormat.getNumberInstance(AppLanguage.locale).apply {
            maximumFractionDigits = 1
            minimumFractionDigits = 1
        }.format(rounded)
    }
}

private fun formatVolume(volumeGrams: Long, unit: WeightUnit): String {
    if (volumeGrams <= 0L) return "0 ${unit.suffix}"
    val value = volumeGrams / unit.gramsPerUnit
    return when {
        value >= 10_000.0 -> {
            val formatted = NumberFormat.getNumberInstance(AppLanguage.locale).apply {
                maximumFractionDigits = 1
            }.format(value / 1_000.0)
            "${formatted}k ${unit.suffix}"
        }
        value >= 100.0 -> {
            val formatted = NumberFormat.getIntegerInstance(AppLanguage.locale).format(value.roundToLong())
            "$formatted ${unit.suffix}"
        }
        else -> {
            val formatted = NumberFormat.getNumberInstance(AppLanguage.locale).apply {
                maximumFractionDigits = 1
            }.format(value)
            "$formatted ${unit.suffix}"
        }
    }
}

private fun formatLastTrained(lastTrainedAt: Long?, today: LocalDate, zone: ZoneId): String {
    if (lastTrainedAt == null) return "Never"
    val date = Instant.ofEpochMilli(lastTrainedAt).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(date, today).toInt()
    return when {
        days <= 0 -> "Today"
        days == 1 -> "Yesterday"
        days < 7 -> "$days days ago"
        days < 14 -> "1 week ago"
        days < 28 -> "${days / 7} weeks ago"
        date.year == today.year -> date.format(DateTimeFormatter.ofPattern("d MMM", AppLanguage.locale))
        else -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy", AppLanguage.locale))
    }
}
