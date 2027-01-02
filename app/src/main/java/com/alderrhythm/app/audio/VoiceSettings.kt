package com.alderrhythm.app.audio

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Whether the workout is read aloud. On until the user turns it off. */
internal object VoiceSettings {
    private const val PREFERENCES = "voice_coach"
    private const val KEY = "enabled"
    private var saved by mutableStateOf<Boolean?>(null)

    fun isEnabled(context: Context): Boolean =
        saved ?: preferences(context).getBoolean(KEY, true).also { saved = it }

    fun setEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY, enabled).apply()
        saved = enabled
    }

    private const val REPS_KEY = "count_reps"
    private var savedReps by mutableStateOf<Boolean?>(null)

    /** Whether reps are counted aloud while the voice is on. On until the user turns it off. */
    fun isRepCountOn(context: Context): Boolean =
        savedReps ?: preferences(context).getBoolean(REPS_KEY, true).also { savedReps = it }

    fun setRepCount(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(REPS_KEY, enabled).apply()
        savedReps = enabled
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
