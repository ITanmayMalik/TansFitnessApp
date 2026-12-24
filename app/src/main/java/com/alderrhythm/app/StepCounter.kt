package com.alderrhythm.app

import android.Manifest
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private const val PREFS = "step_counter"
private const val LAST_TOTAL = "last_total"
private const val LAST_TIME = "last_time"
private const val SAVE_EVERY_MS = 3_000L
private const val READ_TIMEOUT_MS = 8_000L
private const val CHECK_EVERY_MS = 30 * 60_000L
private const val JOB_ID = 68
private const val LONGEST_GAP_DAYS = 7L
private const val SMALL_DROP = 50f

/** Steps since [last]. The first reading only sets the start; a lower total means the phone restarted counting. */
internal fun newSteps(last: Float?, total: Float): Int = when {
    last == null -> 0
    total >= last -> (total - last).toInt()
    else -> total.toInt()
}

/** Shares [steps] between the days from [fromMs] to [toMs] by time, so yesterday's walk is not added to today. */
internal fun stepsByDay(steps: Int, fromMs: Long?, toMs: Long, zone: ZoneId): Map<LocalDate, Int> {
    if (steps <= 0) return emptyMap()
    val today = Instant.ofEpochMilli(toMs).atZone(zone).toLocalDate()
    val from = (fromMs ?: toMs).coerceIn(toMs - LONGEST_GAP_DAYS * 86_400_000L, toMs)
    val firstDay = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
    if (firstDay == today) return mapOf(today to steps)
    val result = linkedMapOf<LocalDate, Int>()
    var given = 0
    var day = firstDay
    while (day < today) {
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val soFar = (steps.toDouble() * (end - from) / (toMs - from)).toInt()
        if (soFar > given) result[day] = soFar - given
        given = soFar
        day = day.plusDays(1)
    }
    if (steps > given) result[today] = steps - given
    return result
}

/**
 * Counts steps with the phone's own step sensor. The sensor reports a running total since the phone
 * started, so the last total is remembered and only new steps are added. It keeps listening while the
 * app is in the background, and a small job reads the total now and then in case Android closed the app.
 * Nothing leaves the phone.
 */
internal class StepCounter(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onSteps: suspend (LocalDate, Int) -> Unit,
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val manager by lazy { context.getSystemService(SensorManager::class.java) }
    private val sensor by lazy { manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }
    private val main = Handler(Looper.getMainLooper())
    private val saving = Mutex()
    internal var listening = false
        private set
    private var latest: Float? = null

    val hasSensor: Boolean get() = sensor != null

    fun isAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    // Saving rereads the app's data, so steps are saved together every few seconds rather than one by one.
    private val save = Runnable {
        val total = latest ?: return@Runnable
        latest = null
        scope.launch { record(total) }
    }

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val total = event.values.firstOrNull() ?: return
            if (latest == null) main.postDelayed(save, SAVE_EVERY_MS)
            latest = total
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /** Safe to call often. Call from the main thread once steps are allowed. */
    fun start() {
        if (listening || !isAllowed()) return
        val steps = sensor ?: return
        listening = runCatching { manager.registerListener(listener, steps, SensorManager.SENSOR_DELAY_NORMAL, main) }
            .getOrDefault(false)
        val jobs = context.getSystemService(JobScheduler::class.java) ?: return
        if (jobs.getPendingJob(JOB_ID) == null) runCatching {
            jobs.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, StepJobService::class.java))
                    .setPeriodic(CHECK_EVERY_MS)
                    .setPersisted(true)
                    .build(),
            )
        }
    }

    /** One reading, for the background job. */
    suspend fun readOnce() {
        val steps = sensor ?: return
        if (!isAllowed()) return
        val reading = CompletableDeferred<Float>()
        val once = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                event.values.firstOrNull()?.let(reading::complete)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        try {
            if (!manager.registerListener(once, steps, SensorManager.SENSOR_DELAY_NORMAL, main)) return
            withTimeoutOrNull(READ_TIMEOUT_MS) { reading.await() }?.let { record(it) }
        } finally {
            manager.unregisterListener(once)
        }
    }

    internal suspend fun record(total: Float, now: Long = System.currentTimeMillis()) = saving.withLock {
        val last = if (prefs.contains(LAST_TOTAL)) prefs.getFloat(LAST_TOTAL, total) else null
        val lastTime = if (prefs.contains(LAST_TIME)) prefs.getLong(LAST_TIME, now) else null
        val phoneStarted = now - SystemClock.elapsedRealtime()
        // Two readings saved out of order would look like a restart and add the whole total again.
        if (last != null && total < last && last - total < SMALL_DROP && phoneStarted <= (lastTime ?: 0L)) return@withLock
        // After a restart every step in the total was taken since the phone started.
        val since = if (last != null && total < last) {
            maxOf(lastTime ?: 0L, phoneStarted)
        } else {
            lastTime
        }
        prefs.edit().putFloat(LAST_TOTAL, total).putLong(LAST_TIME, now).apply()
        stepsByDay(newSteps(last, total), since, now, ZoneId.systemDefault()).forEach { (day, steps) -> onSteps(day, steps) }
    }
}

/** Reads the step total about every half hour while the app is closed. */
class StepJobService : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as AlderRhythmApplication
        job = app.backgroundScope.launch {
            try {
                runCatching { app.steps.readOnce() }
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        return false
    }
}
