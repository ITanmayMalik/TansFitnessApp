package com.alderrhythm.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import com.alderrhythm.app.AlderRhythmApplication
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.audio.CuePhase
import com.alderrhythm.app.audio.CueScheduler
import com.alderrhythm.app.audio.VoiceSettings
import com.alderrhythm.app.audio.rememberVoiceCoach
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.changeoverSeconds
import com.alderrhythm.app.engine.effortFor
import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.workSeconds
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shortest rest between strength sets, whatever the rest preference says. */
private const val STRENGTH_REST_FLOOR = 60
/** The longest rest the rest timer service can run. */
private const val LONGEST_TIMER = 170
private const val USUAL_REST_PREFERENCE = 60f
private const val GET_READY_SECONDS = 3
private const val SWITCH_SIDES_SECONDS = 5

/** Rest after a set: the exercise's own rest, scaled by the user's rest preference. */
private fun restAfterSet(rx: Prescription, preference: Int): Int {
    val prescribed = rx.restSeconds ?: return preference.coerceIn(5, LONGEST_TIMER)
    val scaled = (prescribed * preference / USUAL_REST_PREFERENCE).roundToInt()
    val floor = if (sessionPhase(rx.exercise) == SessionPhase.STRENGTH) STRENGTH_REST_FLOOR else 5
    return scaled.coerceIn(floor, LONGEST_TIMER)
}

