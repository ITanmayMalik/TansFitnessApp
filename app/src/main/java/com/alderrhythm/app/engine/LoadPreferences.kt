package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import kotlin.math.ln

internal fun Load.preferenceKey() = "gear:$kind:$pieces:${machine ?: ""}"
internal fun loadChangeDifficulty(before: Load, after: Load): Double {
    if (before.kind == LoadKind.BODYWEIGHT && after.kind != LoadKind.BODYWEIGHT) return 0.75
    if (before.kind != LoadKind.BODYWEIGHT && after.kind == LoadKind.BODYWEIGHT) return -0.75
    val oldBand = before.band
    val newBand = after.band
    if (oldBand != null && newBand != null) return ((newBand.ordinal - oldBand.ordinal) * 0.5).coerceIn(-1.5, 1.5)
    val old = before.grams ?: return 0.0
    val new = after.grams ?: return 0.0
    if (old <= 0 || new <= 0 || before.kind != after.kind) return 0.0
    return (ln(new.toDouble() / old) / ln(2.0) * 0.75).coerceIn(-1.5, 1.5)
}
internal fun Profile.rememberLoad(exerciseId: String, before: Load, chosen: Load): Profile = copy(
    preferredLoads = preferredLoads + ("exercise:$exerciseId" to chosen) + (chosen.preferenceKey() to chosen),
    trainingScore = (trainingTarget() + loadChangeDifficulty(before, chosen)).coerceIn(0.0, 10.0),
    tweak = 0,
)
internal fun Prescription.withPreferredLoad(profile: Profile): Prescription {
    val preferred = profile.preferredLoads["exercise:${exercise.id}"]
        ?: profile.preferredLoads[load.preferenceKey()]?.takeUnless { load.machine == Machine.HOME_GYM }
        ?: return this
    if (preferred !in loadOptions) return this
    if (preferred == load) return this
    return copy(load = preferred,
        loadDifficultyAdjustment = (loadDifficultyAdjustment + loadChangeDifficulty(load, preferred)).coerceIn(-3.0, 3.0))
}
