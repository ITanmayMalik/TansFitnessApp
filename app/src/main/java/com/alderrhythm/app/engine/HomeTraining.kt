package com.alderrhythm.app.engine

internal object HomeTraining {
    private val gymOnlyIds = setOf("leg-press", "machine-press", "machine-row")

    private val retiredDrills = setOf(
        "warmup-rolls", "seated-knee", "seated-heel", "scapular-set", "seated-balance",
        "ankle-mobility", "hand-mobility", "breath", "seated-march",
    )

    fun canPlan(exerciseId: String): Boolean = supports(exerciseId) && exerciseId !in retiredDrills

    fun supports(exerciseId: String): Boolean = exerciseId !in gymOnlyIds
}
