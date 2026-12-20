package com.alderrhythm.app

import kotlinx.coroutines.flow.StateFlow

interface RestTimer {
    val deadlineElapsedMs: StateFlow<Long?>

    fun start(seconds: Int)

    fun cancel()
}
