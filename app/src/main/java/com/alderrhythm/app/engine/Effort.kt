package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

/** Turns a 0..10 difficulty rating into the 1..5 effort scale shown per exercise. */
internal fun effortLevel(rating: Double): Int = when {
    rating < 2.0 -> 1 // stretches and mobility
    rating < 3.5 -> 2
    rating < 5.0 -> 3
    rating < 6.5 -> 4
    else -> 5 // heavy compound loads
}

internal fun Profile.effortFor(rx: Prescription): Int = effortLevel(exerciseDifficulty(rx))
