package com.alderrhythm.app.engine

internal object HomeTraining {
    private val gymOnlyIds = setOf("leg-press", "machine-press", "machine-row")

    fun supports(exerciseId: String): Boolean = exerciseId !in gymOnlyIds
}
