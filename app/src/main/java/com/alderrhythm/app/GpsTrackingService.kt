package com.alderrhythm.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import com.alderrhythm.app.i18n.tr
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.alderrhythm.app.domain.GpsActivityKind
import com.alderrhythm.app.domain.GpsPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class GpsStatus { READY, STARTING, SEARCHING, RECORDING, PAUSED, SAVED, PERMISSION, LOCATION_OFF, UNAVAILABLE }

internal data class GpsDraft(
    val kind: GpsActivityKind = GpsActivityKind.BIKE,
    val customTitle: String = "",
    val status: GpsStatus = GpsStatus.READY,
    val startedAtMs: Long = 0,
    val elapsedMs: Long = 0,
    val runningSinceMs: Long? = null,
    val points: List<GpsPoint> = emptyList(),
    val livePosition: GpsPoint? = null,
    val accuracyMeters: Float? = null,
) {
    val active get() = status == GpsStatus.STARTING || runningSinceMs != null

    fun elapsedSeconds(now: Long = SystemClock.elapsedRealtime()): Int =
        ((elapsedMs + (runningSinceMs?.let { (now - it).coerceAtLeast(0L) } ?: 0L)) / 1000).toInt()
}

/** Shared by the location service and Track screen. Mutations run on Android's main thread. */
internal class GpsRecording(private val context: Context) {
    private val draft = MutableStateFlow(GpsDraft())
    val state = draft.asStateFlow()

    /** Shared by the preview and the recording, so pressing Start keeps the settled position. */
    val motion = GpsMotionFilter()
    var segment = 0
        private set

    fun select(kind: GpsActivityKind) {
        if (!draft.value.active && draft.value.startedAtMs == 0L) draft.value = draft.value.copy(kind = kind)
    }

    fun setCustomTitle(title: String) {
        if (!draft.value.active && draft.value.startedAtMs == 0L) draft.value = draft.value.copy(customTitle = title.take(60))
    }

    fun start() {
        if (draft.value.active) return
        if (!hasPreciseLocation(context)) return mark(GpsStatus.PERMISSION)
        val location = context.getSystemService(LocationManager::class.java)
        if (location.liveProviders().isEmpty()) return mark(GpsStatus.LOCATION_OFF)
        draft.value = draft.value.copy(status = GpsStatus.STARTING)
        val intent = Intent(context, GpsTrackingService::class.java).putExtra(EXTRA_SEGMENT, ++segment)
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (_: SecurityException) {
            mark(GpsStatus.PERMISSION)
        } catch (_: IllegalStateException) {
            mark(GpsStatus.UNAVAILABLE)
        }
    }

    /** The fix behind each route point, so later fixes can refine it. */
    private val pointFixMs = ArrayList<Long>()

    fun begin() {
        draft.value = draft.value.copy(
            status = GpsStatus.SEARCHING,
            startedAtMs = draft.value.startedAtMs.takeIf { it > 0 } ?: System.currentTimeMillis(),
            runningSinceMs = SystemClock.elapsedRealtime(),
        )
    }

    /** Filters a fix for display. Null means the fix was too old, too vague or implausible. */
    fun locate(location: Location): GpsEstimate? {
        val age = SystemClock.elapsedRealtime() - location.elapsedRealtimeNanos / 1_000_000
        if (!GpsFixPolicy.canShow(age, location.accuracy.takeIf { location.hasAccuracy() })) return null
        return motion.accept(location.toSample())
    }

    fun showPosition(location: Location): GpsEstimate? {
        val estimate = locate(location) ?: return null
        draft.value = draft.value.copy(
            livePosition = GpsPoint(estimate.lat, estimate.lon, location.time),
            accuracyMeters = estimate.accuracyMeters,
        )
        return estimate
    }

