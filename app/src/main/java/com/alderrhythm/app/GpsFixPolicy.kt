package com.alderrhythm.app

internal object GpsFixPolicy {
    fun canShow(ageMs: Long, accuracyMeters: Float?): Boolean =
        ageMs in 0..60_000 && accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters >= 0

    fun canRecord(ageMs: Long, accuracyMeters: Float?, afterSegmentStart: Boolean): Boolean =
        afterSegmentStart && canShow(ageMs, accuracyMeters) && ageMs <= 15_000 && accuracyMeters!! <= 35f
}
