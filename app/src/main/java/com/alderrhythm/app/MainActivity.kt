package com.alderrhythm.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.alderrhythm.app.ui.AlderRhythmApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AlderRhythmApplication
        setContent {
            AlderRhythmApp(app.repository, app.engine, app.restTimer)
        }
    }
}
