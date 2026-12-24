package com.alderrhythm.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class RestTimerService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CustomFitnessApp:RestTimer")
    }
    private var tone: ToneGenerator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val seconds = intent?.getIntExtra(EXTRA_SECONDS, 60)?.coerceIn(5, LONGEST_SECONDS) ?: 60
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Rest timer", NotificationManager.IMPORTANCE_LOW),
        )
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("Tan's Fitness App rest timer")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(openApp)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(System.currentTimeMillis() + seconds * 1000L)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        } else {
            startForeground(NOTIFICATION, notification)
        }

        handler.removeCallbacksAndMessages(null)
        releaseResources()
        val duration = seconds * 1000L
        wakeLock.acquire(duration + 2_000L)
        runningDeadline.value = SystemClock.elapsedRealtime() + duration
        handler.postDelayed({
            runningDeadline.value = null
            tone = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75) }.getOrNull()
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 450)
            handler.postDelayed({ stopSelf(startId) }, 500L)
        }, duration)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        stopSelf(startId)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runningDeadline.value = null
        releaseResources()
        super.onDestroy()
    }

    private fun releaseResources() {
        tone?.release()
        tone = null
        if (wakeLock.isHeld) wakeLock.release()
    }

    companion object {
        private const val CHANNEL = "rest_timer"
        /** The longest rest plus a few extra "+15 sec" taps, inside the three minutes Android allows. */
        private const val LONGEST_SECONDS = 170
        private const val NOTIFICATION = 67
        private const val EXTRA_SECONDS = "seconds"
        private val runningDeadline = MutableStateFlow<Long?>(null)

        fun controls(context: Context): RestTimer = object : RestTimer {
            private val appContext = context.applicationContext
            override val deadlineElapsedMs: StateFlow<Long?> = runningDeadline

            override fun start(seconds: Int) {
                try {
                    appContext.startForegroundService(
                        Intent(appContext, RestTimerService::class.java).putExtra(EXTRA_SECONDS, seconds),
                    )
                } catch (_: IllegalStateException) {
                    // A timed set can end with the screen locked, when Android refuses new timers. Skip the rest, keep the set.
                }
            }

            override fun cancel() {
                appContext.stopService(Intent(appContext, RestTimerService::class.java))
            }
        }
    }
}
