package com.alderrhythm.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.alderrhythm.app.i18n.AppLanguage
import com.alderrhythm.app.ui.AlderRhythmApp

internal const val ACTION_OPEN_GPS = "com.alderrhythm.app.OPEN_GPS"

class MainActivity : ComponentActivity() {
    private val openGps = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleGpsIntent(intent)
    }

    private fun handleGpsIntent(intent: Intent) {
        if (intent.action == ACTION_OPEN_GPS) {
            openGps.value = true
            intent.action = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Again here, because the phone's language can change while the app is open.
        AppLanguage.load(this)
        handleGpsIntent(intent)
        val app = application as AlderRhythmApplication
        setContent {
            AlderRhythmApp(app.repository, app.engine, app.restTimer, openGps.value) { openGps.value = false }
        }
    }
}
