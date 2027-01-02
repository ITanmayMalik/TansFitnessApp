package com.alderrhythm.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.adjusted
import com.alderrhythm.app.engine.preferenceFor
import com.alderrhythm.app.engine.ratedExerciseIds
import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.targetMusclesLabel
import com.alderrhythm.app.engine.withWorkoutExerciseReactions
import com.alderrhythm.app.i18n.tr
import java.text.DateFormat
import java.util.Date

private val VideoBackdrop = Color(0xFF111318)
/** The play button and time bar under a clip. */
private val VideoControlsHeight = 52.dp

/**
 * The demo sits at the top and is never covered: controls scroll below it and the main action stays at the bottom.
 * Held sideways, the demo takes the left half and the controls the right.
 */
@Composable
internal fun PlayerLayout(
    header: @Composable () -> Unit,
    video: @Composable (Modifier) -> Unit,
    panel: @Composable ColumnScope.() -> Unit,
    /** One line that stays above the dock whatever the panel is scrolled to. */
    pinned: @Composable () -> Unit,
    dock: @Composable () -> Unit,
    /** Width over height of the clip, so the box has no black bars. Null gives the demo its usual share. */
    videoAspect: Float? = null,
) {
    val sideBySide = isSideBySide()
    val fontScale = LocalDensity.current.fontScale
    val scrolling: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Space.md, vertical = Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            content = panel,
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (sideBySide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    header()
                    video(Modifier.weight(1f).fillMaxWidth())
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    scrolling(Modifier.weight(1f))
                    pinned()
                    dock()
                }
            }
        } else {
            // Large text needs more room below, so the demo gives up a little height.
            val share = when {
                fontScale > 1.15f || maxHeight < 700.dp -> 0.4f
                maxHeight < 800.dp -> 0.44f
                else -> 0.48f
            }
            val videoHeight = if (videoAspect != null) {
                minOf(maxHeight * share, maxWidth / videoAspect + VideoControlsHeight)
            } else minOf(maxHeight * share, maxWidth * (16f / 9f))
            Column(Modifier.fillMaxSize()) {
                header()
                video(Modifier.fillMaxWidth().height(videoHeight))
                scrolling(Modifier.weight(1f))
                pinned()
                dock()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerHeader(
    position: String,
    percent: Int,
    elapsed: String,
    voiceOn: Boolean,
    onVoice: () -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = Space.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            SectionBack("Plan", onBack)
            Text("$position · $percent% · $elapsed", style = MaterialTheme.typography.labelLarge, translate = false)
            TextButton(onClick = onVoice, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (voiceOn) "Voice on" else "Voice off")
            }
        }
        LinearProgressIndicator(
            progress = { percent / 100f },
            modifier = Modifier.fillMaxWidth().height(Space.xxs),
            drawStopIndicator = {},
        )
    }
}

