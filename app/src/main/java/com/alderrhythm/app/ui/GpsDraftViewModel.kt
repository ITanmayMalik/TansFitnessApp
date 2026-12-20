package com.alderrhythm.app.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import com.alderrhythm.app.domain.GpsActivityKind
import com.alderrhythm.app.domain.GpsPoint

/** Keeps the route and its recording state together across screen recreation. */
internal class GpsDraftViewModel : ViewModel() {
    val kind = mutableStateOf(GpsActivityKind.BIKE)
    val recording = mutableStateOf(false)
    val startedAtMs = mutableLongStateOf(0L)
    val elapsedSec = mutableIntStateOf(0)
    val points = mutableStateOf<List<GpsPoint>>(emptyList())
    val simStep = mutableIntStateOf(0)
    val simulated = mutableStateOf(false)
}
