package com.alderrhythm.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.time.LocalDate

private const val PREFS = "step_counter"
private const val LAST_TOTAL = "last_total"
private const val SAVE_EVERY_MS = 3_000L

/** Steps since [last]. The first reading only sets the start; a lower total means the phone restarted counting. */
internal fun newSteps(last: Float?, total: Float): Int = when {
    last == null -> 0
    total >= last -> (total - last).toInt()
    else -> total.toInt()
}

/**
 * Counts steps with the phone's own step sensor. The sensor reports a running total since boot, so
 * the last total is remembered on the device and only the new steps are added; steps taken while
 * the app was closed are added the next time it opens. Nothing leaves the phone.
 */
@Composable
internal fun StepCounterEffect(onAddSteps: (String, Int) -> Unit) {
    val context = LocalContext.current
    val add by rememberUpdatedState(onAddSteps)
    var granted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            launcher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }
    DisposableEffect(context, granted) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (manager == null || sensor == null || !granted) {
            onDispose {}
        } else {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val main = Handler(Looper.getMainLooper())
            var latest: Float? = null
            // Saving rereads the app's data, so steps are saved together every few seconds rather than one by one.
            val save = object : Runnable {
                override fun run() {
                    val total = latest ?: return
                    latest = null
                    val delta = newSteps(if (prefs.contains(LAST_TOTAL)) prefs.getFloat(LAST_TOTAL, total) else null, total)
                    prefs.edit().putFloat(LAST_TOTAL, total).apply()
                    if (delta > 0) add(LocalDate.now().toString(), delta)
                }
            }
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val total = event.values.firstOrNull() ?: return
                    if (latest == null) main.postDelayed(save, SAVE_EVERY_MS)
                    latest = total
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            runCatching { manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, main) }
            onDispose {
                runCatching { manager.unregisterListener(listener) }
                // Anything unsaved is still in the sensor's running total, so the next launch adds it.
                main.removeCallbacks(save)
            }
        }
    }
}
