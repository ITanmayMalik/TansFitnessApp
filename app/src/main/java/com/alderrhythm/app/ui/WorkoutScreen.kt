package com.alderrhythm.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alderrhythm.app.AlderRhythmApplication
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.audio.CuePhase
import com.alderrhythm.app.audio.CueScheduler
import com.alderrhythm.app.audio.VoiceSettings
import com.alderrhythm.app.audio.rememberVoiceCoach
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.changeoverSeconds
import com.alderrhythm.app.engine.LONGEST_REST_SECONDS
import com.alderrhythm.app.engine.effortFor
import com.alderrhythm.app.engine.restAfterSet
import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.workSeconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

private const val GET_READY_SECONDS = 3
private const val SWITCH_SIDES_SECONDS = 5
/** Time to get back into position when the next round starts by itself. */
private const val AUTO_READY_SECONDS = 5
/** Effort 1..5 on the log's 1..10 scale. Only a 5 counts as a struggle. */
private val LOGGED_EFFORT = intArrayOf(2, 4, 6, 7, 9)

/** Rep counting holds while the user is away from the player or a call is on. */
internal fun repCountHeld(browsing: Boolean, audioMode: Int?): Boolean =
    browsing || (audioMode != null && audioMode != AudioManager.MODE_NORMAL)

/** New for every app process, so state restored after process death can be told from a rotation. */
private val PROCESS_TOKEN = UUID.randomUUID().toString()

/** What the player is following along with. It survives rotation, but not process death. */
internal class Following(armedKey: String? = null, armedRested: Boolean = false, browsing: Boolean = true) {
    /** The set that may follow a rest without another tap. */
    var armedKey by mutableStateOf(armedKey)
    /** Whether that rest has been seen running. */
    var armedRested by mutableStateOf(armedRested)
    /** True while the user is looking around rather than following along, so nothing is counted aloud. */
    var browsing by mutableStateOf(browsing)

    fun save(process: String = PROCESS_TOKEN): ArrayList<Any?> = arrayListOf(process, armedKey, armedRested, browsing)

    companion object {
        /** After process death everything waits for Start again. */
        fun restore(saved: List<Any?>, process: String = PROCESS_TOKEN): Following =
            if (saved[0] != process) Following()
            else Following(saved[1] as String?, saved[2] as Boolean, saved[3] as Boolean)

        val Saver: Saver<Following, Any> = Saver(save = { it.save() }, restore = { restore(it as List<Any?>) })
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

private fun cuePhase(exercise: Exercise): CuePhase = when (sessionPhase(exercise)) {
    SessionPhase.WARM_UP -> CuePhase.WARM_UP
    SessionPhase.COOL_DOWN -> CuePhase.COOL_DOWN
    else -> CuePhase.MAIN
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
    /** True once, when the user has just tapped Start on the check-in: the countdown begins without another tap. */
    autoStart: Boolean = false,
    onAutoStartConsumed: () -> Unit = {},
    onEditSet: (slot: Int, index: Int, loggedAt: Long, load: Load, amount: Int) -> Unit = { _, _, _, _, _ -> },
    onRemoveSet: (slot: Int, index: Int, loggedAt: Long) -> Unit = { _, _, _ -> },
    onNoteChanged: (String, String) -> Unit = { _, _ -> },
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

    // "Pause" holds the workout clock, the rest and any timed set until the user resumes.
    var pausedAt by rememberSaveable(w.id) { mutableLongStateOf(0L) }
    var pausedTotal by rememberSaveable(w.id) { mutableLongStateOf(0L) }
    var pausedRest by rememberSaveable(w.id) { mutableIntStateOf(0) }
    val paused = pausedAt > 0L

    var elapsedSec by remember(startedAt) { mutableIntStateOf(0) }
    LaunchedEffect(startedAt, pausedAt, pausedTotal) {
        if (startedAt == null) return@LaunchedEffect
        while (true) {
            val now = if (pausedAt > 0L) pausedAt else System.currentTimeMillis()
            elapsedSec = ((now - startedAt - pausedTotal) / 1000L).toInt().coerceAtLeast(0)
            if (pausedAt > 0L) break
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
    val countReps = VoiceSettings.isRepCountOn(context)

    val view = LocalView.current
    DisposableEffect(view) {
        val before = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = before }
    }

    // Timed moves: a short get-ready, then every side in turn, then the set is logged.
    val sides = if (isTimed) (rx.workSeconds() / rx.target().coerceAtLeast(1)).coerceAtLeast(1) else 1
    // A timed set runs only after a tap on Start. Nothing here is saved, so coming back never restarts the clock.
    val setKey = "$slot:$loggedCount:${rx.exercise.id}"
    var startKey by remember(w.id) { mutableStateOf<String?>(null) }
    val following = rememberSaveable(w.id, saver = Following.Saver) { Following() }
    var browsing by following::browsing
    var armedKey by following::armedKey
    var armedRested by following::armedRested
    var side by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id, rx.target()) { mutableIntStateOf(1) }
    var lead by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id, rx.target()) {
        mutableIntStateOf(GET_READY_SECONDS)
    }
    var timedLeft by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id, rx.target()) { mutableIntStateOf(amount) }
    // The effort the user reports for the set about to be logged, 1..5. Zero means not reported.
    var felt by rememberSaveable(w.id, slot, loggedCount, rx.exercise.id) { mutableIntStateOf(0) }
    var advanceFrom by rememberSaveable(w.id) { mutableIntStateOf(-1) }
    var adding by remember { mutableStateOf(false) }
    var starting by remember(w.id) { mutableStateOf(false) }
    var count by remember(w.id) { mutableIntStateOf(GET_READY_SECONDS) }
    var editing by rememberSaveable(w.id, slot) { mutableIntStateOf(-1) }