/** The movement, fitted whole inside its box, with one small chip in the top corner. */
@Composable
internal fun DemoStage(
    exercise: Exercise,
    reducedMotion: Boolean,
    chip: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val catalog by rememberVideoDemoCatalog()
    val demo = catalog?.find(exercise.id)
    var failed by remember(exercise.id) { mutableStateOf(false) }
    val online = remember(exercise.id) { isNetworkAvailable(context) }
    val drawn = remember(exercise.id) { CoachCatalog.findExact(exercise.id, exercise.name) != null }
    Box(modifier.background(VideoBackdrop), contentAlignment = Alignment.Center) {
        key(exercise.id) {
            when {
                demo != null && online && !failed -> YouTubeLoopPlayer(
                    demo, Modifier.fillMaxSize(), startPaused = reducedMotion, onUnavailable = { failed = true },
                    controlsBelow = true,
                )
                drawn -> AnimatedCoachCard(
                    exercise.id, exercise.name, reducedMotion, Modifier.fillMaxSize(), fillAvailableSpace = true,
                )
                else -> ExerciseThumbnail(exercise.id, exercise.name, Modifier.fillMaxSize())
            }
        }
        Surface(
            Modifier.align(Alignment.TopStart).padding(Space.xs),
            shape = MaterialTheme.shapes.extraSmall,
            color = Color.Black.copy(alpha = 0.75f),
            contentColor = Color.White,
        ) {
            Text(
                chip,
                Modifier.padding(horizontal = Space.xs, vertical = Space.xxs),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** Large timer for timed moves, rest and the countdown. A countdown number fades in once per second. */
@Composable
internal fun ClockBlock(
    label: String,
    value: String,
    reducedMotion: Boolean,
    animate: Boolean = false,
    /** One line, for rest, so the set rows stay on screen. */
    compact: Boolean = false,
) {
    val fade = remember { Animatable(1f) }
    LaunchedEffect(value) {
        if (animate && !reducedMotion) {
            fade.snapTo(0.35f)
            fade.animateTo(1f, tween(180))
        } else fade.snapTo(1f)
    }
    if (compact) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.headlineLarge, translate = false)
        }
        return
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            value,
            Modifier.graphicsLayer { alpha = fade.value },
            style = MaterialTheme.typography.displayMedium,
            translate = false,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseTitle(rx: Prescription, effort: Int, rest: Int, history: List<Workout>, unit: WeightUnit, note: String?) {
    val last = remember(rx.exercise.id, history) { pastSets(rx.exercise.id, history).firstOrNull()?.second?.lastOrNull() }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Text(rx.exercise.name, style = MaterialTheme.typography.titleLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.xxs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            EffortMeter(effort)
            if (rx.sets > 1) Text("$rest sec rest", style = MaterialTheme.typography.labelMedium)
        }
        Text(
            listOfNotNull(
                tr(sessionPhase(rx.exercise).title),
                tr(targetMusclesLabel(rx.exercise)),
                last?.let { "${tr("Last time")}: ${setSummary(it, unit)}" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            translate = false,
        )
        if (note != null) Text(
            "${tr("Note")}: $note",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            translate = false,
        )
    }
}

private fun unitWord(unit: TargetUnit) = if (unit == TargetUnit.SECONDS) "sec" else "reps"

private fun setSummary(log: SetLog, unit: WeightUnit): String =
    "${log.amount} ${tr(unitWord(log.exercise.targetUnit))} · ${tr(loadLabel(log.load, unit))}"

/** Numbered sets with weight and reps. The current one is highlighted and can be changed. */
@Composable
internal fun SetRows(
    rx: Prescription,
    logs: List<SetLog>,
    amount: Int,
    unit: WeightUnit,
    skipped: Boolean,
    enabled: Boolean,
    onAmount: (Int) -> Unit,
    onWeight: () -> Unit,
    /** Opens a logged set (by its number within this exercise) to correct or remove it. */
    onEdit: (Int) -> Unit,
    /** Shown right under the current set, so it is never the part cut off at the bottom of the panel. */
    belowCurrent: @Composable () -> Unit = {},
) {
    val timed = rx.exercise.targetUnit == TargetUnit.SECONDS
    val step = if (timed) 5 else 1
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        repeat(maxOf(rx.sets, logs.size)) { index ->
            val log = logs.getOrNull(index)
            val current = !skipped && index == logs.size
            val load = log?.load ?: rx.load
            val canChangeWeight = current && enabled && rx.loadOptions.size > 1
            Surface(
                modifier = if (log != null && enabled) {
                    Modifier.clickable(role = Role.Button, onClickLabel = tr("Edit set")) { onEdit(index) }
                } else Modifier,
                shape = MaterialTheme.shapes.small,
                color = if (current) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                contentColor = if (current) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    // The round step buttons need air above and below in the current row.
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .padding(horizontal = Space.sm, vertical = if (current) Space.xxs else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${index + 1}", style = MaterialTheme.typography.titleMedium, translate = false)
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp)
                            .then(if (canChangeWeight) Modifier.clickable(role = Role.Button, onClick = onWeight) else Modifier),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Column {
                            Text(loadLabel(load, unit), style = MaterialTheme.typography.bodyMedium)
                            if (canChangeWeight) Text("Change", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (current) StepButton("−", if (timed) "Fewer seconds" else "Fewer reps", enabled) { onAmount(-step) }
                    Text(
                        "${log?.amount ?: amount} ${tr(unitWord(rx.exercise.targetUnit))}",
                        style = MaterialTheme.typography.titleMedium,
                        translate = false,
                    )
                    if (current) StepButton("+", if (timed) "More seconds" else "More reps", enabled) { onAmount(step) }
                    if (log != null) {
                        Text("Edit", style = MaterialTheme.typography.labelSmall)
                        val done = tr("Done")
                        Box(Modifier.semantics { contentDescription = done }) { RhythmIcon(RhythmSymbol.CHECK) }
                    }
                }
            }
            if (current) belowCurrent()
        }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    val spoken = tr(description)
    OutlinedButton(
        onClick,
        Modifier.size(48.dp).semantics { contentDescription = spoken },
        enabled = enabled,
        contentPadding = PaddingValues(0.dp),
    ) { Text(symbol, style = MaterialTheme.typography.titleLarge, translate = false) }
}

/** Optional effort report for the set about to be logged. */
@Composable
internal fun FeltRow(chosen: Int, onChoose: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Text("How hard does this set feel? (optional, out of 5)", style = MaterialTheme.typography.labelMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            (1..5).forEach { level ->
                val selected = chosen == level
                Surface(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .selectable(selected, role = Role.RadioButton) { onChoose(if (selected) 0 else level) },
                    shape = MaterialTheme.shapes.small,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                ) {
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                        Text("$level", style = MaterialTheme.typography.titleMedium, translate = false)
                    }
                }
            }
        }
    }
}

/** Always in view: what comes next, and a way to take back the last logged set. */
@Composable
internal fun PinnedBar(next: Prescription?, onNext: () -> Unit, onUndo: (() -> Unit)?) {
    if (next == null && onUndo == null) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.md),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .then(if (next != null) Modifier.clickable(role = Role.Button, onClick = onNext) else Modifier),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (next != null) Text(
                "Up next: ${tr(next.exercise.name)}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onUndo != null) TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo last set") }
    }
}

