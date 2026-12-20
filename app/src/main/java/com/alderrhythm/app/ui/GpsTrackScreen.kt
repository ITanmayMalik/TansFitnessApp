package com.alderrhythm.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alderrhythm.app.R
import com.alderrhythm.app.domain.*
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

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

    val draft: GpsDraftViewModel = viewModel()
    var kind by draft.kind
    var recording by draft.recording
    var startedAtMs by draft.startedAtMs
    var elapsedSec by draft.elapsedSec
    var points by draft.points
    var simStep by draft.simStep
    var simulated by draft.simulated
    var showKeyDialog by rememberSaveable { mutableStateOf(false) }
    var keyDraft by rememberSaveable(state.mapboxToken) { mutableStateOf(state.mapboxToken) }
    var statusText by rememberSaveable { mutableStateOf("Ready to track your ride or walk") }

    val distanceMeters = remember(points) { GamificationEngine.totalRouteMeters(points) }
    val estCalories = remember(kind, elapsedSec, distanceMeters) {
        GamificationEngine.estimateGpsCalories(kind, elapsedSec, distanceMeters)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            recording = true
            if (startedAtMs == 0L) startedAtMs = System.currentTimeMillis()
            statusText = "GPS active — tracking ${kind.label.lowercase()}"
        } else {
            recording = true
            if (startedAtMs == 0L) startedAtMs = System.currentTimeMillis()
            statusText = "Location off — timer active (use +0.25 km to simulate)"
        }
    }

    // Live timer while recording
    LaunchedEffect(recording) {
        while (recording) {
            delay(1000L)
            elapsedSec += 1
        }
    }

    // Android LocationManager listener while recording
    DisposableEffect(recording, simulated, context) {
        if (!recording || simulated) {
            onDispose {}
        } else {
            val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) {
                onDispose {}
            } else {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                val listener = LocationListener { loc: Location ->
                    val pt = GpsPoint(loc.latitude, loc.longitude, System.currentTimeMillis())
                    points = points + pt
                }
                @SuppressLint("MissingPermission")
                fun startUpdates() {
                    if (lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2_000L, 4f, listener)
                    } else if (lm?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true) {
                        lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3_000L, 6f, listener)
                    }
                }
                runCatching { startUpdates() }
                onDispose { runCatching { lm?.removeUpdates(listener) } }
            }
        }
    }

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
                    if (effectiveToken.startsWith("pk.")) Modifier
                    else Modifier.clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
                ),
        ) {
            if (effectiveToken.startsWith("pk.")) {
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
                    if (effectiveToken.startsWith("pk.")) "Mapbox · Faded (live)" else "Faded · Offline vector map",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            // Top-right Mapbox key action button
            FilledTonalButton(
                onClick = { keyDraft = state.mapboxToken; showKeyDialog = true },
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) { Text(if (effectiveToken.startsWith("pk.")) "Edit key" else "Mapbox key") }
        }

        // Controls & Metrics Card (Pump House bottom overlay sheet style)
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Activity Selector Pills
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GpsActivityKind.entries.forEach { option ->
                    FilterChip(
                        selected = kind == option,
                        onClick = { if (!recording) kind = option },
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
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${"%.2f".format(distanceMeters / 1000.0)} km", style = MaterialTheme.typography.labelLarge)
                        val paceSpeed = if (elapsedSec > 0 && distanceMeters > 0) {
                            if (kind == GpsActivityKind.BIKE) {
                                "%.1f km/h".format((distanceMeters / 1000.0) / (elapsedSec / 3600.0))
                            } else {
                                val minPerKm = (elapsedSec / 60.0) / (distanceMeters / 1000.0)
                                "%.1f min/km".format(minPerKm)
                            }
                        } else "—"
                        Text("Pace: $paceSpeed", style = MaterialTheme.typography.labelLarge)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (recording) {
                                    recording = false
                                    statusText = "Paused — tap Resume or Save"
                                } else if (simulated) {
                                    recording = true
                                    statusText = "Demo timer active"
                                } else {
                                    permissionLauncher.launch(
                                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                                    )
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1.3f).heightIn(min = 52.dp),
                        ) { Text(if (recording) "Pause" else if (elapsedSec > 0) "Resume" else "Start GPS", fontWeight = FontWeight.Bold) }
                        FilledTonalButton(
                            onClick = {
                                simulated = true
                                // Indoor / emulator demo route segment (~0.25 km curved path)
                                val baseLat = 41.8827
                                val baseLon = -87.6233
                                val idx = simStep
                                simStep += 1
                                val angle = idx * 0.62
                                val pt = GpsPoint(
                                    lat = baseLat + 0.0018 * sin(angle) + idx * 0.0012,
                                    lon = baseLon + 0.0022 * cos(angle) + idx * 0.0010,
                                    timestampMs = System.currentTimeMillis(),
                                )
                                points = points + pt
                                if (startedAtMs == 0L) startedAtMs = System.currentTimeMillis()
                                elapsedSec += 50
                                statusText = "Simulated GPS point added (+${"%.2f".format(GamificationEngine.totalRouteMeters(points) / 1000.0)} km)"
                            },
                            enabled = !busy && !recording && (points.isEmpty() || simulated),
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text("Add demo point") }
                    }
                    if (elapsedSec > 0 || points.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    recording = false
                                    startedAtMs = 0L
                                    elapsedSec = 0
                                    points = emptyList()
                                    simStep = 0
                                    simulated = false
                                    statusText = "Ready to track your ride or walk"
                                },
                                enabled = !busy,
                                modifier = Modifier.weight(0.9f).heightIn(min = 48.dp),
                            ) { Text("Clear") }
                            Button(
                                onClick = {
                                    val session = GpsSession(
                                        id = UUID.randomUUID().toString(),
                                        kind = kind,
                                        title = if (simulated) "Demo · ${kind.label}" else kind.label,
                                        startedAt = if (startedAtMs > 0L) startedAtMs else System.currentTimeMillis(),
                                        durationSeconds = elapsedSec.coerceAtLeast(30),
                                        distanceMeters = distanceMeters,
                                        caloriesBurned = estCalories.coerceAtLeast(10),
                                        points = points,
                                    )
                                    recording = false
                                    onSaveSession(session) {
                                        startedAtMs = 0L
                                        elapsedSec = 0
                                        points = emptyList()
                                        simStep = 0
                                        simulated = false
                                        statusText = "Saved! +50 vitality pts earned"
                                    }
                                },
                                enabled = !busy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.weight(1.3f).heightIn(min = 48.dp),
                            ) { Text("Save (+50 pts)", fontWeight = FontWeight.Bold) }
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
    val road = if (dark) Color(0xFF2B2A3E) else Color(0xFFFFFFFF)
    val park = if (dark) Color(0xFF203028) else Color(0xFFDDEBD8)
    val accentRoad = if (dark) Color(0xFF3E384D) else Color(0xFFF3E4C5)
    val routeColor = PumpCoral
    val pinOuter = if (dark) Color.White else PumpInk

    Canvas(modifier.background(bg)) {
        val w = size.width
        val h = size.height

        // Faded park polygons (matching Pump House Map/Map aesthetic)
        drawRect(park, topLeft = Offset(w * 0.08f, h * 0.56f), size = androidx.compose.ui.geometry.Size(w * 0.24f, h * 0.26f))
        drawRect(park, topLeft = Offset(w * 0.68f, h * 0.14f), size = androidx.compose.ui.geometry.Size(w * 0.22f, h * 0.22f))

        // Faded street grid
        val strokeRoad = if (mini) 3f else 8f
        for (i in 1..4) {
            val y = h * (i * 0.2f)
            drawLine(road, Offset(0f, y - h * 0.05f), Offset(w, y + h * 0.05f), strokeWidth = strokeRoad)
            val x = w * (i * 0.22f)
            drawLine(road, Offset(x + w * 0.04f, 0f), Offset(x - w * 0.06f, h), strokeWidth = strokeRoad)
        }
        drawLine(accentRoad, Offset(0f, h * 0.85f), Offset(w, h * 0.35f), strokeWidth = strokeRoad * 1.4f)

        // Draw route polyline (or preview dotted loop when idle)
        val pathPoints: List<Offset> = if (points.size >= 2) {
            val minLat = points.minOf { it.lat }
            val maxLat = points.maxOf { it.lat }.let { if (it - minLat < 0.0005) minLat + 0.0005 else it }
            val minLon = points.minOf { it.lon }
            val maxLon = points.maxOf { it.lon }.let { if (it - minLon < 0.0005) minLon + 0.0005 else it }
            val pad = if (mini) 0.18f else 0.20f
            points.map { pt ->
                val nx = ((pt.lon - minLon) / (maxLon - minLon)).toFloat()
                val ny = 1f - ((pt.lat - minLat) / (maxLat - minLat)).toFloat()
                Offset(w * (pad + nx * (1f - pad * 2f)), h * (pad + ny * (1f - pad * 2f)))
            }
        } else {
            listOf(
                Offset(w * 0.24f, h * 0.72f),
                Offset(w * 0.36f, h * 0.56f),
                Offset(w * 0.34f, h * 0.34f),
                Offset(w * 0.56f, h * 0.28f),
                Offset(w * 0.68f, h * 0.44f),
            )
        }

        val path = Path().apply {
            moveTo(pathPoints.first().x, pathPoints.first().y)
            for (i in 1 until pathPoints.size) lineTo(pathPoints[i].x, pathPoints[i].y)
        }
        drawPath(
            path,
            color = routeColor.copy(alpha = if (points.size >= 2) 1f else 0.65f),
            style = Stroke(
                width = if (mini) 4.5f else 9f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = if (points.size >= 2) null else PathEffect.dashPathEffect(floatArrayOf(12f, 12f)),
            ),
        )
        // Current marker pin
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
        points.joinToString(",", prefix = "[", postfix = "]") { "[${it.lon},${it.lat}]" }
    }
    val safeToken = token.replace("'", "").replace("\"", "")
    val html = remember(safeToken) {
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
            mapboxgl.accessToken = '$safeToken';
            const statusEl = document.getElementById('status');
            function showStatus(t) { statusEl.style.display = t ? 'block' : 'none'; statusEl.textContent = t; }
            window.onerror = function(m) { showStatus('Map script: ' + m); };
            const mapEl = document.getElementById('map');
            function fit() { mapEl.style.width = window.innerWidth + 'px'; mapEl.style.height = window.innerHeight + 'px'; }
            fit();
            let pending = [];
            let fellBack = false;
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
                data: { type: 'Feature', geometry: { type: 'LineString', coordinates: pending } }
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
              if (src) src.setData({ type: 'Feature', geometry: { type: 'LineString', coordinates: coords } });
              if (coords.length > 0) map.easeTo({ center: coords[coords.length - 1], zoom: 15 });
            };
          </script>
        </body>
        </html>
        """.trimIndent()
    }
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
                webViewClient = WebViewClient()
                loadDataWithBaseURL("https://api.mapbox.com", html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            webView.evaluateJavascript("if (window.updateRoute) window.updateRoute($coordsJson);", null)
        },
    )
}