    var showSwap by rememberSaveable { mutableStateOf(false) }
    var showForm by rememberSaveable { mutableStateOf(false) }
    var showLoads by rememberSaveable { mutableStateOf(false) }
    var showOverview by rememberSaveable { mutableStateOf(false) }
    var showPreferences by rememberSaveable { mutableStateOf(false) }
    var showFeedback by rememberSaveable { mutableStateOf(false) }
    var showAdjust by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showNote by rememberSaveable { mutableStateOf(false) }
    val overlayOpen = showSwap || showForm || showLoads || showOverview || showPreferences || showFeedback ||
        showAdjust || showHistory || showNote || editing >= 0
    val running = startKey == setKey && !overlayOpen && !paused
    // Opening anything over the player holds the clock until the user taps Resume.
    LaunchedEffect(overlayOpen) {
        if (overlayOpen) {
            startKey = null
            starting = false
            armedKey = null
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val power = context.getSystemService(PowerManager::class.java)
    val audio = context.getSystemService(AudioManager::class.java)
    // Leaving the app holds everything. Locking the screen lets a set the user already started finish,
    // but nothing new starts. Screens are not redrawn while stopped, so the timers re-read this state.
    DisposableEffect(lifecycle, w.id) {
        val observer = LifecycleEventObserver { _, event ->
            // A rotation also stops the screen, but the user has not left.
            if (event == Lifecycle.Event.ON_STOP && context.activity()?.isChangingConfigurations != true) {
                armedKey = null
                starting = false
                count = GET_READY_SECONDS
                if (power?.isInteractive != false) {
                    startKey = null
                    browsing = true
                    coach.stopReps()
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    fun goTo(index: Int) {
        armedKey = null
        startKey = null
        starting = false
        browsing = true
        advanceFrom = -1
        activeSlot = index
    }

    fun completeSet(done: Int) {
        if (!working || !ready || busy || adding) return
        adding = true
        startKey = null
        browsing = false
        // The log keeps effort on a 1..10 scale; nothing is reported unless the user chose it.
        onSet(slot, loggedCount, rx.load, done, LOGGED_EFFORT.getOrNull(felt - 1))
        coach.setDone()
        val finishesSlot = loggedCount + 1 >= rx.sets
        if (finishesSlot) advanceFrom = slot
        if (!(finishesSlot && nextSlot == null)) {
            val seconds = if (finishesSlot) rx.changeoverSeconds().coerceAtLeast(5) else rx.restAfterSet(rest)
            timer.start(seconds)
            // Scheduled here as well as from the screen, which does not redraw while the phone is locked.
            coach.restDeadline(SystemClock.elapsedRealtime() + seconds * 1000L)
            // Only with the app in front: the same move's next round, or a prompt to start a new move.
            val upNext = if (finishesSlot) nextSlot else slot
            if (upNext != null && (!finishesSlot || logged(upNext) == 0) && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                exercises[upNext].exercise.targetUnit == TargetUnit.SECONDS
            ) {
                val sets = if (finishesSlot) logged(upNext) else loggedCount + 1
                armedRested = false
                armedKey = "$upNext:$sets:${exercises[upNext].exercise.id}"
            }
        }
        if (finishesSlot && nextSlot != null) {
            val next = exercises[nextSlot].exercise
            coach.exercise("$nextSlot:${next.id}", next.name, cuePhase(next))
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

    // After the rest, the next round of a move the user started runs on its own with a short get-ready.
    // A move not yet started always waits for Start, so nothing is logged for it by mistake.
    // The rest timer starts a moment after the set is logged, so it must be seen running before it can end.
    LaunchedEffect(armedKey, setKey, resting, paused, overlayOpen, busy) {
        if (armedKey != setKey || paused || overlayOpen || busy) return@LaunchedEffect
        if (resting) {
            armedRested = true
            return@LaunchedEffect
        }
        if (!armedRested || !working || !ready || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            return@LaunchedEffect
        }
        armedKey = null
        if (loggedCount == 0) {
            coach.announce("Tap Start when you are ready")
        } else {
            coach.announce("Get ready. Set ${loggedCount + 1}")
            lead = AUTO_READY_SECONDS
            browsing = false
            startKey = setKey
        }
    }

    LaunchedEffect(slot, rx.exercise.id, rx.target(), loggedCount, working, running, busy, ready) {
        if (!isTimed || !working || !running || !ready || busy) return@LaunchedEffect
        // Checked every second: a phone call or leaving the app holds the set, even with no redraw.
        fun held(): Boolean {
            val call = audio != null && audio.mode != AudioManager.MODE_NORMAL
            if (call) startKey = null
            return call || startKey != setKey
        }
        val directions = rx.exercise.directions.lowercase()
        val halfwayCue = when {
            sides > 1 || "halfway" !in directions -> null
            "direction halfway" in directions && "sides" !in directions -> "Change direction"
            else -> "Switch sides"
        }
        while (true) {
            while (lead > 0) { delay(1000L); if (held()) return@LaunchedEffect; lead -= 1 }
            while (timedLeft > 0) {
                delay(1000L)
                if (held()) return@LaunchedEffect
                timedLeft -= 1
                if (halfwayCue != null && timedLeft == (edits[editKey] ?: rx.target()) / 2) coach.announce(halfwayCue)
            }
            if (side >= sides) break
            side += 1
            lead = SWITCH_SIDES_SECONDS
            timedLeft = edits[editKey] ?: rx.target()
            coach.switchSides()
        }
        latestComplete[0]?.invoke(edits[editKey] ?: rx.target())
    }

    // Keeps a started countdown going if the phone is locked.
    DisposableEffect(running, setKey) {
        val lock = if (running && isTimed) {
            context.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CustomFitnessApp:TimedSet")
        } else null
        runCatching { lock?.acquire((sides * (amount + SWITCH_SIDES_SECONDS) + 10) * 1000L) }
        onDispose { runCatching { if (lock?.isHeld == true) lock.release() } }
    }

    LaunchedEffect(slot, rx.exercise.id, ready) {
        if (!ready) return@LaunchedEffect
        coach.exercise("$slot:${rx.exercise.id}", rx.exercise.name, cuePhase(rx.exercise))
    }
    LaunchedEffect(deadline) { coach.restDeadline(deadline) }

    val countingReps = countReps && voiceOn && !isTimed && working && ready && !busy &&
        !browsing && !paused && !overlayOpen
    val tempoSeconds = if (rx.tempo != null) CueScheduler.SECONDS_PER_SLOW_REP else CueScheduler.SECONDS_PER_REP
    val latestAmount by rememberUpdatedState(amount)
    LaunchedEffect(countingReps, slot, rx.exercise.id, loggedCount) {
        if (!countingReps) {
            coach.stopReps()
            return@LaunchedEffect
        }
        val repSides = (rx.workSeconds() / (rx.target().coerceAtLeast(1) * 3)).coerceAtLeast(1)
        // After an earlier set, say what is starting so counting never begins out of the blue.
        val announceSet = w.sets.isNotEmpty()
        // Screens are not redrawn while stopped, so this loop checks for itself, as the timed set does.
        fun held(): Boolean {
            if (!repCountHeld(browsing, audio?.mode)) return false
            browsing = true
            coach.stopReps()
            return true
        }
        if (held()) return@LaunchedEffect
        if (announceSet) {
            // A rest that is just starting cancels this first.
            delay(800L)
            if (held()) return@LaunchedEffect
            coach.announce("Set ${loggedCount + 1}, start")
        }
        repeat(repSides) { index ->
            val leadIn = if (index > 0 || announceSet) SWITCH_SIDES_SECONDS.toDouble() else CueScheduler.LEAD_IN_SECONDS
            if (held()) return@LaunchedEffect
            coach.startReps(latestAmount, tempoSeconds, leadIn)
            var left = ((leadIn + latestAmount * tempoSeconds) * 1000).toLong()
            while (left > 0) {
                delay(minOf(left, 1_000L))
                left -= 1_000L
                if (held()) return@LaunchedEffect
            }
        }
    }
    LaunchedEffect(amount) { if (countingReps) coach.updateRepTarget(amount) }

    fun changeAmount(delta: Int) {
        val next = (amount + delta).coerceIn(if (isTimed) 5 else 1, if (isTimed) 3_600 else 1_000)
        edits = HashMap(edits).apply { put(editKey, next) }
        if (isTimed) timedLeft = (timedLeft + next - amount).coerceAtLeast(1)
    }

    // Small 3-2-1 before the first set.
    val haptics = LocalHapticFeedback.current
    val latestBegin by rememberUpdatedState(onBegin)
    val latestKey by rememberUpdatedState(setKey)
    val latestClearLead by rememberUpdatedState({ lead = 0 })
    LaunchedEffect(starting) {
        if (!starting) return@LaunchedEffect
        while (count > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(800L)
            if (!starting) return@LaunchedEffect
            count -= 1
        }
        // The countdown just given stands in for the first timed move's get-ready.
        latestClearLead()
        startKey = latestKey
        browsing = false
        latestBegin()
        starting = false
        count = GET_READY_SECONDS
    }
    LaunchedEffect(autoStart) {
        if (!autoStart) return@LaunchedEffect
        if (!ready) starting = true
        onAutoStartConsumed()
    }

    var feedbackChoice by rememberSaveable { mutableStateOf<Int?>(null) }
    // With nothing logged there is nothing to rate or save.
    val endWorkout = { if (w.sets.isEmpty()) onFinish(null) else showFeedback = true }

    val scope = rememberCoroutineScope()
    val repository = (context.applicationContext as? AlderRhythmApplication)?.repository
    fun removeSet(setSlot: Int, index: Int) {
        val log = w.loggedSet(setSlot, index) ?: return
        timer.cancel()
        coach.restDeadline(null)
        pausedRest = 0
        adding = false
        goTo(setSlot)
        onRemoveSet(setSlot, index, log.loggedAt)
    }

    fun pause() {
        armedRested = false
        if (resting) {
            pausedRest = restRemaining.coerceAtLeast(1)
            timer.cancel()
            coach.restDeadline(null)
        }
        startKey = null
        starting = false
        pausedAt = System.currentTimeMillis()
    }

    fun resume() {
        pausedTotal += System.currentTimeMillis() - pausedAt
        pausedAt = 0L
        if (pausedRest > 0) timer.start(pausedRest)
        pausedRest = 0
    }

    val note = p.exerciseNotes[rx.exercise.id]
    if (showNote) NoteDialog(
        rx.exercise, note.orEmpty(),
        onSave = { showNote = false; onNoteChanged(rx.exercise.id, it) },
        onDismiss = { showNote = false },
    )
    w.loggedSet(slot, editing)?.let { log ->
        SetEditDialog(
            rx, log, p.unit,
            onSave = { load, done ->
                val index = editing
                editing = -1
                onEditSet(slot, index, log.loggedAt, load, done)
            },
            onRemove = {
                val index = editing
                editing = -1
                removeSet(slot, index)
            },
            onDismiss = { editing = -1 },
        )
    }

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
    if (showOverview) OverviewSheet(w, slot, onPick = { goTo(it); showOverview = false }) { showOverview = false }
    if (showAdjust) AdjustSheet(w, p, busy, onPick = { showAdjust = false; adjust(it) }) { showAdjust = false }
    if (showHistory) ExerciseHistorySheet(rx.exercise, history, p.unit) { showHistory = false }
    if (showForm) FormDialog(rx.exercise) { showForm = false }

    val totalSets = exercises.indices.filter { it !in w.skippedSlots }.sumOf { exercises[it].sets }.coerceAtLeast(1)
    val percent = (w.sets.size * 100 / totalSets).coerceIn(0, 100)
    val changeover = resting && loggedCount == 0

    // A timed set that has not been started shows Start; a held one shows Resume.
    val untouched = side == 1 && lead == GET_READY_SECONDS && timedLeft >= amount

    val demos by rememberVideoDemoCatalog()
    val videoAspect = demos?.find(rx.exercise.id)?.takeUnless { it.portrait }?.let { 16f / 9f }

    PlayerLayout(
        videoAspect = videoAspect,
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
            val compact = resting || paused
            when {
                starting -> ClockBlock("Get ready", "${count.coerceAtLeast(1)}", reducedMotion, animate = true)
                paused -> ClockBlock(
                    "Paused", formatClock(if (pausedRest > 0) pausedRest else elapsedSec), reducedMotion, compact = true,
                )
                resting -> ClockBlock(
                    if (changeover) "Next up, get into position" else "Rest", formatClock(restRemaining), reducedMotion,
                    compact = true,
                )
                isTimed && working && running && ready && lead > 0 -> ClockBlock(
                    if (side > 1) "Switch sides" else "Get ready", "$lead", reducedMotion, animate = true,
                )
                isTimed && working -> ClockBlock(
                    if (sides > 1) "Side $side of $sides" else "Time left", formatClock(timedLeft), reducedMotion,
                )
            }
            if (compact) Text(rx.exercise.name, style = MaterialTheme.typography.titleMedium)
            else ExerciseTitle(rx, p.effortFor(rx), rx.restAfterSet(rest), history, p.unit, note)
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
                onEdit = { editing = it },
                belowCurrent = {
                    // Effort is not asked for warm-ups and cool-downs: it never changes their plan.
                    if (working && ready && cuePhase(rx.exercise) == CuePhase.MAIN) FeltRow(felt) { felt = it }
                },
            )
            ExerciseStrip(w, slot, reducedMotion, ::goTo)
            PlayerActions {
                TextButton(onClick = { showAdjust = true }, enabled = !busy && !allDone) { Text("Adjust today") }
                if (ready && !paused && !allDone) TextButton(onClick = ::pause) { Text("Pause workout") }
                TextButton(onClick = { showForm = true }) { Text("Form cues") }
                if (voiceOn) TextButton(onClick = { VoiceSettings.setRepCount(context, !countReps) }) {
                    Text(if (countReps) "Rep count: on" else "Rep count: off")
                }
                TextButton(onClick = { showHistory = true }) { Text("History") }
                TextButton(onClick = { showNote = true }, enabled = !busy) { Text("Note") }
                TextButton(onClick = { showPreferences = true }) { Text("Exercise preferences") }
                if (loggedCount == 0) {
                    TextButton(onClick = { showSwap = true }, enabled = !busy) { Text("Swap") }
                    if (slotSkipped) TextButton(onClick = { onUnskip(slot) }, enabled = !busy) { Text("Restore") }
                    else TextButton(onClick = { onSkip(slot); nextSlot?.let(::goTo) }, enabled = !busy) {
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
        pinned = {
            val last = w.sets.lastOrNull()
            PinnedBar(
                next = nextSlot?.let { exercises[it] },
                onNext = { nextSlot?.let(::goTo) },
                onUndo = last?.let { log ->
                    { removeSet(log.slot, w.sets.count { it.slot == log.slot } - 1) }
                }.takeIf { !busy && !adding },
            )
        },
        dock = {
            PlayerDock(
                onPrevious = { goTo(slot - 1) }.takeIf { slot > 0 },
                onNext = { goTo(slot + 1) }.takeIf { slot < exercises.lastIndex },
            ) {
                when {
                    paused -> DockButton("Resume workout", onClick = ::resume)
                    allDone -> DockButton("Finish workout", !busy, onClick = endWorkout)
                    starting -> DockButton("Cancel", secondary = true) {
                        starting = false
                        count = GET_READY_SECONDS
                    }
                    !ready && working -> DockButton("Start workout", !busy) {
                        count = GET_READY_SECONDS
                        starting = true
                    }
                    resting -> Row(horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                        DockButton("+15 sec", secondary = true, modifier = Modifier.weight(1f)) {
                            timer.start((restRemaining + 15).coerceAtMost(LONGEST_REST_SECONDS))
                        }
                        DockButton("Pause", secondary = true, modifier = Modifier.weight(1f), onClick = ::pause)
                        DockButton("Skip rest", modifier = Modifier.weight(1f)) {
                            coach.restDeadline(null)
                            timer.cancel()
                        }
                    }
                    slotComplete || slotSkipped -> DockButton("Next movement", nextSlot != null) {
                        nextSlot?.let(::goTo)
                    }
                    isTimed && !running && untouched -> DockButton("Start", !busy && !adding) {
                        browsing = false
                        startKey = setKey
                    }
                    isTimed -> Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        DockButton(
                            if (running) "Pause" else "Resume", secondary = true,
                            modifier = Modifier.weight(1f),
                        ) { startKey = if (running) null else setKey }
                        DockButton(
                            "Done", ready && !busy && !adding && !(side == 1 && lead > 0),
                            modifier = Modifier.weight(1f),
                        ) {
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