/** Correct the reps or weight of a logged set, or remove it. */
@Composable
internal fun SetEditDialog(
    rx: Prescription,
    log: SetLog,
    unit: WeightUnit,
    onSave: (Load, Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val timed = log.exercise.targetUnit == TargetUnit.SECONDS
    var amount by rememberSaveable(log.loggedAt) { mutableIntStateOf(log.amount) }
    var picked by rememberSaveable(log.loggedAt) { mutableIntStateOf(rx.loadOptions.indexOf(log.load)) }
    val step = if (timed) 5 else 1
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit set") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StepButton("−", if (timed) "Fewer seconds" else "Fewer reps", true) {
                        amount = (amount - step).coerceAtLeast(1)
                    }
                    Text(
                        "$amount ${tr(unitWord(log.exercise.targetUnit))}",
                        style = MaterialTheme.typography.titleMedium,
                        translate = false,
                    )
                    StepButton("+", if (timed) "More seconds" else "More reps", true) {
                        amount = (amount + step).coerceAtMost(if (timed) 3_600 else 1_000)
                    }
                }
                if (rx.loadOptions.size > 1) rx.loadOptions.forEachIndexed { index, option ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(picked == index, role = Role.RadioButton) { picked = index },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(loadLabel(option, unit), Modifier.weight(1f))
                        RadioButton(picked == index, onClick = null)
                    }
                }
                TextButton(onClick = onRemove) { Text("Remove set") }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(rx.loadOptions.getOrNull(picked) ?: log.load, amount) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun NoteDialog(exercise: Exercise, note: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable(exercise.id) { mutableStateOf(note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(exercise.name) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(MAX_NOTE_CHARS) },
                label = { Text("Your note for this exercise") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SlotThumbnail(exercise: Exercise, number: Int, reducedMotion: Boolean, modifier: Modifier) {
    Box(
        modifier.background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        Text("$number", color = MaterialTheme.colorScheme.onSecondaryContainer, translate = false)
        AnimatedCoachThumbnail(exercise.id, exercise.name, reducedMotion, Modifier.fillMaxSize(), animate = false)
    }
}

/** Every exercise in order, to jump between them. */
@Composable
internal fun ExerciseStrip(w: Workout, slot: Int, reducedMotion: Boolean, onPick: (Int) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(slot) { state.scrollToItem((slot - 1).coerceAtLeast(0)) }
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        items(w.plan.exercises.size) { index ->
            val rx = w.plan.exercises[index]
            val done = w.sets.count { it.slot == index }
            val status = when {
                index in w.skippedSlots -> "Skipped"
                done >= rx.sets -> "Done"
                else -> "$done/${rx.sets}"
            }
            val description = "${index + 1}. ${tr(rx.exercise.name)}, ${tr(status)}"
            Surface(
                Modifier.selectable(index == slot, role = Role.Tab) { onPick(index) }
                    .semantics { contentDescription = description },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                border = if (index == slot) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            ) {
                Column(Modifier.padding(Space.xxs), horizontalAlignment = Alignment.CenterHorizontally) {
                    SlotThumbnail(rx.exercise, index + 1, reducedMotion, Modifier.size(56.dp))
                    Text(status, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerActions(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs), content = content)
}

/** Previous, the one main action, Next. */
@Composable
internal fun PlayerDock(onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, action: @Composable () -> Unit) {
    Surface(tonalElevation = 4.dp, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.xs, vertical = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArrowButton(RhythmSymbol.BACK, "Previous exercise", onPrevious)
            Box(Modifier.weight(1f)) { action() }
            ArrowButton(RhythmSymbol.NEXT, "Next exercise", onNext)
        }
    }
}

@Composable
private fun ArrowButton(symbol: RhythmSymbol, description: String, onClick: (() -> Unit)?) {
    val spoken = tr(description)
    IconButton(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        modifier = Modifier.size(48.dp).semantics { contentDescription = spoken },
    ) { RhythmIcon(symbol) }
}

@Composable
internal fun DockButton(
    text: String,
    enabled: Boolean = true,
    secondary: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val size = modifier.fillMaxWidth().heightIn(min = 56.dp)
    val label: @Composable RowScope.() -> Unit = {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
    }
    val padding = PaddingValues(horizontal = Space.xs, vertical = Space.xs)
    if (secondary) OutlinedButton(onClick, size, enabled = enabled, contentPadding = padding, content = label)
    else Button(onClick, size, enabled = enabled, contentPadding = padding, content = label)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Space.lg).padding(bottom = Space.lg).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
internal fun LoadSheet(rx: Prescription, unit: WeightUnit, onPick: (Load) -> Unit, onDismiss: () -> Unit) {
    PlayerSheet("Choose your weight", onDismiss) {
        Text("Your choice is saved for this exercise and compatible movements.", style = MaterialTheme.typography.bodySmall)
        rx.loadOptions.forEach { option ->
            AppCard(onClick = { onPick(option) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(loadLabel(option, unit), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (option == rx.load) RhythmIcon(RhythmSymbol.CHECK, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
internal fun SwapSheet(
    profile: Profile,
    w: Workout,
    slot: Int,
    history: List<Workout>,
    engine: PlanEngine,
    reducedMotion: Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val alternatives = remember(profile, w, slot, history) { engine.alternatives(profile, w, slot, history).take(5) }
    PlayerSheet("Swap movement", onDismiss) {
        if (alternatives.isEmpty()) {
            Text("No extra alternatives match your current equipment and joint selections for this slot.")
        }
        alternatives.forEach { alt ->
            AppCard(onClick = { onPick(alt.exercise.id) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedCoachThumbnail(alt.exercise.id, alt.exercise.name, reducedMotion, Modifier.size(64.dp))
                    Column(Modifier.weight(1f)) {
                        Text(alt.exercise.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            targetMusclesLabel(alt.exercise),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "${alt.sets} sets × ${alt.target()} ${unitWord(alt.exercise.targetUnit)} · " +
                                loadLabel(alt.load, profile.unit),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OverviewSheet(w: Workout, slot: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    PlayerSheet("Workout overview", onDismiss) {
        w.plan.exercises.forEachIndexed { index, rx ->
            val done = w.sets.count { it.slot == index }
            AppCard(onClick = { onPick(index) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            sessionPhase(rx.exercise).title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text("${index + 1}. ${rx.exercise.name}", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        when {
                            index == slot -> "Now"
                            index in w.skippedSlots -> "Skipped"
                            done >= rx.sets -> "Done"
                            else -> "$done/${rx.sets}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AdjustSheet(
    w: Workout,
    profile: Profile,
    busy: Boolean,
    onPick: (WorkoutAdjustment) -> Unit,
    onDismiss: () -> Unit,
) {
    PlayerSheet("How are you feeling?", onDismiss) {
        Text("Changes only the sets you have not done yet.", style = MaterialTheme.typography.bodySmall)
        val heavier = remember(w, profile) {
            w.adjusted(profile, WorkoutAdjustment.HEAVIER_FEWER_REPS).plan.exercises != w.plan.exercises
        }
        if (!heavier) Text("No heavier weight is available, or heavier is not suitable today.", style = MaterialTheme.typography.bodySmall)
        listOf(
            WorkoutAdjustment.EASIER to "Make it easier",
            WorkoutAdjustment.HARDER to "Make it harder",
            WorkoutAdjustment.LIGHTER_MORE_REPS to "Lighter weight, more reps",
            WorkoutAdjustment.HEAVIER_FEWER_REPS to "Heavier weight, fewer reps",
        ).forEach { (change, label) ->
            val possible = remember(w, profile, change) { w.adjusted(profile, change).plan.exercises != w.plan.exercises }
            DockButton(label, possible && !busy, secondary = true) { onPick(change) }
        }
        Text(
            "Greyed out choices are not suitable or not possible for this workout today.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Finished sets of one exercise, newest workout first. */
private fun pastSets(exerciseId: String, history: List<Workout>): List<Pair<Long, List<SetLog>>> =
    history.sortedByDescending { it.startedAt }.mapNotNull { workout ->
        workout.sets.filter { it.exercise.id == exerciseId }.takeIf { it.isNotEmpty() }?.let { workout.startedAt to it }
    }

@Composable
internal fun ExerciseHistorySheet(exercise: Exercise, history: List<Workout>, unit: WeightUnit, onDismiss: () -> Unit) {
    val past = remember(exercise.id, history) { pastSets(exercise.id, history).take(8) }
    PlayerSheet("History", onDismiss) {
        Text(exercise.name, style = MaterialTheme.typography.titleMedium)
        if (past.isEmpty()) Text("You have not logged this exercise before.")
        past.forEach { (startedAt, sets) ->
            AppCard {
                Text(
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(startedAt)),
                    style = MaterialTheme.typography.labelLarge,
                    translate = false,
                )
                sets.forEachIndexed { index, log ->
                    Text("${index + 1}. ${setSummary(log, unit)}", translate = false)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PreferencesSheet(
    profile: Profile,
    rx: Prescription,
    history: List<Workout>,
    busy: Boolean,
    onChange: (String, ExercisePreference) -> Unit,
    onDismiss: () -> Unit,
) {
    val id = rx.exercise.id
    PlayerSheet(rx.exercise.name, onDismiss) {
        ExercisePreferenceControls(
            profile.withWorkoutExerciseReactions(history).preferenceFor(id),
            onStar = {
                val direct = profile.preferenceFor(id)
                onChange(id, direct.copy(starred = !direct.starred))
            },
            onReaction = { reaction ->
                onChange(id, profile.preferenceFor(id).copy(reaction = reaction, reactionOverride = true))
                // A disliked exercise is swapped out, so this sheet would switch to the new one.
                if (reaction == ExerciseReaction.LESS) onDismiss()
            },
            enabled = !busy,
        )
        TextButton(onClick = onDismiss) { Text("Done") }
    }
}

@Composable
internal fun FormDialog(exercise: Exercise, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(exercise.name) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(exercise.directions) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
internal fun FeedbackDialog(
    w: Workout,
    choice: Int?,
    onChoice: (Int) -> Unit,
    onReaction: (ExerciseReaction?) -> Unit,
    busy: Boolean,
    onSave: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How did that workout feel?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("Pick one, then save. Your answer sets how hard the next workouts are.")
                listOf(-1 to "Too easy", 0 to "Just right", 1 to "Too hard").forEach { (value, text) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(choice == value, role = Role.RadioButton) { onChoice(value) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        RadioButton(choice == value, onClick = null)
                    }
                }
                if (w.ratedExerciseIds().isNotEmpty()) {
                    HorizontalDivider()
                    Text("Want these exercises more or less often?", style = MaterialTheme.typography.labelLarge)
                    ExerciseReactionButtons(w.exerciseReaction, onReaction, "these exercises", enabled = !busy)
                    if (w.plan.guidedId != null) {
                        Text("Less also hides this workout from your list.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onSave, enabled = !busy && choice != null) { Text("Save workout") } },
        dismissButton = { TextButton(onClick = onSkip, enabled = !busy) { Text("Skip") } },
    )
}