    fun add(location: Location) {
        val estimate = showPosition(location) ?: return
        val current = draft.value
        val start = current.runningSinceMs ?: return
        val fixMs = location.elapsedRealtimeNanos / 1_000_000
        if (!GpsFixPolicy.canRecord(
                SystemClock.elapsedRealtime() - fixMs,
                location.accuracy.takeIf { location.hasAccuracy() },
                afterSegmentStart = fixMs >= start,
            )) return
        val gpsOn = LocationManager.GPS_PROVIDER in context.getSystemService(LocationManager::class.java).liveProviders()
        if (!GpsFixPolicy.trusts(location.provider == LocationManager.GPS_PROVIDER, gpsOn)) return
        val startsSegment = current.status == GpsStatus.SEARCHING
        val points = refine(current.points)
        val prior = points.lastOrNull()
        if (prior != null && !startsSegment) {
            val distance = FloatArray(1)
            Location.distanceBetween(prior.lat, prior.lon, estimate.lat, estimate.lon, distance)
            if (distance[0] < GpsFixPolicy.minimumStepMeters(
                    // Without a measured speed the raw accuracy is the honest measure of jitter.
                    if (location.hasSpeed()) estimate.accuracyMeters else location.accuracy,
                    location.speed.takeIf { location.hasSpeed() },
                )) {
                draft.value = current.copy(points = points)
                return
            }
        }
        val point = GpsPoint(estimate.lat, estimate.lon, location.time, startsSegment && prior != null)
        draft.value = current.copy(status = GpsStatus.RECORDING, points = points + point)
        pointFixMs += fixMs
    }

    /** Redraws the newest part of the route with what later fixes revealed. Older points never change again. */
    private fun refine(points: List<GpsPoint>): List<GpsPoint> {
        val better = motion.smoothed()
        val refined = points.toMutableList()
        for (i in points.indices.reversed()) {
            val at = better[pointFixMs.getOrNull(i) ?: break] ?: break
            refined[i] = points[i].copy(lat = at.lat, lon = at.lon)
        }
        return refined
    }

    fun pause() {
        mark(GpsStatus.PAUSED)
        context.stopService(Intent(context, GpsTrackingService::class.java))
    }

    fun mark(status: GpsStatus) {
        val current = draft.value
        val activeMs = current.runningSinceMs?.let { (SystemClock.elapsedRealtime() - it).coerceAtLeast(0L) } ?: 0L
        draft.value = current.copy(status = status, elapsedMs = current.elapsedMs + activeMs, runningSinceMs = null)
    }

    fun clear(status: GpsStatus = GpsStatus.READY) {
        if (draft.value.active) pause()
        pointFixMs.clear()
        draft.value = GpsDraft(kind = draft.value.kind, status = status)
    }
}

