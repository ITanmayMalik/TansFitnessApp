package com.alderrhythm.app

import android.app.Application
import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.data.LocalFitnessRepository
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.ExerciseDifficultyCatalog
import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.ui.preloadVideoDemoCatalog
import com.alderrhythm.app.ui.warmMapAssets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AlderRhythmApplication : Application() {
    val engine by lazy { AlderPlanEngine() }
    val repository by lazy { LocalFitnessRepository(this, engine) }
    internal val gpsRecording by lazy { GpsRecording(this) }
    val restTimer by lazy { RestTimerService.controls(this) }
    internal val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal val steps by lazy {
        StepCounter(this, backgroundScope) { day, count ->
            if (repository.state.first().profile != null) repository.addSteps(day.toString(), count)
        }
    }

    override fun onCreate() {
        super.onCreate()
        AppLanguage.load(this)
        // Pre-warm catalogs and local map assets off the main thread for instant tab switching.
        backgroundScope.launch {
            // The first screen needs these two; the reference library is only for Workouts.
            runCatching { CoachCatalog.find("") }
            runCatching { ExerciseDifficultyCatalog.find("") }
            runCatching { ReferenceCatalog.loadCached(this@AlderRhythmApplication) }
        }
        backgroundScope.launch { runCatching { preloadVideoDemoCatalog(this@AlderRhythmApplication) } }
    }

    /**
     * Loads the browser engine off the main thread; the map and demo player both need it.
     * Called once the first screen is up, because on a mid-range phone it competes with drawing that screen.
     */
    internal fun warmBrowser() {
        backgroundScope.launch { runCatching { android.webkit.WebSettings.getDefaultUserAgent(this@AlderRhythmApplication) } }
        backgroundScope.launch { runCatching { warmMapAssets(this@AlderRhythmApplication) } }
    }
}
