package com.alderrhythm.app

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal data class GpsSample(
    val lat: Double,
    val lon: Double,
    val accuracyMeters: Float,
    /** Monotonic clock, so wall clock changes never bend the track. */
    val atMs: Long,
    val speedMps: Float? = null,
    val bearingDeg: Float? = null,
    val bearingAccuracyDeg: Float? = null,
    val speedAccuracyMps: Float? = null,
    /** Satellite fixes win; network and fused fixes only fill in when satellites go quiet. */
    val satellite: Boolean = true,
)

internal data class GpsEstimate(
    val lat: Double,
    val lon: Double,
    val accuracyMeters: Float,
    val speedMps: Double,
    val bearingDeg: Double?,
)

/**
 * Constant-velocity Kalman filter over GPS fixes. Phones deliver about one fix a second, so [at] predicts the
 * position between fixes from measured speed and heading, which lets the map move ten times a second.
 */
internal class GpsMotionFilter {
    private class Axis(var position: Double, variance: Double) {
        var velocity = 0.0
        private var pp = variance
        private var pv = 0.0
        private var vv = 25.0
        val variance get() = pp

        fun predict(dt: Double) {
            position += velocity * dt
            val q = ACCELERATION * ACCELERATION
            pp += 2 * dt * pv + dt * dt * vv + q * dt * dt * dt * dt / 4
            pv += dt * vv + q * dt * dt * dt / 2
            vv += q * dt * dt
        }

        fun correctPosition(measured: Double, noise: Double) {
            val total = pp + noise
            val gainP = pp / total
            val gainV = pv / total
            val miss = measured - position
            position += gainP * miss
            velocity += gainV * miss
            vv -= gainV * pv
            pv *= 1 - gainP
            pp *= 1 - gainP
        }

        fun correctVelocity(measured: Double, noise: Double) {
            val total = vv + noise
            val gainP = pv / total
            val gainV = vv / total
            val miss = measured - velocity
            position += gainP * miss
            velocity += gainV * miss
            pp -= gainP * pv
            pv *= 1 - gainV
            vv *= 1 - gainV
        }
    }

    private var originLat = 0.0
    private var originLon = 0.0
    private var east: Axis? = null
    private var north: Axis? = null
    private var lastMs = 0L
    private var lastSatelliteMs: Long? = null
    private var outliers = 0

    fun reset() {
        east = null
        north = null
        lastSatelliteMs = null
        outliers = 0
    }

    /** Returns the corrected position, or null when the fix was ignored as stale, inferior or impossible. */
    fun accept(fix: GpsSample): GpsEstimate? {
        if (!fix.accuracyMeters.isFinite() || fix.accuracyMeters < 0) return null
        val satelliteAge = lastSatelliteMs?.let { fix.atMs - it }
        if (!fix.satellite && satelliteAge != null && satelliteAge < SATELLITE_HOLD_MS) return null
        val e = east
        val n = north
        val noise = (fix.accuracyMeters.coerceAtLeast(2f) / 1.5).let { it * it }
        if (e == null || n == null || fix.atMs - lastMs > GAP_MS) {
            start(fix, noise)
        } else {
            if (fix.atMs < lastMs) return null
            val dt = (fix.atMs - lastMs) / 1000.0
            e.predict(dt)
            n.predict(dt)
            lastMs = fix.atMs
            val x = toEast(fix.lon)
            val y = toNorth(fix.lat)
            val allowed = maxOf(20.0, 4 * kotlin.math.sqrt(maxOf(e.variance, n.variance) + noise))
            if (hypot(x - e.position, y - n.position) > allowed) {
                // One wild fix is a reflection. Several in a row mean we really are somewhere else.
                if (++outliers < 3) return null
                start(fix, noise)
            } else {
                outliers = 0
                e.correctPosition(x, noise)
                n.correctPosition(y, noise)
                measureVelocity(fix)
            }
        }
        if (fix.satellite) lastSatelliteMs = fix.atMs
        return at(fix.atMs)
    }

    /** False once the last fix is old, for example when the map is reopened somewhere else hours later. */
    fun isFresh(nowMs: Long) = east != null && nowMs - lastMs <= GAP_MS

    /** Best position for this moment. Prediction stops after a short while so a lost signal does not drift away. */
    fun at(nowMs: Long): GpsEstimate? {
        val e = east ?: return null
        val n = north ?: return null
        val speed = hypot(e.velocity, n.velocity)
        val dt = if (speed < STILL_MPS) 0.0 else ((nowMs - lastMs).coerceIn(0, PREDICT_MS)) / 1000.0
        return GpsEstimate(
            lat = originLat + (n.position + n.velocity * dt) / METERS_PER_DEGREE,
            lon = originLon + (e.position + e.velocity * dt) / (METERS_PER_DEGREE * cos(originLat * PI / 180)),
            accuracyMeters = (1.5 * kotlin.math.sqrt(maxOf(e.variance, n.variance))).toFloat(),
            speedMps = speed,
            bearingDeg = if (speed < 1.0) null else (atan2(e.velocity, n.velocity) * 180 / PI + 360) % 360,
        )
    }

    private fun start(fix: GpsSample, noise: Double) {
        originLat = fix.lat
        originLon = fix.lon
        east = Axis(0.0, noise)
        north = Axis(0.0, noise)
        lastMs = fix.atMs
        outliers = 0
        measureVelocity(fix)
    }

    private fun measureVelocity(fix: GpsSample) {
        val speed = fix.speedMps?.toDouble() ?: return
        val noise = (fix.speedAccuracyMps?.toDouble()?.takeIf { it > 0 } ?: 0.7).coerceAtLeast(0.2).let { it * it }
        if (speed < 0.3) {
            east?.correctVelocity(0.0, noise)
            north?.correctVelocity(0.0, noise)
        } else if (fix.bearingDeg != null && (fix.bearingAccuracyDeg ?: 10f) <= 45f) {
            val heading = fix.bearingDeg * PI / 180
            // A vague heading says little about sideways speed, so it counts for less.
            val sideways = speed * sin((fix.bearingAccuracyDeg ?: 10f) * PI / 180)
            val noise = maxOf(noise, sideways * sideways)
            east?.correctVelocity(speed * sin(heading), noise)
            north?.correctVelocity(speed * cos(heading), noise)
        }
    }

    private fun toEast(lon: Double) = (lon - originLon) * METERS_PER_DEGREE * cos(originLat * PI / 180)
    private fun toNorth(lat: Double) = (lat - originLat) * METERS_PER_DEGREE

    private companion object {
        const val METERS_PER_DEGREE = 6_371_000 * PI / 180
        const val ACCELERATION = 1.8
        const val STILL_MPS = 0.4
        const val PREDICT_MS = 2_000L
        const val GAP_MS = 12_000L
        const val SATELLITE_HOLD_MS = 6_000L
    }
}
