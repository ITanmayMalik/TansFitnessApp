package com.alderrhythm.app

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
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
 *
 * GPS error drifts slowly, so each fix alone can sit metres to one side. [smoothed] goes back over the last half
 * minute with everything learned since, which is what keeps a recorded line from zigzagging.
 */
internal class GpsMotionFilter {
    private class Axis(var position: Double, variance: Double) {
        var velocity = 0.0
        private var pp = variance
        private var pv = 0.0
        private var vv = 25.0
        val variance get() = pp

        fun state() = AxisState(position, velocity, pp, pv, vv)

        fun predict(dt: Double, acceleration: Double) {
            position += velocity * dt
            val q = acceleration * acceleration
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

    private class AxisState(val x: Double, val v: Double, val pp: Double, val pv: Double, val vv: Double)

    /** One fix: what was expected before it ([eastBefore]) and what was believed after it ([eastAfter]). */
    private class Step(
        val atMs: Long, val dt: Double,
        val eastBefore: AxisState, val northBefore: AxisState,
        val eastAfter: AxisState, val northAfter: AxisState,
    )

    private val history = ArrayDeque<Step>()
    private var originLat = 0.0
    private var originLon = 0.0
    private var east: Axis? = null
    private var north: Axis? = null
    private var lastMs = 0L
    private var lastSatelliteMs: Long? = null
    private var outliers = 0
    private var fromSatellite = false

    // How far the drawn dot still is from the corrected position. It fades out so corrections never look like a hop.
    private var slipEast = 0.0
    private var slipNorth = 0.0

    fun reset() {
        history.clear()
        slipEast = 0.0
        slipNorth = 0.0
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
        val noise = fix.accuracyMeters.coerceAtLeast(2f).toDouble().let { it * it }
        // A rough network position must not drag the first satellite fixes toward it.
        if (e == null || n == null || fix.atMs - lastMs > GAP_MS || (fix.satellite && !fromSatellite)) {
            start(fix, noise)
        } else {
            if (fix.atMs < lastMs) return null
            val dt = (fix.atMs - lastMs) / 1000.0
            val fade = slipLeft(fix.atMs)
            val acceleration = (0.4 + 0.07 * hypot(e.velocity, n.velocity)).coerceIn(0.5, 1.2)
            e.predict(dt, acceleration)
            n.predict(dt, acceleration)
            lastMs = fix.atMs
            slipEast *= fade
            slipNorth *= fade
            val eastBefore = e.state()
            val northBefore = n.state()
            fun remember() {
                history.addLast(Step(fix.atMs, dt, eastBefore, northBefore, e.state(), n.state()))
                while (history.size > MAX_HISTORY || fix.atMs - history.first().atMs > SMOOTH_MS) history.removeFirst()
            }
            val x = toEast(fix.lon)
            val y = toNorth(fix.lat)
            val allowed = maxOf(20.0, 4 * kotlin.math.sqrt(maxOf(e.variance, n.variance) + noise))
            if (hypot(x - e.position, y - n.position) > allowed) {
                // One wild fix is a reflection. Several in a row mean we really are somewhere else.
                if (++outliers < 3) {
                    remember()
                    return null
                }
                start(fix, noise)
            } else {
                outliers = 0
                e.correctPosition(x, noise)
                n.correctPosition(y, noise)
                measureVelocity(fix)
                remember()
                slipEast += eastBefore.x - e.position
                slipNorth += northBefore.x - n.position
                if (hypot(slipEast, slipNorth) > MAX_SLIP_METERS) {
                    slipEast = 0.0
                    slipNorth = 0.0
                }
            }
        }
        fromSatellite = fix.satellite
        if (fix.satellite) lastSatelliteMs = fix.atMs
        return at(fix.atMs)
    }

    /** False once the last fix is old, for example when the map is reopened somewhere else hours later. */
    fun isFresh(nowMs: Long) = east != null && nowMs - lastMs <= GAP_MS

    /** The last half minute of fixes, each corrected with the fixes that came after it. Keys are [GpsSample.atMs]. */
    fun smoothed(): Map<Long, GpsEstimate> {
        val last = history.lastOrNull() ?: return emptyMap()
        val result = HashMap<Long, GpsEstimate>(history.size * 2)
        var east = last.eastAfter
        var north = last.northAfter
        for (i in history.indices.reversed()) {
            val step = history[i]
            if (i < history.lastIndex) {
                val next = history[i + 1]
                east = lookBack(step.eastAfter, next.eastBefore, east, next.dt)
                north = lookBack(step.northAfter, next.northBefore, north, next.dt)
            }
            result[step.atMs] = estimate(east.x, north.x, east.v, north.v, maxOf(step.eastAfter.pp, step.northAfter.pp))
        }
        return result
    }

    /** One backward step of a Rauch-Tung-Striebel smoother. */
    private fun lookBack(now: AxisState, expected: AxisState, better: AxisState, dt: Double): AxisState {
        val det = expected.pp * expected.vv - expected.pv * expected.pv
        if (det <= 1e-12) return now
        val a = now.pp + dt * now.pv
        val b = now.pv + dt * now.vv
        val dx = better.x - expected.x
        val dv = better.v - expected.v
        return AxisState(
            x = now.x + ((a * expected.vv - now.pv * expected.pv) * dx + (now.pv * expected.pp - a * expected.pv) * dv) / det,
            v = now.v + ((b * expected.vv - now.vv * expected.pv) * dx + (now.vv * expected.pp - b * expected.pv) * dv) / det,
            pp = now.pp, pv = now.pv, vv = now.vv,
        )
    }

    /** Where to draw the dot: [at], with each new correction eased in instead of jumping sideways. */
    fun shown(nowMs: Long): GpsEstimate? {
        val best = at(nowMs) ?: return null
        val left = slipLeft(nowMs)
        return best.copy(
            lat = best.lat + slipNorth * left / METERS_PER_DEGREE,
            lon = best.lon + slipEast * left / (METERS_PER_DEGREE * cos(originLat * PI / 180)),
        )
    }

    private fun slipLeft(nowMs: Long) = exp(-(nowMs - lastMs).coerceAtLeast(0) / SLIP_FADE_MS)

    /** Best position for this moment. Prediction stops after a short while so a lost signal does not drift away. */
    fun at(nowMs: Long): GpsEstimate? {
        val e = east ?: return null
        val n = north ?: return null
        val speed = hypot(e.velocity, n.velocity)
        val dt = if (speed < STILL_MPS) 0.0 else ((nowMs - lastMs).coerceIn(0, PREDICT_MS)) / 1000.0
        return estimate(
            e.position + e.velocity * dt, n.position + n.velocity * dt, e.velocity, n.velocity, maxOf(e.variance, n.variance),
        )
    }

    private fun estimate(east: Double, north: Double, eastSpeed: Double, northSpeed: Double, variance: Double): GpsEstimate {
        val speed = hypot(eastSpeed, northSpeed)
        return GpsEstimate(
            lat = originLat + north / METERS_PER_DEGREE,
            lon = originLon + east / (METERS_PER_DEGREE * cos(originLat * PI / 180)),
            accuracyMeters = (1.5 * kotlin.math.sqrt(variance)).toFloat(),
            speedMps = speed,
            bearingDeg = if (speed < 1.0) null else (atan2(eastSpeed, northSpeed) * 180 / PI + 360) % 360,
        )
    }

    private fun start(fix: GpsSample, noise: Double) {
        originLat = fix.lat
        originLon = fix.lon
        east = Axis(0.0, noise)
        north = Axis(0.0, noise)
        lastMs = fix.atMs
        outliers = 0
        slipEast = 0.0
        slipNorth = 0.0
        measureVelocity(fix)
        val e = requireNotNull(east).state()
        val n = requireNotNull(north).state()
        history.clear()
        history.addLast(Step(fix.atMs, 0.0, e, n, e, n))
    }

    private fun measureVelocity(fix: GpsSample) {
        val speed = fix.speedMps?.toDouble() ?: return
        val noise = (fix.speedAccuracyMps?.toDouble()?.takeIf { it > 0 } ?: 0.7).coerceAtLeast(0.4).let { it * it }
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
        const val SMOOTH_MS = 30_000L
        const val MAX_HISTORY = 120
        const val SLIP_FADE_MS = 700.0
        const val MAX_SLIP_METERS = 15.0
        const val STILL_MPS = 0.4
        const val PREDICT_MS = 2_000L
        const val GAP_MS = 12_000L
        const val SATELLITE_HOLD_MS = 6_000L
    }
}
