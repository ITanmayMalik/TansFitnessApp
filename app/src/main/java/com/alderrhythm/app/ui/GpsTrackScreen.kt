package com.alderrhythm.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.location.LocationListener
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alderrhythm.app.AlderRhythmApplication
import com.alderrhythm.app.GpsStatus
import com.alderrhythm.app.R
import com.alderrhythm.app.hasPreciseLocation
import com.alderrhythm.app.liveProviders
import com.alderrhythm.app.domain.*
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GpsTrackScreen(
    state: FitnessState,
    onSaveSession: (GpsSession, () -> Unit) -> Unit,
    onOpenRoute: (GpsSession) -> Unit,
    busy: Boolean = false,
) {
    val context = LocalContext.current
    val buildToken = remember(context) { context.getString(R.string.mapbox_public_token).trim() }

    val tracker = (context.applicationContext as AlderRhythmApplication).gpsRecording
    val draft by tracker.state.collectAsState()
    val kind = draft.kind
    val points = draft.points
    val recording = draft.active
    var previewRequested by rememberSaveable { mutableStateOf(false) }
    var locatingOnly by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<GpsPoint?>(null) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(recording) { if (recording) locationMessage = null }
    val mapPoints = if (points.isEmpty()) listOfNotNull(draft.livePosition ?: preview) else points
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var showBasemap by rememberSaveable { mutableStateOf(true) }
    val hasMapToken = isMapboxToken(buildToken)
    val showMap = showBasemap && hasMapToken
    val statusText = when (draft.status) {
        GpsStatus.READY -> "Ready to track your ride or walk"
        GpsStatus.STARTING -> "Starting GPS…"
        GpsStatus.SEARCHING -> draft.accuracyMeters?.let {
            "Location found · ±${it.toInt()} m. Waiting for a clearer fix to measure distance."
        } ?: "Finding your location. Move outdoors for a clearer GPS signal."
        GpsStatus.RECORDING -> "Live GPS · Recording ${kind.label.lowercase()}"
        GpsStatus.PAUSED -> "Paused · Resume or save your route"
        GpsStatus.SAVED -> "Route saved"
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
        if (locatingOnly) {
            previewRequested = hasPreciseLocation(context)
            if (!previewRequested) locationMessage = "Allow precise location to find your position."
            locatingOnly = false
        } else tracker.start()
    }

    DisposableEffect(previewRequested, recording) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = LocationListener { fix ->
            preview = GpsPoint(fix.latitude, fix.longitude, fix.time)
            locationMessage = null
        }
        if (previewRequested && !recording && hasPreciseLocation(context)) {
            try {
                val providers = manager.liveProviders()
                if (providers.isNotEmpty()) {
                    locationMessage = "Finding your location…"
                    providers.forEach { provider ->
                        manager.getLastKnownLocation(provider)?.let { fix ->
                            if (android.os.SystemClock.elapsedRealtime() - fix.elapsedRealtimeNanos / 1_000_000 in 0..60_000) {
                                preview = GpsPoint(fix.latitude, fix.longitude, fix.time)
                                locationMessage = null
                            }
                        }
                        manager.requestLocationUpdates(provider, 2000L, 0f, listener)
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

    val gpsButtonLabel = when {
        recording -> "Pause"
        draft.startedAtMs > 0 -> "Resume GPS"
        else -> "Start GPS"
    }

    if (fullScreen) {
        Dialog(onDismissRequest = { fullScreen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize()) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionBack("Track") { fullScreen = false }
                        if (points.isNotEmpty() || recording) SelectionChip(
                            selected = follow,
                            onClick = { follow = !follow },
                            label = { Text("Follow") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                    TrackingMap(mapPoints, showMap, follow, Modifier.weight(1f).fillMaxWidth(), interactive = true)
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(statusText, style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = ::toggleRecording, enabled = !busy && draft.status != GpsStatus.STARTING,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(gpsButtonLabel) }
                    }
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        Box(Modifier.fillMaxWidth().height(310.dp)) {
            TrackingMap(
                mapPoints, showMap && !fullScreen, follow, Modifier.fillMaxSize(), interactive = true,
            )
            Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 48.dp, bottom = 32.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            ) {
                Text(locationMessage ?: if (mapPoints.isEmpty()) statusText else
                    if (recording) statusText else "Your current position",
                    Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
            }
            // Top-left style badge
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
            ) {
                Text(
                    if (showMap) "Mapbox · Faded (live)" else "Offline route",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        // Controls & Metrics Card (Pump House bottom overlay sheet style)
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    if (hasPreciseLocation(context)) previewRequested = true
                    else {
                        locatingOnly = true
                        permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                    follow = true
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Locate me") }

                FilledTonalButton(onClick = { fullScreen = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Full-screen map")
                }
                if (hasMapToken) SelectionChip(
                    selected = !showMap, onClick = { showBasemap = !showBasemap },
                    label = { Text("Route only") }, modifier = Modifier.heightIn(min = 48.dp),
                )
                if (recording || points.isNotEmpty()) SelectionChip(
                    selected = follow, onClick = { follow = !follow }, label = { Text("Follow") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            // Activity Selector Pills
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GpsActivityKind.entries.forEach { option ->
                    SelectionChip(
                        selected = kind == option,
                        onClick = { tracker.select(option) },
                        enabled = !recording && draft.startedAtMs == 0L,
                        label = {
                            Text(
                                when (option) {
                                    GpsActivityKind.BIKE -> "Bike"
                                    GpsActivityKind.WALK -> "Walk"
                                    GpsActivityKind.INTERVAL_WALK -> "Intervals"
                                },
                            )
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shadowElevation = 2.dp,
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(locationMessage ?: statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Elapsed time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatClock(elapsedSec), style = MaterialTheme.typography.headlineMedium)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Distance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("%.2f km".format(distanceMeters / 1000.0), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val paceSpeed = if (elapsedSec > 0 && distanceMeters > 0) {
                        if (kind == GpsActivityKind.BIKE) {
                            "%.1f km/h".format((distanceMeters / 1000.0) / (elapsedSec / 3600.0))
                        } else {
                            val minPerKm = (elapsedSec / 60.0) / (distanceMeters / 1000.0)
                            "%.1f min/km".format(minPerKm)
                        }
                    } else "Waiting for movement"
                    Text(if (kind == GpsActivityKind.BIKE) "Speed: $paceSpeed" else "Pace: $paceSpeed", style = MaterialTheme.typography.labelLarge)
                    Button(
                        onClick = ::toggleRecording,
                        enabled = !busy && draft.status != GpsStatus.STARTING,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) { Text(gpsButtonLabel, fontWeight = FontWeight.Bold) }
                    if (draft.status == GpsStatus.PERMISSION || draft.status == GpsStatus.LOCATION_OFF) {
                        OutlinedButton(
                            onClick = {
                                val intent = if (draft.status == GpsStatus.PERMISSION) {
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                } else {
                                    Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                }
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(if (draft.status == GpsStatus.PERMISSION) "App settings" else "Location settings") }
                    }
                    if (draft.startedAtMs > 0L) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { tracker.clear() },
                                enabled = !busy,
                                modifier = Modifier.weight(0.9f).heightIn(min = 48.dp),
                            ) { Text("Clear") }
                            Button(
                                onClick = {
                                    tracker.pause()
                                    val paused = tracker.state.value
                                    val session = GpsSession(
                                        id = UUID.randomUUID().toString(),
                                        kind = paused.kind,
                                        title = paused.kind.label,
                                        startedAt = paused.startedAtMs,
                                        durationSeconds = paused.elapsedSeconds().coerceAtLeast(1),
                                        distanceMeters = GamificationEngine.totalRouteMeters(paused.points),
                                        caloriesBurned = 0,
                                        points = paused.points,
                                        savedAt = System.currentTimeMillis(),
                                    )
                                    onSaveSession(session) { tracker.clear(GpsStatus.SAVED) }
                                },
                                enabled = !busy && points.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.weight(1.3f).heightIn(min = 48.dp),
                            ) { Text("Save route", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            // Recent GPS Sessions
            if (state.gpsSessions.isNotEmpty()) {
                Text("Recent GPS routes", style = MaterialTheme.typography.titleLarge)
                state.gpsSessions.take(5).forEach { route ->
                    Surface(
                        onClick = { onOpenRoute(route) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shadowElevation = 1.dp,
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OfflineFadedRouteMap(
                                points = route.points,
                                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)),
                                mini = true,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(route.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${"%.2f".format(route.distanceMeters / 1000.0)} km · ${formatClock(route.durationSeconds)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

private fun isMapboxToken(token: String) = token.matches(Regex("pk[.][A-Za-z0-9._-]+"))

@Composable
internal fun TrackingMap(
    points: List<GpsPoint>,
    showBasemap: Boolean,
    follow: Boolean,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
) {
    val context = LocalContext.current
    val token = remember(context) { context.getString(R.string.mapbox_public_token).trim() }
    if (showBasemap && isMapboxToken(token)) {
        MapboxFadedWebView(token = token, points = points, follow = follow, modifier = modifier)
    } else {
        OfflineFadedRouteMap(points, modifier, interactive = interactive, follow = follow)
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
    val dark = LocalIsDark.current
    val bg = if (dark) Color(0xFF1A1A27) else Color(0xFFF3F4F8)
    val grid = if (dark) Color(0xFF2B2A3E) else Color.White
    val routeColor = PumpCoral
    val pinOuter = if (dark) Color.White else PumpInk

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { _, scaleChange, movement, _ ->
        zoom = (zoom * scaleChange).coerceIn(1f, 12f)
        pan = if (zoom == 1f) Offset.Zero else pan + movement
    }
    val canvasModifier = modifier.background(bg).clip(RoundedCornerShape(0.dp))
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MapboxFadedWebView(
    token: String,
    points: List<GpsPoint>,
    follow: Boolean,
    modifier: Modifier = Modifier,
) {
    val coordsJson = remember(points) {
        points.joinToString(",", prefix = "[", postfix = "]") { "[${it.lon},${it.lat},${it.startsSegment}]" }
    }
    val html = remember(token) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="initial-scale=1,maximum-scale=1,user-scalable=no" />
          <script src="https://api.mapbox.com/mapbox-gl-js/v3.29.0/mapbox-gl.js"></script>
          <link href="https://api.mapbox.com/mapbox-gl-js/v3.29.0/mapbox-gl.css" rel="stylesheet" />
          <style>html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;}#map{position:absolute;top:0;left:0;right:0;bottom:0;}</style>
        </head>
        <body>
          <div id="map"></div><div id="status" style="position:absolute;left:8px;bottom:8px;right:8px;font:12px sans-serif;color:#7a1030;background:rgba(255,255,255,.9);padding:4px 8px;border-radius:8px;display:none"></div>
          <script>
            const statusEl = document.getElementById('status');
            function showStatus(t) { statusEl.style.display = t ? 'block' : 'none'; statusEl.textContent = t; }
            window.onerror = function() { showStatus('Map unavailable. Switch to Route only.'); };
            mapboxgl.accessToken = '$token';
            const mapEl = document.getElementById('map');
            function fit() { mapEl.style.width = window.innerWidth + 'px'; mapEl.style.height = window.innerHeight + 'px'; }
            fit();
            let pending = [];
            let fellBack = false;
            let marker;
            let didFit = false;
            let wasFollowing = false;
            function routeData(coords) {
              const segments = [];
              coords.forEach(([lon, lat, startsSegment]) => {
                if (!segments.length || startsSegment) segments.push([]);
                segments[segments.length - 1].push([lon, lat]);
              });
              return { type: 'Feature', geometry: { type: 'MultiLineString', coordinates: segments.filter(line => line.length > 1) } };
            }
            const map = new mapboxgl.Map({
              container: 'map',
              style: '$MAPBOX_FADED_STYLE_URI',
              center: [0, 20],
              zoom: 1,
              pitch: 0
            });
            function addRoute() {
              if (map.getSource('route')) return;
              map.addSource('route', {
                type: 'geojson',
                data: routeData(pending)
              });
              map.addLayer({
                id: 'route-line',
                type: 'line',
                source: 'route',
                layout: { 'line-join': 'round', 'line-cap': 'round' },
                paint: { 'line-color': '#FF6079', 'line-width': 6 }
              });
            }
            map.on('style.load', addRoute);
            const say = showStatus;
            map.on('idle', () => { say(''); const c = map.getCanvas(); console.log('idle canvas ' + c.width + 'x' + c.height + ' inner ' + window.innerWidth + 'x' + window.innerHeight + ' el ' + document.getElementById('map').clientWidth + 'x' + document.getElementById('map').clientHeight + ' cls ' + document.getElementById('map').className + ' layers ' + map.getStyle().layers.length + ' zoom ' + map.getZoom()); });
            map.on('error', (e) => {
              say('Map unavailable. Switch to Route only.');
              if (fellBack || map.isStyleLoaded()) return;
              fellBack = true;
              map.setStyle('mapbox://styles/mapbox/streets-v12');
            });
            window.addEventListener('resize', () => { fit(); map.resize(); });
            window.updateRoute = function(coords, follow) {
              const last = coords[coords.length - 1];
              const previous = pending[pending.length - 1];
              const changed = pending.length !== coords.length || (last && (!previous || last[0] !== previous[0] || last[1] !== previous[1]));
              pending = coords;
              const src = map.getSource('route');
              if (src) src.setData(routeData(coords));
              if (coords.length > 0) {
                const [lon, lat] = coords[coords.length - 1];
                if (!marker) marker = new mapboxgl.Marker({ color: '#FF6079' });
                marker.setLngLat([lon, lat]).addTo(map);
                if (!didFit && !follow && coords.length > 1) {
                  const bounds = new mapboxgl.LngLatBounds();
                  coords.forEach(([x,y]) => bounds.extend([x,y]));
                  map.fitBounds(bounds, { padding: 42, maxZoom: 16, duration: 0 });
                } else if (!didFit || (follow && !wasFollowing)) {
                  map.jumpTo({ center: [lon, lat], zoom: 16 });
                } else if (follow && changed) {
                  map.easeTo({ center: [lon, lat], duration: 500 });
                }
                didFit = true;
              } else if (marker) {
                marker.remove();
                marker = null;
                didFit = false;
              }
              wasFollowing = follow;
            };
          </script>
        </body>
        </html>
        """.trimIndent()
    }
    val route by rememberUpdatedState(coordsJson)
    val following by rememberUpdatedState(follow)
    key(html) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    setBackgroundColor(android.graphics.Color.WHITE)
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                            android.util.Log.d("AlderMap", m.message().replace(token, "[public map key]"))
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) {
                            view.evaluateJavascript("if (window.updateRoute) window.updateRoute($route, $following);", null)
                        }
                    }
                    loadDataWithBaseURL("https://api.mapbox.com", html, "text/html", "UTF-8", null)
                }
            },
            onRelease = { it.destroy() },
            update = { webView ->
                webView.evaluateJavascript("if (window.updateRoute) window.updateRoute($coordsJson, $follow);", null)
            },
        )
    }
}
