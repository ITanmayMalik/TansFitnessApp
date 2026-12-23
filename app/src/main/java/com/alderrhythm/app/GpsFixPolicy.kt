package com.alderrhythm.app

internal object GpsFixPolicy {
    fun canShow(ageMs: Long, accuracyMeters: Float?): Boolean =
        ageMs in 0..60_000 && accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters >= 0

    fun canRecord(ageMs: Long, accuracyMeters: Float?, afterSegmentStart: Boolean): Boolean =
        afterSegmentStart && canShow(ageMs, accuracyMeters) && ageMs <= 15_000 && accuracyMeters!! <= 35f

    /**
     * Small steps while moving keep corners sharp; larger ones while still keep jitter out of the distance.
     * Only a speed the receiver measured counts as moving, because jitter alone can look like speed.
     */
    fun minimumStepMeters(accuracyMeters: Float, measuredSpeedMps: Float?): Float =
        if (measuredSpeedMps != null && measuredSpeedMps >= 0.6f) maxOf(2f, accuracyMeters * 0.35f) else maxOf(5f, accuracyMeters)
}
