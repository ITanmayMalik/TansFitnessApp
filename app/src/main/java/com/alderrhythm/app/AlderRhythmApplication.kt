package com.alderrhythm.app

import android.app.Application
import com.alderrhythm.app.data.LocalFitnessRepository
import com.alderrhythm.app.engine.AlderPlanEngine

class AlderRhythmApplication : Application() {
    val engine by lazy { AlderPlanEngine() }
    val repository by lazy { LocalFitnessRepository(this, engine) }
    internal val gpsRecording by lazy { GpsRecording(this) }
    val restTimer by lazy { RestTimerService.controls(this) }
}
