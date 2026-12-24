package com.alderrhythm.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.alderrhythm.app.AlderRhythmApplication

private const val PREFS = "permissions"
private const val ASKED = "asked_all"

/** Everything the app can ask for on this version of Android. */
internal fun appPermissions(sdk: Int): List<String> = buildList {
    if (sdk >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (sdk >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}

private fun missingPermissions(context: Context): List<String> = appPermissions(Build.VERSION.SDK_INT).filter {
    ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
}

internal enum class StepStatus { COUNTING, NOT_ALLOWED, NO_SENSOR }

/** What the steps card needs: whether steps are counted, and what to do when the person taps Allow. */
internal class StepAccess(val status: StepStatus, val allow: () -> Unit)

/**
 * Asks for steps, location and notifications together, one time, once a plan exists.
 * Anything declined can still be allowed later from the steps card or the map.
 */
@Composable
internal fun rememberStepAccess(ready: Boolean): StepAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val counter = remember(context) { (context.applicationContext as AlderRhythmApplication).steps }
    val prefs = remember(context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var allowed by remember { mutableStateOf(counter.isAllowed()) }
    var asked by remember { mutableStateOf(prefs.getBoolean(ASKED, false) || missingPermissions(context).isEmpty()) }

    fun refresh() {
        allowed = counter.isAllowed()
        if (ready && allowed) counter.start()
    }

    fun markAsked() {
        prefs.edit().putBoolean(ASKED, true).apply()
        asked = true
    }

    val askAll = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    val askSteps = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh()
        // Android stops showing the question after two refusals, so open the app's settings instead.
        if (!granted && activity != null && !canAskAgain(activity)) openAppSettings(activity)
    }
    // Also runs on return from the phone's settings.
    LifecycleResumeEffect(ready) {
        refresh()
        onPauseOrDispose { }
    }

    if (ready && !asked) {
        val missing = remember { missingPermissions(context) }
        AlertDialog(
            onDismissRequest = ::markAsked,
            title = { Text("Allow three things") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PermissionReason("Physical activity", "Counts your steps for you.", allowed)
                    PermissionReason("Location", "Draws your walks and rides on the map. Choose Precise.",
                        Manifest.permission.ACCESS_FINE_LOCATION !in missing)
                    PermissionReason("Notifications", "Shows the rest timer and route recording.",
                        Manifest.permission.POST_NOTIFICATIONS !in missing)
                    Text("Your data stays on this phone.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        markAsked()
                        askAll.launch(missingPermissions(context).toTypedArray())
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = ::markAsked, modifier = Modifier.heightIn(min = 48.dp)) { Text("Not now") }
            },
        )
    }

    val status = when {
        !counter.hasSensor -> StepStatus.NO_SENSOR
        allowed -> StepStatus.COUNTING
        else -> StepStatus.NOT_ALLOWED
    }
    return StepAccess(status) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) askSteps.launch(Manifest.permission.ACTIVITY_RECOGNITION)
    }
}

@Composable
private fun PermissionReason(name: String, reason: String, alreadyOn: Boolean) {
    Column {
        // Android can bring permissions over from an old phone, and then it does not ask again.
        Text(if (alreadyOn) "$name: already on" else name, style = MaterialTheme.typography.titleSmall)
        Text(reason, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun canAskAgain(activity: Activity): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
    ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACTIVITY_RECOGNITION)

private fun openAppSettings(activity: Activity) {
    runCatching {
        activity.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)),
        )
    }
}