internal fun hasPreciseLocation(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private const val EXTRA_SEGMENT = "segment"

class GpsTrackingService : Service() {
    private val recording get() = (application as AlderRhythmApplication).gpsRecording
    private val location by lazy { getSystemService(LocationManager::class.java) }
    private var segment = 0

    private val listener = object : LocationListener {
        override fun onLocationChanged(fix: Location) {
            if (segment == recording.segment) recording.add(fix)
        }

        override fun onProviderDisabled(provider: String) {
            if (segment != recording.segment || location.liveProviders().isNotEmpty()) return
            recording.mark(GpsStatus.LOCATION_OFF)
            stopSelf()
        }

        override fun onProviderEnabled(provider: String) = Unit

        @Deprecated("Required on Android 9 and earlier")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val requested = intent?.getIntExtra(EXTRA_SEGMENT, 0) ?: 0
        if (intent?.action == ACTION_PAUSE) {
            if (requested == recording.segment && recording.state.value.active) recording.pause()
            return START_NOT_STICKY
        }
        if (requested != recording.segment || !recording.state.value.active) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        segment = requested
        try {
            val notification = notification()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            val providers = location.liveProviders()
            if (providers.isEmpty()) {
                recording.mark(GpsStatus.LOCATION_OFF)
                stopSelf(startId)
            } else {
                location.removeUpdates(listener)
                recording.begin()
                providers.forEach { provider ->
                    location.getLastKnownLocation(provider)?.let(recording::showPosition)
                    location.requestFastUpdates(provider, this, listener)
                }
            }
        } catch (_: SecurityException) {
            recording.mark(if (hasPreciseLocation(this)) GpsStatus.UNAVAILABLE else GpsStatus.PERMISSION)
            stopSelf(startId)
        } catch (_: IllegalArgumentException) {
            recording.mark(GpsStatus.UNAVAILABLE)
            stopSelf(startId)
        } catch (_: IllegalStateException) {
            // Android refuses a recording that starts while the app is out of sight.
            recording.mark(GpsStatus.UNAVAILABLE)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { location.removeUpdates(listener) }
        if (segment == recording.segment && recording.state.value.active) recording.mark(GpsStatus.PAUSED)
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, tr("GPS tracking"), NotificationManager.IMPORTANCE_LOW),
        )
        val openApp = PendingIntent.getActivity(
            this, 243, Intent(this, MainActivity::class.java)
                .setAction(ACTION_OPEN_GPS)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val pause = PendingIntent.getService(
            this, segment, Intent(this, GpsTrackingService::class.java)
                .setAction(ACTION_PAUSE).putExtra(EXTRA_SEGMENT, segment),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
        )
        val title = "Recording " + recording.state.value.kind.label.lowercase() + " with GPS"
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(tr(title))
            .setContentIntent(openApp)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_pause), tr("Pause"), pause).build())
            .build()
    }

    private companion object {
        const val ACTION_PAUSE = "com.alderrhythm.app.PAUSE_GPS"
        const val CHANNEL = "gps-recording"
        const val NOTIFICATION_ID = 243
    }
}

private fun Location.toSample() = GpsSample(
    lat = latitude,
    lon = longitude,
    accuracyMeters = accuracy,
    atMs = elapsedRealtimeNanos / 1_000_000,
    speedMps = speed.takeIf { hasSpeed() },
    // Some chips report 0 for a heading they do not know, which would steer the prediction north.
    bearingDeg = bearing.takeIf { hasBearing() && it != 0f },
    bearingAccuracyDeg = bearingAccuracyDegrees.takeIf { hasBearingAccuracy() },
    speedAccuracyMps = speedAccuracyMetersPerSecond.takeIf { hasSpeedAccuracy() },
    satellite = provider == LocationManager.GPS_PROVIDER,
)

/** Asks for a fix every 0.1 s. Most phones answer about once a second; those that can go faster will. */
@SuppressLint("MissingPermission")
internal fun LocationManager.requestFastUpdates(provider: String, context: Context, listener: LocationListener) {
    val interval = if (provider == LocationManager.GPS_PROVIDER) FIX_INTERVAL_MS else 1_000L
    if (Build.VERSION.SDK_INT >= 31) {
        requestLocationUpdates(
            provider,
            LocationRequest.Builder(interval).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build(),
            context.mainExecutor,
            listener,
        )
    } else {
        requestLocationUpdates(provider, interval, 0f, listener, Looper.getMainLooper())
    }
}

internal const val FIX_INTERVAL_MS = 100L

internal fun LocationManager.liveProviders(): List<String> =
    listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { provider ->
        runCatching { isProviderEnabled(provider) }.getOrDefault(false)
    }

internal fun hasAnyLocation(context: Context): Boolean =
    hasPreciseLocation(context) ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
internal fun LocationManager.bestLastKnownLocation(maxAgeMs: Long = 86_400_000L): Location? {
    val providers = buildList {
        if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.PASSIVE_PROVIDER)
    }
    val nowElapsed = SystemClock.elapsedRealtime()
    return providers.mapNotNull { provider ->
        runCatching { getLastKnownLocation(provider) }.getOrNull()
    }.filter { loc ->
        val age = nowElapsed - loc.elapsedRealtimeNanos / 1_000_000L
        age in 0L..maxAgeMs
    }.maxByOrNull { it.time }
}
