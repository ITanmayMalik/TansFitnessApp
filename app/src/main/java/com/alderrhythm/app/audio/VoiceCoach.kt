package com.alderrhythm.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.i18n.tr
import java.util.Locale

/**
 * Reads the workout aloud, lowering other audio while it speaks. Call it from the main thread and call [shutdown] when
 * the workout screen goes away. A phone without a speech engine stays silent.
 */
internal class VoiceCoach(context: Context) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener({}, handler)
        .build()
    /** Keeps the processor awake while a timed cue is waiting, so it is still said with the screen off. */
    private val wakeLock = appContext.getSystemService(PowerManager::class.java)
        ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CustomFitnessApp:VoiceCoach")
        ?.apply { setReferenceCounted(false) }

    private var engine: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var closed = false
    private var language: Locale? = null
    private val waiting = ArrayDeque<Cue>()
    private val speaking = mutableSetOf<String>()
    private var utterance = 0
    private var scheduled = 0

    private val timer = object : CueTimer {
        override fun now(): Long = SystemClock.elapsedRealtime()

        override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
            var pending = true
            fun finish() {
                pending = false
                scheduled -= 1
                if (scheduled == 0) releaseWakeLock()
            }
            val task = Runnable {
                if (pending) {
                    action()
                    finish()
                }
            }
            scheduled += 1
            if (VoiceSettings.isEnabled(appContext)) runCatching { wakeLock?.acquire(delayMs + WAKE_MARGIN_MS) }
            handler.postDelayed(task, delayMs)
            return {
                if (pending) {
                    handler.removeCallbacks(task)
                    finish()
                }
            }
        }
    }

    private val scheduler = CueScheduler(timer, ::speak)

    init {
        // Starting the engine takes a moment, so it happens before the first cue is due.
        if (VoiceSettings.isEnabled(appContext)) startEngine()
    }

    /** Says "Warm-up time" or "Cool-down time" on entering that part, then "Next up: [name]". Once per [key]. */
    fun exercise(key: Any, name: String, phase: CuePhase) = scheduler.exercise(key, name, phase)

    fun nextUp(name: String) = scheduler.nextUp(name)

    fun announce(text: String) = scheduler.announce(text)

    fun switchSides() = scheduler.switchSides()

    /** Says "Set done" and ends any rep count. */
    fun setDone() = scheduler.setDone()

    /** Pass the rest timer's deadline whenever it changes; warns five seconds before it ends. */
    fun restDeadline(deadlineElapsedMs: Long?) = scheduler.rest(deadlineElapsedMs)

    fun startReps(
        target: Int,
        secondsPerRep: Double = CueScheduler.SECONDS_PER_REP,
        leadInSeconds: Double = CueScheduler.LEAD_IN_SECONDS,
    ) = scheduler.startReps(target, secondsPerRep, leadInSeconds)

    fun updateRepTarget(target: Int) = scheduler.updateRepTarget(target)

    fun stopReps() = scheduler.stopReps()

    /** Goes quiet at once and drops all waiting cues, for example when the voice is switched off. */
    fun stop() {
        scheduler.reset()
        waiting.clear()
        runCatching { engine?.stop() }
        speaking.clear()
        abandonFocus()
    }

    fun shutdown() {
        if (closed) return
        stop()
        closed = true
        handler.removeCallbacksAndMessages(null)
        releaseWakeLock()
        runCatching { engine?.shutdown() }
        engine = null
        ready = false
    }

    private fun speak(cue: Cue) {
        if (closed || failed || !VoiceSettings.isEnabled(appContext)) return
        if (!ready) {
            if (cue.urgent) waiting.clear()
            waiting.addLast(cue)
            while (waiting.size > MAX_WAITING) waiting.removeFirst()
            startEngine()
            return
        }
        val tts = engine ?: return
        runCatching {
            useAppLanguage(tts)
            val id = "cue-${++utterance}"
            if (cue.urgent) speaking.clear()
            speaking.add(id)
            audio?.requestAudioFocus(focus)
            val mode = if (cue.urgent) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (tts.speak(tr(cue.text), mode, null, id) != TextToSpeech.SUCCESS) finished(id)
        }.onFailure {
            speaking.clear()
            abandonFocus()
        }
    }

    private fun startEngine() {
        if (engine != null || failed || closed) return
        engine = runCatching {
            // The result can arrive before the constructor returns, so it is handled on the next turn of the loop.
            TextToSpeech(appContext) { status -> handler.post { started(status) } }
        }.onFailure { failed = true }.getOrNull()
    }

    private fun started(status: Int) {
        val tts = engine ?: return
        if (closed) return
        if (status != TextToSpeech.SUCCESS) {
            failed = true
            waiting.clear()
            runCatching { tts.shutdown() }
            engine = null
            return
        }
        runCatching {
            tts.setAudioAttributes(attributes)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) = Unit

                override fun onDone(utteranceId: String) {
                    handler.post { finished(utteranceId) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String) {
                    handler.post { finished(utteranceId) }
                }

                override fun onStop(utteranceId: String, interrupted: Boolean) {
                    handler.post { finished(utteranceId) }
                }
            })
        }
        ready = true
        // Urgent cues must not flush the ones said just before them here.
        while (waiting.isNotEmpty()) speak(waiting.removeFirst().copy(urgent = false))
    }

    private fun finished(id: String) {
        if (speaking.remove(id) && speaking.isEmpty()) abandonFocus()
    }

    /** Hinglish is written in English letters, so an Indian English voice reads it best. */
    private fun useAppLanguage(tts: TextToSpeech) {
        val wanted = when {
            AppLanguage.isHinglish -> Locale.forLanguageTag("en-IN")
            Locale.getDefault().language == "en" -> Locale.getDefault()
            else -> Locale.US
        }
        if (wanted == language) return
        if (tts.setLanguage(wanted) < TextToSpeech.LANG_AVAILABLE) tts.setLanguage(Locale.US)
        language = wanted
    }

    private fun abandonFocus() {
        runCatching { audio?.abandonAudioFocusRequest(focus) }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
    }

    private companion object {
        const val WAKE_MARGIN_MS = 5_000L
        const val MAX_WAITING = 4
    }
}

/** A [VoiceCoach] that lasts as long as the calling screen. */
@Composable
internal fun rememberVoiceCoach(): VoiceCoach {
    val context = LocalContext.current.applicationContext
    val coach = remember(context) { VoiceCoach(context) }
    DisposableEffect(coach) { onDispose { coach.shutdown() } }
    return coach
}