@Composable
internal fun WorkoutScreen(
    w: Workout,
    p: Profile,
    rest: Int,
    reducedMotion: Boolean,
    timer: RestTimer,
    engine: PlanEngine,
    history: List<Workout>,
    onSet: (Int, Int, Load, Int, Int?) -> Unit,
    onBegin: () -> Unit,
    onLoadChanged: (Int, Load) -> Unit,
    onExercisePreferenceChanged: (String, ExercisePreference) -> Unit,
    onWorkoutReaction: (ExerciseReaction?) -> Unit,
    onSubstitute: (Int, String) -> Unit,
    onSkip: (Int) -> Unit,
    onUnskip: (Int) -> Unit,
    onFinish: (Int?) -> Unit,
    onBack: () -> Unit,
    busy: Boolean,
    /** Feeling-based change to the rest of this workout. When null it is saved straight to the app's repository. */
    onAdjust: ((WorkoutAdjustment) -> Unit)? = null,
) {
    val context = LocalContext.current
    val exercises = w.plan.exercises
    if (exercises.isEmpty()) {
        Column {
            SectionBack("Plan", onBack)
            Text("There is no workout in progress.")
        }
        return
    }

    fun logged(index: Int) = w.sets.count { it.slot == index }
    fun isOpen(index: Int) = index !in w.skippedSlots && logged(index) < exercises[index].sets

    var activeSlot by rememberSaveable(w.id) { mutableIntStateOf(exercises.indices.firstOrNull(::isOpen) ?: 0) }
    val slot = activeSlot.coerceIn(0, exercises.lastIndex)
    val rx = exercises[slot]
    val loggedCount = logged(slot)
    val slotComplete = loggedCount >= rx.sets
    val slotSkipped = slot in w.skippedSlots
    val isTimed = rx.exercise.targetUnit == TargetUnit.SECONDS
    val allDone = exercises.indices.none(::isOpen)
    val nextSlot = exercises.indices.firstOrNull { it > slot && isOpen(it) }
        ?: exercises.indices.firstOrNull { it != slot && isOpen(it) }

    // Reps or seconds the user changed, kept per exercise until its prescription changes.
    var edits by rememberSaveable(w.id) { mutableStateOf(HashMap<String, Int>()) }
    val editKey = "$slot:${rx.exercise.id}:${rx.minimum}:${rx.maximum}"
    val amount = edits[editKey] ?: rx.target()

    val startedAt = w.beganAt ?: w.startedAt.takeIf { w.sets.isNotEmpty() }
    val ready = startedAt != null

    var elapsedSec by remember(startedAt) { mutableIntStateOf(0) }
    LaunchedEffect(startedAt) {
        if (startedAt == null) return@LaunchedEffect
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - startedAt) / 1000L).toInt().coerceAtLeast(0)
            delay(1000L)
        }
    }

    val deadline by timer.deadlineElapsedMs.collectAsState()
    var restRemaining by remember { mutableIntStateOf(0) }
    LaunchedEffect(deadline) {
        val target = deadline
        if (target == null) {
            restRemaining = 0
            return@LaunchedEffect
        }
        while (true) {
            restRemaining = ((target - SystemClock.elapsedRealtime() + 999L) / 1000L).toInt().coerceAtLeast(0)
            if (restRemaining <= 0) break
            delay(250L)
        }
    }
    val resting = deadline?.let { it > SystemClock.elapsedRealtime() } == true
    val working = !slotComplete && !slotSkipped && !resting

    val coach = rememberVoiceCoach()
    val voiceOn = VoiceSettings.isEnabled(context)
    var countReps by rememberSaveable { mutableStateOf(false) }

    val view = LocalView.current
    DisposableEffect(view) {
        val before = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = before }
    }

    // Timed moves: a short get-ready, then every side in turn, then the set is logged.
    val sides = if (isTimed) (rx.workSeconds() / rx.target().coerceAtLeast(1)).coerceAtLeast(1) else 1
    var running by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id) { mutableStateOf(true) }
    var side by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id, rx.target()) { mutableIntStateOf(1) }
    var lead by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id, rx.target()) {
        mutableIntStateOf(GET_READY_SECONDS)
    }
    var timedLeft by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id, rx.target()) { mutableIntStateOf(amount) }
    // The effort the user reports for the set about to be logged, 1..5. Zero means not reported.
    var felt by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id) { mutableIntStateOf(0) }
    var advanceFrom by rememberSaveable(w.id) { mutableIntStateOf(-1) }
    var adding by remember { mutableStateOf(false) }

    fun completeSet(done: Int) {
        if (!working || !ready || busy || adding) return
        adding = true
        // The log keeps effort on a 1..10 scale; nothing is reported unless the user chose it.
        onSet(slot, loggedCount, rx.load, done, (felt * 2).takeIf { felt > 0 })
        coach.setDone()
        val finishesSlot = loggedCount + 1 >= rx.sets
        if (finishesSlot) advanceFrom = slot
        if (!(finishesSlot && nextSlot == null)) {
            timer.start(if (finishesSlot) rx.changeoverSeconds().coerceAtLeast(5) else restAfterSet(rx, rest))
        }
    }
    // The running countdown always logs through the newest values, such as a weight changed mid-set.
    val latestComplete = remember { arrayOfNulls<(Int) -> Unit>(1) }
    SideEffect { latestComplete[0] = { completeSet(it) } }
    // Blocks a double tap until the log has landed, or a short while if saving failed.
    LaunchedEffect(adding, w.sets.size) {
        if (!adding) return@LaunchedEffect
        delay(700L)
        adding = false
    }

    // After the last set, move on straight away so the changeover shows the next movement.
    LaunchedEffect(slotComplete, advanceFrom) {
        if (advanceFrom != slot || !slotComplete) return@LaunchedEffect
        advanceFrom = -1
        nextSlot?.let { activeSlot = it }
    }

    LaunchedEffect(slot, rx.exercise.id, rx.target(), loggedCount, working, running, busy, ready) {
        if (!isTimed || !working || !running || !ready || busy) return@LaunchedEffect
        while (true) {
            while (lead > 0) { delay(1000L); lead -= 1 }
            while (timedLeft > 0) { delay(1000L); timedLeft -= 1 }
            if (side >= sides) break
            side += 1
            lead = SWITCH_SIDES_SECONDS
            timedLeft = edits[editKey] ?: rx.target()
            coach.switchSides()
        }
        latestComplete[0]?.invoke(edits[editKey] ?: rx.target())
    }

    LaunchedEffect(slot, rx.exercise.id, ready) {
        if (!ready) return@LaunchedEffect
        val phase = when (sessionPhase(rx.exercise)) {
            SessionPhase.WARM_UP -> CuePhase.WARM_UP
            SessionPhase.COOL_DOWN -> CuePhase.COOL_DOWN
            else -> CuePhase.MAIN
        }
        coach.exercise("$slot:${rx.exercise.id}", rx.exercise.name, phase)
    }
    LaunchedEffect(deadline) { coach.restDeadline(deadline) }

    val countingReps = countReps && voiceOn && !isTimed && working && ready && !busy
    val tempoSeconds = if (rx.tempo != null) CueScheduler.SECONDS_PER_SLOW_REP else CueScheduler.SECONDS_PER_REP
    val latestAmount by rememberUpdatedState(amount)
    LaunchedEffect(countingReps, slot, rx.exercise.id, loggedCount) {
        if (!countingReps) {
            coach.stopReps()
            return@LaunchedEffect
        }
        val repSides = (rx.workSeconds() / (rx.target().coerceAtLeast(1) * 3)).coerceAtLeast(1)
        repeat(repSides) { index ->
            val leadIn = if (index == 0) CueScheduler.LEAD_IN_SECONDS else SWITCH_SIDES_SECONDS.toDouble()
            coach.startReps(latestAmount, tempoSeconds, leadIn)
            delay(((leadIn + latestAmount * tempoSeconds) * 1000).toLong())
        }
    }
    LaunchedEffect(amount) { if (countingReps) coach.updateRepTarget(amount) }

    fun changeAmount(delta: Int) {
        val next = (amount + delta).coerceIn(if (isTimed) 5 else 1, if (isTimed) 3_600 else 1_000)
        edits = HashMap(edits).apply { put(editKey, next) }
        if (isTimed) timedLeft = (timedLeft + next - amount).coerceAtLeast(1)
    }

    // Small 3-2-1 before the first set.
    var starting by rememberSaveable(w.id) { mutableStateOf(false) }
    var count by rememberSaveable(w.id) { mutableIntStateOf(GET_READY_SECONDS) }
    val haptics = LocalHapticFeedback.current
    val latestBegin by rememberUpdatedState(onBegin)
    LaunchedEffect(starting) {
        if (!starting) return@LaunchedEffect
        while (count > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(800L)
            count -= 1
        }
        // The countdown just given stands in for the first timed move's get-ready.
        lead = 0
        latestBegin()
        starting = false
        count = GET_READY_SECONDS
    }

    var showSwap by rememberSaveable { mutableStateOf(false) }
    var showForm by rememberSaveable { mutableStateOf(false) }
    var showLoads by rememberSaveable { mutableStateOf(false) }
    var showOverview by rememberSaveable { mutableStateOf(false) }
    var showPreferences by rememberSaveable { mutableStateOf(false) }
    var showFeedback by rememberSaveable { mutableStateOf(false) }
    var showAdjust by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var feedbackChoice by rememberSaveable { mutableStateOf<Int?>(null) }
    // With nothing logged there is nothing to rate or save.
    val endWorkout = { if (w.sets.isEmpty()) onFinish(null) else showFeedback = true }

    val scope = rememberCoroutineScope()
    val repository = (context.applicationContext as? AlderRhythmApplication)?.repository
    val adjust: (WorkoutAdjustment) -> Unit = onAdjust ?: { change ->
        scope.launch { runCatching { repository?.adjustWorkout(w.id, change) } }
    }

    if (showFeedback) FeedbackDialog(
        w, feedbackChoice, { feedbackChoice = it }, onWorkoutReaction, busy,
        onSave = { showFeedback = false; onFinish(feedbackChoice) },
        onSkip = { showFeedback = false; onFinish(null) },
        onDismiss = { showFeedback = false },
    )
    if (showPreferences) PreferencesSheet(p, rx, history, busy, onExercisePreferenceChanged) { showPreferences = false }
    if (showSwap) SwapSheet(
        p, w, slot, history, engine, reducedMotion,
        onPick = { showSwap = false; onSubstitute(slot, it) },
        onDismiss = { showSwap = false },
    )
    if (showLoads) LoadSheet(
        rx, p.unit,
        onPick = { showLoads = false; onLoadChanged(slot, it) },
        onDismiss = { showLoads = false },
    )
    if (showOverview) OverviewSheet(w, slot, onPick = { activeSlot = it; showOverview = false }) { showOverview = false }
    if (showAdjust) AdjustSheet(w, p, busy, onPick = { showAdjust = false; adjust(it) }) { showAdjust = false }
    if (showHistory) ExerciseHistorySheet(rx.exercise, history, p.unit) { showHistory = false }
    if (showForm) FormDialog(rx.exercise) { showForm = false }

    val totalSets = exercises.indices.filter { it !in w.skippedSlots }.sumOf { exercises[it].sets }.coerceAtLeast(1)
    val percent = (w.sets.size * 100 / totalSets).coerceIn(0, 100)
    val changeover = resting && loggedCount == 0

    PlayerLayout(
        header = {
            PlayerHeader(
                position = "${slot + 1}/${exercises.size}",
                percent = percent,
                elapsed = formatClock(elapsedSec),
                voiceOn = voiceOn,
                onVoice = {
                    VoiceSettings.setEnabled(context, !voiceOn)
                    if (voiceOn) coach.stop()
                },
                onBack = onBack,
            )
        },
        video = { modifier ->
            val chip = when {
                slotSkipped -> "Skipped"
                slotComplete -> "Done"
                else -> "Set ${loggedCount + 1} of ${rx.sets}"
            }
            DemoStage(rx.exercise, reducedMotion, chip, modifier)
        },
        panel = {
            when {
                starting -> ClockBlock("Get ready", "${count.coerceAtLeast(1)}", reducedMotion, animate = true)
                resting -> ClockBlock(
                    if (changeover) "Next up, get into position" else "Rest", formatClock(restRemaining), reducedMotion,
                )
                isTimed && working && ready && lead > 0 -> ClockBlock(
                    if (side > 1) "Switch sides" else "Get ready", "$lead", reducedMotion, animate = true,
                )
                isTimed && working -> ClockBlock(
                    if (sides > 1) "Side $side of $sides" else "Time left", formatClock(timedLeft), reducedMotion,
                )
            }
            ExerciseTitle(rx, p.effortFor(rx), restAfterSet(rx, rest), history, p.unit)
            if (slotSkipped) Text("Skipped")
            SetRows(
                rx = rx,
                logs = w.sets.filter { it.slot == slot },
                amount = amount,
                unit = p.unit,
                skipped = slotSkipped,
                enabled = !busy,
                onAmount = ::changeAmount,
                onWeight = { showLoads = true },
            )
            if (working && ready) FeltRow(felt) { felt = it }
            if (nextSlot != null) UpNextCard(exercises[nextSlot], nextSlot + 1, reducedMotion, p.unit) {
                activeSlot = nextSlot
            }
            ExerciseStrip(w, slot, reducedMotion) { activeSlot = it }
            PlayerActions {
                TextButton(onClick = { showAdjust = true }, enabled = !busy && !allDone) { Text("Adjust today") }
                if (!isTimed && voiceOn) TextButton(onClick = { countReps = !countReps }) {
                    Text(if (countReps) "Rep count: on" else "Rep count: off")
                }
                TextButton(onClick = { showForm = true }) { Text("Form cues") }
                TextButton(onClick = { showHistory = true }) { Text("History") }
                TextButton(onClick = { showPreferences = true }) { Text("Exercise preferences") }
                if (loggedCount == 0) {
                    TextButton(onClick = { showSwap = true }, enabled = !busy) { Text("Swap") }
                    if (slotSkipped) TextButton(onClick = { onUnskip(slot) }, enabled = !busy) { Text("Restore") }
                    else TextButton(onClick = { onSkip(slot); nextSlot?.let { activeSlot = it } }, enabled = !busy) {
                        Text("Skip")
                    }
                }
                TextButton(onClick = { showOverview = true }) { Text("Exercise list") }
                if (!allDone) TextButton(onClick = endWorkout, enabled = !busy) {
                    Text(if (w.sets.isEmpty()) "End workout" else "End & save workout")
                }
                WorkoutMusicControls()
            }
        },
        dock = {
            PlayerDock(
                onPrevious = { activeSlot = slot - 1 }.takeIf { slot > 0 },
                onNext = { activeSlot = slot + 1 }.takeIf { slot < exercises.lastIndex },
            ) {
                when {
                    allDone -> DockButton("Finish workout", !busy, onClick = endWorkout)
                    starting -> DockButton("Cancel", secondary = true) {
                        starting = false
                        count = GET_READY_SECONDS
                    }
                    !ready && working -> DockButton("Start workout", !busy) { starting = true }
                    resting -> Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        DockButton("+15 sec", secondary = true, modifier = Modifier.weight(1f)) {
                            timer.start((restRemaining + 15).coerceAtMost(LONGEST_TIMER))
                        }
                        DockButton("Skip rest", modifier = Modifier.weight(1f)) { timer.cancel() }
                    }
                    slotComplete || slotSkipped -> DockButton("Next movement", nextSlot != null) {
                        nextSlot?.let { activeSlot = it }
                    }
                    isTimed -> Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        DockButton(
                            if (running) "Pause" else "Resume", secondary = true,
                            modifier = Modifier.weight(1f),
                        ) { running = !running }
                        DockButton("Done", ready && !busy && !adding, modifier = Modifier.weight(1f)) {
                            // Finished early: log the seconds actually held on the last side.
                            // While switching sides the side before is already complete.
                            completeSet(if (side > 1 && lead > 0) amount else (amount - timedLeft).coerceAtLeast(1))
                        }
                    }
                    else -> DockButton("Done · set ${loggedCount + 1} of ${rx.sets}", ready && !busy && !adding) {
                        completeSet(amount)
                    }
                }
            }
        },
    )
}

internal fun formatClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
