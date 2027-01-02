package com.alderrhythm.app.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import android.Manifest
import android.content.Context
import android.location.LocationManager
import android.location.LocationListener
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alderrhythm.app.AlderRhythmApplication
import com.alderrhythm.app.GpsMotionFilter
import com.alderrhythm.app.GpsStatus
import com.alderrhythm.app.R
import com.alderrhythm.app.bestLastKnownLocation
import com.alderrhythm.app.hasAnyLocation
import com.alderrhythm.app.hasPreciseLocation
import com.alderrhythm.app.liveProviders
import com.alderrhythm.app.requestFastUpdates
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.i18n.tr
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GpsTrackScreen(
    onSaveSession: (GpsSession, () -> Unit) -> Unit,
    busy: Boolean = false,
) {
    val context = LocalContext.current
    val buildToken = remember(context) { context.getString(R.string.mapbox_public_token).trim() }

    val tracker = (context.applicationContext as AlderRhythmApplication).gpsRecording
    val draft by tracker.state.collectAsState()
    val kind = draft.kind
    val points = draft.points
    val recording = draft.active
    var hasLocationPermission by remember { mutableStateOf(hasAnyLocation(context)) }
    var previewRequested by rememberSaveable { mutableStateOf(hasLocationPermission) }
    var locatingOnly by rememberSaveable { mutableStateOf(false) }
    var preview by remember {
        mutableStateOf(
            if (hasLocationPermission) {
                runCatching {
                    (context.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
                        .bestLastKnownLocation()
                        ?.let { GpsPoint(it.latitude, it.longitude, it.time) }
                }.getOrNull()
            } else null,
        )
    }
    var previewAccuracy by remember {
        mutableStateOf(
            if (hasLocationPermission) {
                runCatching {
                    (context.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
                        .bestLastKnownLocation()
                        ?.takeIf { it.hasAccuracy() }?.accuracy
                }.getOrNull()
            } else null,
        )
    }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(recording) { if (recording) locationMessage = null }
    val livePosition = listOfNotNull(draft.livePosition, preview).maxByOrNull { it.timestampMs }
    val liveAccuracy = if (livePosition == preview) previewAccuracy else draft.accuracyMeters
    var recenterRequest by rememberSaveable { mutableIntStateOf(0) }
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    var follow by rememberSaveable { mutableStateOf(true) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val wasGranted = hasLocationPermission
                val granted = hasAnyLocation(context)
                hasLocationPermission = granted
                if (granted) {
                    previewRequested = true
                    if (!wasGranted) follow = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val hasMapToken = isMapboxToken(buildToken)
    val showMap = hasMapToken
    val statusText = when (draft.status) {
        GpsStatus.READY -> "Ready to track your ride or walk"
        GpsStatus.STARTING -> "Starting GPS…"
        GpsStatus.SEARCHING -> draft.accuracyMeters?.let {
            "Location found · ±${it.toInt()} m. Waiting for a clearer fix to measure distance."
        } ?: "Finding your location. Move outdoors for a clearer GPS signal."
        GpsStatus.RECORDING -> "Live GPS · Recording ${kind.label.lowercase()}"
        GpsStatus.PAUSED -> "Paused · Resume or log your workout"
        GpsStatus.SAVED -> "Workout logged"
        GpsStatus.PERMISSION -> "Allow precise location in app permissions to record a route."
        GpsStatus.LOCATION_OFF -> "Turn on device location, then start or resume GPS."
        GpsStatus.UNAVAILABLE -> "GPS could not start. Try again."
    }

    val distanceMeters = remember(points) { GamificationEngine.totalRouteMeters(points) }
    val elapsedSec by produceState(draft.elapsedSeconds(), draft.runningSinceMs, draft.elapsedMs) {
        value = tracker.state.value.elapsedSeconds()
        while (draft.runningSinceMs != null) {
            delay(1_000)
            value = tracker.state.value.elapsedSeconds()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        val granted = hasAnyLocation(context)
        hasLocationPermission = granted
        if (granted) {
            previewRequested = true
            follow = true
        }
        if (locatingOnly) {
            if (!granted) locationMessage = "Allow location access to find your position."
            locatingOnly = false
        } else if (hasPreciseLocation(context)) {
            tracker.start()
        }
    }

    DisposableEffect(previewRequested, recording, hasLocationPermission) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = LocationListener { fix ->
            tracker.locate(fix)?.let {
                preview = GpsPoint(it.lat, it.lon, fix.time)
                previewAccuracy = it.accuracyMeters
                locationMessage = null
            }
        }
        if ((previewRequested || hasLocationPermission) && !recording && hasLocationPermission) {
            try {
                // Immediately center using the freshest cached fix while waiting for live GPS.
                manager.bestLastKnownLocation()?.let { fix ->
                    if (preview == null || fix.time >= (preview?.timestampMs ?: 0L)) {
                        preview = GpsPoint(fix.latitude, fix.longitude, fix.time)
                        previewAccuracy = fix.accuracy.takeIf { fix.hasAccuracy() }
                        locationMessage = null
                    }
                }
                val providers = manager.liveProviders()
                if (providers.isNotEmpty()) {
                    if (preview == null) locationMessage = "Finding your location..."
                    providers.forEach { provider ->
                        manager.requestFastUpdates(provider, context, listener)
                    }
                } else locationMessage = "Turn on device location."
            } catch (_: SecurityException) { locationMessage = "Allow location access in Settings." }
        }
        onDispose { runCatching { manager.removeUpdates(listener) } }
    }

    fun toggleRecording() {
        if (recording) {
            tracker.pause()
        } else if (hasPreciseLocation(context)) {
            tracker.start()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    fun recenter() {
        if (hasPreciseLocation(context)) previewRequested = true else {
            locatingOnly = true
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        follow = true
        recenterRequest++
    }

    val gpsButtonLabel = when {
        recording -> "Pause"
        draft.startedAtMs > 0 -> "Resume"
        else -> "Start"
    }

    val canLogWorkout = !busy && draft.startedAtMs > 0 && elapsedSec > 0 && draft.status != GpsStatus.STARTING
    fun logWorkout() {
        if (!canLogWorkout) return
        if (recording) tracker.pause()
        val paused = tracker.state.value
        val session = GpsSession(
            id = UUID.randomUUID().toString(),
            kind = paused.kind,
            title = paused.customTitle.trim().takeIf { paused.kind == GpsActivityKind.CUSTOM && it.isNotBlank() } ?: paused.kind.label,
            startedAt = paused.startedAtMs,
            durationSeconds = paused.elapsedSeconds().coerceAtLeast(1),
            distanceMeters = GamificationEngine.totalRouteMeters(paused.points),
            caloriesBurned = 0,
            points = paused.points,
            savedAt = System.currentTimeMillis(),
        )
        onSaveSession(session) {
            tracker.clear(GpsStatus.SAVED)
            fullScreen = false
        }
    }

    fun openGpsSettings() {
        val intent = if (draft.status == GpsStatus.PERMISSION) {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        } else {
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        }
        context.startActivity(intent)
    }

    if (fullScreen) {
        Dialog(onDismissRequest = { fullScreen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.safeDrawingPadding()) {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionBack("Track") { fullScreen = false }
                        InfoPill(kind.label)
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        TrackingMap(points, showMap, follow, Modifier.fillMaxSize(), interactive = true, motion = tracker.motion,
                            livePosition = livePosition, accuracyMeters = liveAccuracy,
                            recenterRequest = recenterRequest,
                            onUserGesture = { follow = false })
                        FloatingRecenterButton(
                            visible = !follow || (!hasLocationPermission && livePosition == null),
                            onClick = ::recenter,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = Space.md, bottom = Space.xxl),
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Column(
                            Modifier.heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.5f)
                                .verticalScroll(rememberScrollState()).padding(Space.md),
                            verticalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            GpsStatusRow(draft.status, locationMessage ?: statusText)
                            if (draft.startedAtMs > 0L || recording) {
                                GpsMetricRow(elapsedSec, distanceMeters)
                            }
                            PrimaryButton(gpsButtonLabel, onClick = ::toggleRecording,
                                enabled = !busy && draft.status != GpsStatus.STARTING)
                            if (draft.status == GpsStatus.PERMISSION || draft.status == GpsStatus.LOCATION_OFF) {
                                GpsSettingsButton(draft.status, ::openGpsSettings)
                            }
                            if (draft.startedAtMs > 0L) {
                                FilledTonalButton(
                                    onClick = ::logWorkout,
                                    enabled = canLogWorkout,
                                    shape = MaterialTheme.shapes.small,
                                    contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = Space.xxl),
                                ) { Text("Log workout") }
                            }
                        }
                    }
                }
            }
        }
    }

    val mapPane: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            TrackingMap(
                points, showMap && !fullScreen, follow,
                Modifier.fillMaxSize(), interactive = true, motion = tracker.motion,
                livePosition = livePosition, accuracyMeters = liveAccuracy,
                recenterRequest = recenterRequest,
                onUserGesture = { follow = false },
            )
            FloatingRecenterButton(
                visible = !follow || (!hasLocationPermission && livePosition == null),
                onClick = ::recenter,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = Space.md, bottom = Space.xxl),
            )
        }
    }
    val controls: @Composable () -> Unit = {
        // Controls and status are below the map, outside the map attribution and gestures.
        Column(
            Modifier.padding(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            // Activity labels keep their natural width and wrap as whole buttons.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    listOf(GpsActivityKind.WALK, GpsActivityKind.BIKE, GpsActivityKind.CUSTOM).forEach { option ->
                        SelectionChip(
                            selected = kind == option,
                            onClick = { tracker.select(option) },
                            enabled = !recording && draft.startedAtMs == 0L,
                            label = {
                                Text(
                                    when (option) {
                                        GpsActivityKind.BIKE -> "Bike"
                                        GpsActivityKind.WALK -> "Walk"
                                        else -> "Custom"
                                    },
                                    Modifier.widthIn(min = 64.dp), textAlign = TextAlign.Center,
                                )
                            },
                            modifier = Modifier.widthIn(min = 80.dp).heightIn(min = Space.xxl),
                        )
                    }
                }
                FilledTonalIconButton(onClick = { fullScreen = true },
                    modifier = Modifier.padding(start = Space.xs).size(Space.xxl).semantics { contentDescription = tr("Full-screen map") }) {
                    RhythmIcon(RhythmSymbol.EXPAND)
                }
            }

            if (kind == GpsActivityKind.CUSTOM) OutlinedTextField(
                draft.customTitle, tracker::setCustomTitle, modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                label = { Text("What are you doing?") }, placeholder = { Text("For example, hiking") },
                enabled = !recording && draft.startedAtMs == 0L, singleLine = true,
            )

            AppCard {
                GpsStatusRow(draft.status, locationMessage ?: statusText)
                GpsMetricRow(elapsedSec, distanceMeters)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val paceSpeed = if (elapsedSec > 0 && distanceMeters > 0) {
                    if (kind == GpsActivityKind.BIKE) {
                        "%.1f km/h".format((distanceMeters / 1000.0) / (elapsedSec / 3600.0))
                    } else {
                        val minPerKm = (elapsedSec / 60.0) / (distanceMeters / 1000.0)
                        "%.1f min/km".format(minPerKm)
                    }
                } else "Waiting for movement"
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(Space.xxs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (kind == GpsActivityKind.BIKE) "Speed" else "Pace",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        paceSpeed,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
                PrimaryButton(gpsButtonLabel, onClick = ::toggleRecording,
                    enabled = !busy && draft.status != GpsStatus.STARTING)
                if (draft.status == GpsStatus.PERMISSION || draft.status == GpsStatus.LOCATION_OFF) {
                    GpsSettingsButton(draft.status, ::openGpsSettings)
                }
                if (draft.startedAtMs > 0L) {
                    FilledTonalButton(
                        onClick = ::logWorkout,
                        enabled = canLogWorkout,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
                        modifier = Modifier.fillMaxWidth().heightIn(min = Space.xxl),
                    ) { Text("Log workout") }
                }
            }
        }
    }

    if (isSideBySide()) {
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            mapPane(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { controls() }
        }
    } else {
        val mapHeight = trackMapHeightDp(LocalConfiguration.current.screenHeightDp).dp
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState()),
        ) {
            mapPane(Modifier.fillMaxWidth().height(mapHeight))
            controls()
        }
    }
}

