package com.alderrhythm.app.audio

/** The part of the workout an exercise belongs to. */
internal enum class CuePhase { WARM_UP, MAIN, COOL_DOWN }

/** One spoken sentence in English. An [urgent] cue cuts off whatever is still being said, so it is heard on time. */
internal data class Cue(val text: String, val urgent: Boolean = false)

/** The clock cues are timed against, replaceable in tests. */
internal interface CueTimer {
    fun now(): Long

    /** Runs [action] after [delayMs] and returns a function that cancels it. */
    fun schedule(delayMs: Long, action: () -> Unit): () -> Unit
}

/**
 * Decides what is said and when. Plain Kotlin with no Android in it; call it from one thread.
 * Repeating a call with the same values says nothing twice, so a screen may call it again after redrawing.
 */
internal class CueScheduler(private val timer: CueTimer, private val say: (Cue) -> Unit) {
    private var exerciseKey: Any? = null
    private var phase: CuePhase? = null

    private var restDeadline: Long? = null
    private var cancelRest: (() -> Unit)? = null

    private var cancelRep: (() -> Unit)? = null
    private var nextRep = 1
    private var repTarget = 0
    private var repMillis = 0L

    fun exercise(key: Any, name: String, newPhase: CuePhase) {
        if (key == exerciseKey) return
        exerciseKey = key
        if (newPhase != phase) {
            phase = newPhase
            when (newPhase) {
                CuePhase.WARM_UP -> say(Cue("Warm-up time"))
                CuePhase.COOL_DOWN -> say(Cue("Cool-down time"))
                CuePhase.MAIN -> Unit
            }
        }
        nextUp(name)
    }

    fun nextUp(name: String) = say(Cue("Next up: $name"))

    /** A short instruction that must be heard now, such as the get-ready before a set. */
    fun announce(text: String) = say(Cue(text, urgent = true))

    fun switchSides() = say(Cue("Switch sides", urgent = true))

    fun setDone() {
        stopReps()
        say(Cue("Set done", urgent = true))
    }

    /** [deadline] is on the [CueTimer.now] clock. Null means no rest is running. */
    fun rest(deadline: Long?) {
        if (deadline == restDeadline) return
        cancelRest?.invoke()
        cancelRest = null
        restDeadline = deadline
        if (deadline == null) return
        stopReps()
        val wait = deadline - timer.now() - REST_WARNING_MS
        if (wait < 0) return
        cancelRest = timer.schedule(wait) {
            cancelRest = null
            say(Cue("Rest ends in 5 seconds", urgent = true))
        }
    }

    /** Counts "Rep 1" to "Rep [target]", one every [secondsPerRep], after a short lead-in to get into position. */
    fun startReps(target: Int, secondsPerRep: Double, leadInSeconds: Double = LEAD_IN_SECONDS) {
        stopReps()
        if (target < 1) return
        nextRep = 1
        repTarget = target
        repMillis = (secondsPerRep.coerceAtLeast(1.0) * 1000).toLong()
        scheduleRep((leadInSeconds.coerceAtLeast(0.0) * 1000).toLong())
    }

    /** Changes where the running count ends, without starting it again. */
    fun updateRepTarget(target: Int) {
        repTarget = target
        if (nextRep > repTarget) stopReps()
    }

    fun stopReps() {
        cancelRep?.invoke()
        cancelRep = null
    }

    /** Drops everything that is waiting to be said and forgets what was announced. */
    fun reset() {
        stopReps()
        rest(null)
        exerciseKey = null
        phase = null
    }

    private fun scheduleRep(delayMs: Long) {
        cancelRep = timer.schedule(delayMs) {
            cancelRep = null
            say(Cue("Rep $nextRep", urgent = true))
            nextRep += 1
            if (nextRep <= repTarget) scheduleRep(repMillis)
        }
    }

    companion object {
        const val REST_WARNING_MS = 5_000L
        const val SECONDS_PER_REP = 3.0
        const val SECONDS_PER_SLOW_REP = 5.0
        const val LEAD_IN_SECONDS = 3.0
    }
}
