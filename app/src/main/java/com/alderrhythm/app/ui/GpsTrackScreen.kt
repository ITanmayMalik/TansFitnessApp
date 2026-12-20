package com.alderrhythm.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.alderrhythm.app.AlderRhythmApplication
import com.alderrhythm.app.GpsStatus
import com.alderrhythm.app.R
import com.alderrhythm.app.hasPreciseLocation
import com.alderrhythm.app.domain.*
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos

@Composable
internal fun GpsTrackScreen(
    state: FitnessState,
    onSaveSession: (GpsSession, () -> Unit) -> Unit,
    onSaveMapboxToken: (String) -> Unit,
    busy: Boolean = false,
) {
    val context = LocalContext.current
    val buildToken = remember(context) { context.getString(R.string.mapbox_public_token).trim() }
    val effectiveToken = state.mapboxToken.ifBlank { buildToken }.trim()

    val tracker = (context.applicationContext as AlderRhythmApplication).gpsRecording
    val draft by tracker.state.collectAsState()
    val kind = draft.kind
    val points = draft.points
    val recording = draft.active
    var showKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showBasemap by rememberSaveable { mutableStateOf(true) }
    val hasMapToken = effectiveToken.matches(Regex("pk[.][A-Za-z0-9._-]+"))
    val showMap = showBasemap && hasMapToken
    var keyDraft by rememberSaveable(state.mapboxToken) { mutableStateOf(state.mapboxToken) }
    val statusText = when (draft.status) {
        GpsStatus.READY -> "Ready to track your ride or walk"
        GpsStatus.STARTING -> "Starting GPS…"
        GpsStatus.SEARCHING -> "Looking for a GPS signal. Move outdoors for a clearer signal."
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
    ) { tracker.start() }

    if (showKeyDialog) {
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            title = { Text("Mapbox Faded public key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste your Mapbox public token (pk.…) to load your original Faded style:\n$MAPBOX_FADED_STYLE_URI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = { Text("pk.… token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveMapboxToken(keyDraft.trim())
                        showKeyDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showKeyDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        // Upper Map Viewport (Pump House Map/Map style + Mapbox Faded)
        Box(
            Modifier
                .fillMaxWidth()
                .height(310.dp)
                .then(
                    if (showMap) Modifier
                    else Modifier.clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
                ),
        ) {
            if (showMap) {
                MapboxFadedWebView(
                    token = effectiveToken,
                    points = points,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                OfflineFadedRouteMap(
                    points = points,
                    modifier = Modifier.fillMaxSize(),
                )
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasMapToken) {
                    FilledTonalButton(
                        onClick = { showBasemap = !showBasemap },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(if (showMap) "Route only" else "Show map") }
                }
                OutlinedButton(
                    onClick = { keyDraft = state.mapboxToken; showKeyDialog = true },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(if (hasMapToken) "Edit key" else "Mapbox key") }
            }
            // Activity Selector Pills
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GpsActivityKind.entries.forEach { option ->
                    FilterChip(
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
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    } else "—"
                    Text(if (kind == GpsActivityKind.BIKE) "Speed: $paceSpeed" else "Pace: $paceSpeed", style = MaterialTheme.typography.labelLarge)
                    Button(
                        onClick = {
                            if (recording) {
                                tracker.pause()
                            } else if (hasPreciseLocation(context)) {
                                tracker.start()
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                                )
                            }
                        },
                        enabled = !busy && draft.status != GpsStatus.STARTING,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(
                            when {
                                recording -> "Pause"
                                draft.startedAtMs > 0 -> "Resume GPS"
                                else -> "Start GPS"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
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

@Composable
internal fun OfflineFadedRouteMap(
    points: List<GpsPoint>,
    modifier: Modifier = Modifier,
    mini: Boolean = false,
) {
    val dark = LocalIsDark.current
    val bg = if (dark) Color(0xFF1A1A27) else Color(0xFFF3F4F8)
    val grid = if (dark) Color(0xFF2B2A3E) else Color.White
    val routeColor = PumpCoral
    val pinOuter = if (dark) Color.White else PumpInk

    Canvas(modifier.background(bg)) {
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
        drawPath(path, routeColor, style = Stroke(if (mini) 4.5f else 9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val head = pathPoints.last()
        drawCircle(pinOuter, radius = if (mini) 6f else 13f, center = head)
        drawCircle(routeColor, radius = if (mini) 3f else 6f, center = head)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MapboxFadedWebView(
    token: String,
    points: List<GpsPoint>,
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
            mapboxgl.accessToken = '$token';
            const statusEl = document.getElementById('status');
            function showStatus(t) { statusEl.style.display = t ? 'block' : 'none'; statusEl.textContent = t; }
            window.onerror = function(m) { showStatus('Map script: ' + m); };
            const mapEl = document.getElementById('map');
            function fit() { mapEl.style.width = window.innerWidth + 'px'; mapEl.style.height = window.innerHeight + 'px'; }
            fit();
            let pending = [];
            let fellBack = false;
            let marker;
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
              center: [-87.6233, 41.8827],
              zoom: 13,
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
              say('Map: ' + ((e && e.error && e.error.message) || 'could not load'));
              if (fellBack || map.isStyleLoaded()) return;
              fellBack = true;
              map.setStyle('mapbox://styles/mapbox/streets-v12');
            });
            window.addEventListener('resize', () => { fit(); map.resize(); });
            window.updateRoute = function(coords) {
              pending = coords;
              const src = map.getSource('route');
              if (src) src.setData(routeData(coords));
              if (coords.length > 0) {
                const [lon, lat] = coords[coords.length - 1];
                if (!marker) marker = new mapboxgl.Marker({ color: '#FF6079' });
                marker.setLngLat([lon, lat]).addTo(map);
                if (coords.length === 1) map.jumpTo({ center: [lon, lat], zoom: 15 });
                else map.easeTo({ center: [lon, lat], duration: 500 });
              } else if (marker) {
                marker.remove();
                marker = null;
              }
            };
          </script>
        </body>
        </html>
        """.trimIndent()
    }
    val route by rememberUpdatedState(coordsJson)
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
                            android.util.Log.d("AlderMap", m.message())
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) {
                            view.evaluateJavascript("if (window.updateRoute) window.updateRoute($route);", null)
                        }
                    }
                    loadDataWithBaseURL("https://api.mapbox.com", html, "text/html", "UTF-8", null)
                }
            },
            onRelease = { it.destroy() },
            update = { webView ->
                webView.evaluateJavascript("if (window.updateRoute) window.updateRoute($coordsJson);", null)
            },
        )
    }
}