internal fun trackMapHeightDp(screenHeightDp: Int) = (screenHeightDp * 0.44f).coerceIn(200f, 420f)

private fun isMapboxToken(token: String) = token.matches(Regex("pk[.][A-Za-z0-9._-]+"))

@Composable
private fun GpsStatusRow(status: GpsStatus, message: String) {
    val isError = status == GpsStatus.PERMISSION || status == GpsStatus.LOCATION_OFF || status == GpsStatus.UNAVAILABLE
    val isActive = status == GpsStatus.RECORDING || status == GpsStatus.SAVED
    val symbol = when {
        isError || status == GpsStatus.RECORDING -> RhythmSymbol.PIN
        status == GpsStatus.SAVED -> RhythmSymbol.CHECK
        status == GpsStatus.PAUSED -> RhythmSymbol.CLOCK
        else -> RhythmSymbol.CENTER
    }
    val tint = when {
        isError -> MaterialTheme.colorScheme.error
        isActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RhythmIcon(symbol, Modifier.size(Space.md), tint = tint)
        Text(message, style = MaterialTheme.typography.bodySmall, color = tint, modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GpsMetricRow(elapsedSec: Int, distanceMeters: Double) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
        maxItemsInEachRow = if (LocalConfiguration.current.fontScale > 1.3f) 1 else 2,
    ) {
        StatTile(
            value = formatClock(elapsedSec),
            label = "Elapsed time",
            modifier = Modifier.weight(1f).widthIn(min = 128.dp),
        )
        StatTile(
            value = "%.2f km".format(distanceMeters / 1000.0),
            label = "Distance",
            modifier = Modifier.weight(1f).widthIn(min = 128.dp),
        )
    }
}

@Composable
private fun GpsSettingsButton(status: GpsStatus, onOpenSettings: () -> Unit) {
    OutlinedButton(
        onClick = onOpenSettings,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
        modifier = Modifier.fillMaxWidth().heightIn(min = Space.xxl),
    ) { Text(if (status == GpsStatus.PERMISSION) "App settings" else "Location settings") }
}

@Composable
private fun FloatingRecenterButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.88f),
        exit = fadeOut() + scaleOut(targetScale = 0.88f),
        modifier = modifier,
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            shadowElevation = Space.xxs,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.heightIn(min = Space.xxl).semantics { contentDescription = tr("Recenter map") },
        ) {
            Row(
                Modifier.padding(horizontal = Space.md, vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                RhythmIcon(RhythmSymbol.CENTER, Modifier.size(Space.lg), tint = MaterialTheme.colorScheme.primary)
                Text(
                    "Recenter",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
internal fun TrackingMap(
    points: List<GpsPoint>,
    showBasemap: Boolean,
    follow: Boolean,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    livePosition: GpsPoint? = null,
    accuracyMeters: Float? = null,
    motion: GpsMotionFilter? = null,
    recenterRequest: Int = 0,
    onUserGesture: () -> Unit = {},
) {
    val context = LocalContext.current
    val token = remember(context) { context.getString(R.string.mapbox_public_token).trim() }
    if (showBasemap && isMapboxToken(token)) {
        OliveBranchMap(token = token, points = points, follow = follow, modifier = modifier,
            livePosition = livePosition, accuracyMeters = accuracyMeters, motion = motion,
            recenterRequest = recenterRequest, onUserGesture = onUserGesture)
    } else {
        OfflineFadedRouteMap(points.ifEmpty { listOfNotNull(livePosition) }, modifier, interactive = interactive, follow = follow)
    }
}

@Composable
internal fun OfflineFadedRouteMap(
    points: List<GpsPoint>,
    modifier: Modifier = Modifier,
    mini: Boolean = false,
    interactive: Boolean = false,
    follow: Boolean = false,
) {
    val bg = MaterialTheme.colorScheme.surfaceContainer
    val grid = MaterialTheme.colorScheme.surfaceContainerHighest
    val routeColor = MaterialTheme.colorScheme.primary
    val pinOuter = MaterialTheme.colorScheme.onSurface

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { _, scaleChange, movement, _ ->
        zoom = (zoom * scaleChange).coerceIn(1f, 12f)
        pan = if (zoom == 1f) Offset.Zero else pan + movement
    }
    val canvasModifier = modifier.background(bg).clipToBounds()
        .semantics { contentDescription = tr("Route map") }
        .then(if (interactive && !follow) Modifier.transformable(transform) else Modifier)
    Canvas(canvasModifier) {
        val w = size.width
        val h = size.height
        for (i in 1..4) {
            val y = h * i / 5
            val x = w * i / 5
            drawLine(grid, Offset(0f, y), Offset(w, y))
            drawLine(grid, Offset(x, 0f), Offset(x, h))
        }

        if (points.isEmpty()) return@Canvas
        val minLat = points.minOf { it.lat }
        val minLon = points.minOf { it.lon }
        val latSpan = points.maxOf { it.lat } - minLat
        val lonSpan = points.maxOf { it.lon } - minLon
        val lonScale = cos((minLat + latSpan / 2) * PI / 180)
        val scale = minOf(w * 0.74 / (lonSpan * lonScale).coerceAtLeast(1e-6), h * 0.74 / latSpan.coerceAtLeast(1e-6))
        val pathPoints = points.map { point ->
            Offset(
                w / 2 + ((point.lon - minLon - lonSpan / 2) * lonScale * scale).toFloat(),
                h / 2 - ((point.lat - minLat - latSpan / 2) * scale).toFloat(),
            )
        }
        val path = Path().apply {
            pathPoints.forEachIndexed { i, pt ->
                if (i == 0 || points[i].startsSegment) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
            }
        }
        val zoomFactor = if (follow) 1f else zoom
        withTransform({
            translate(if (follow) 0f else pan.x, if (follow) 0f else pan.y)
            scale(zoomFactor, zoomFactor)
        }) {
            drawPath(path, routeColor, style = Stroke((if (mini) 4.5f else 9f) / zoomFactor, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val head = pathPoints.last()
            drawCircle(pinOuter, radius = (if (mini) 6f else 13f) / zoomFactor, center = head)
            drawCircle(routeColor, radius = (if (mini) 3f else 6f) / zoomFactor, center = head)
        }
    }
}
