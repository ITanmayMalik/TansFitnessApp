package com.alderrhythm.app.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewConfiguration
import kotlin.math.abs
import android.view.MotionEvent
import android.webkit.*
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.alderrhythm.app.domain.GpsPoint
import org.json.JSONArray
import java.io.ByteArrayInputStream

private const val MAP_HOST = "appassets.androidplatform.net"
private val MAP_ASSETS = mapOf(
    "/map/map.html" to "text/html", "/map/map.js" to "text/javascript",
    "/map/fitness-map.js" to "text/javascript", "/map/mapbox-gl.js" to "text/javascript",
    "/map/mapbox-gl.css" to "text/css",
)
private class FitnessMapGesture(private val onGesture: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface fun onUserGesture() { main.post(onGesture) }
    @JavascriptInterface fun onBearingChanged(bearing: Double) = Unit
}

/** OliveBranch's bundled map engine with a small local workout-route adapter. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun OliveBranchMap(
    token: String,
    points: List<GpsPoint>,
    follow: Boolean,
    modifier: Modifier = Modifier,
    livePosition: GpsPoint? = null,
    accuracyMeters: Float? = null,
    recenterRequest: Int = 0,
    onUserGesture: () -> Unit = {},
) {
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val currentGesture by rememberUpdatedState(onUserGesture)
    val route = remember(points) {
        JSONArray().apply { points.forEach { put(JSONArray().put(it.lat).put(it.lon).put(it.startsSegment)) } }.toString()
    }
    val position = remember(livePosition, accuracyMeters) {
        livePosition?.let {
            JSONArray().put(it.lat).put(it.lon).put(accuracyMeters?.toDouble() ?: org.json.JSONObject.NULL).toString()
        } ?: "null"
    }
    val command = "window.fitnessUpdate&&window.fitnessUpdate($route,$position,$follow,$recenterRequest);"
    val latestCommand by rememberUpdatedState(command)
    LaunchedEffect(attempt) {
        kotlinx.coroutines.delay(16_000)
        if (!ready) failed = true
    }
    // Status and retry controls occupy their own space, never cover attribution.
    Box(modifier.clipToBounds()) {
        if (!failed) key(attempt) {
            AndroidView(
                modifier = Modifier.matchParentSize(),
                factory = { context ->
                    object : WebView(context) {
                        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
                        private var downX = 0f
                        private var downY = 0f
                        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                            if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_POINTER_DOWN)
                                parent?.requestDisallowInterceptTouchEvent(true)
                            return super.dispatchTouchEvent(event)
                        }
                        override fun onTouchEvent(event: MotionEvent): Boolean {
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    downX = event.x; downY = event.y
                                    parent?.requestDisallowInterceptTouchEvent(true)
                                }
                                MotionEvent.ACTION_POINTER_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
                                MotionEvent.ACTION_UP -> {
                                    parent?.requestDisallowInterceptTouchEvent(false)
                                    if (abs(event.x - downX) <= touchSlop && abs(event.y - downY) <= touchSlop) performClick()
                                }
                                MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            return super.onTouchEvent(event)
                        }
                        override fun performClick(): Boolean { super.performClick(); return true }
                    }.apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = false
                        settings.allowContentAccess = false
                        settings.allowFileAccess = false
                        setBackgroundColor(android.graphics.Color.rgb(241, 237, 228))
                        addJavascriptInterface(FitnessMapGesture { currentGesture() }, "OliveMapCamera")
                        fun resize() {
                            val cssHeight = (height / resources.displayMetrics.density).toInt().coerceAtLeast(1)
                            evaluateJavascript("window.oliveResizeTo&&window.oliveResizeTo($cssHeight);", null)
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onReceivedTitle(view: WebView, title: String?) {
                                when (title) {
                                    "olive-map-error" -> { ready = false; failed = true }
                                    "olive-map-ready" -> {
                                        ready = true; failed = false
                                        resize()
                                        evaluateJavascript(latestCommand, null)
                                    }
                                }
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                val url = request.url
                                if (url.scheme == "https" && url.host == MAP_HOST) {
                                    val path = url.path.orEmpty()
                                    val mime = MAP_ASSETS[path]
                                    if (mime != null) return WebResourceResponse(mime, "UTF-8", context.assets.open(path.removePrefix("/")))
                                    return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(byteArrayOf()))
                                }
                                if (url.host == "events.mapbox.com") return WebResourceResponse(
                                    "text/plain", "UTF-8", 204, "No Content",
                                    mapOf("Access-Control-Allow-Origin" to "https://$MAP_HOST",
                                        "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
                                        "Access-Control-Allow-Headers" to "*"), null)
                                return null
                            }
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                            override fun onPageFinished(view: WebView, url: String?) {
                                resize()
                                evaluateJavascript(latestCommand, null)
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) failed = true
                            }
                        }
                        addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
                            if (r - l != or - ol || b - t != ob - ot) resize()
                        }
                        loadUrl("https://$MAP_HOST/map/map.html#mapbox=${Uri.encode(token)}")
                    }
                },
                update = { it.evaluateJavascript(command, null) },
                onRelease = {
                    it.stopLoading()
                    it.removeJavascriptInterface("OliveMapCamera")
                    it.destroy()
                },
            )
        }
        if (!ready || failed) {
            // Keep a usable view of the recording while the basemap loads or the network is unavailable.
            OfflineFadedRouteMap(
                points.ifEmpty { listOfNotNull(livePosition) },
                Modifier.matchParentSize(), interactive = failed, follow = !failed,
            )
            Surface(
                Modifier.align(Alignment.BottomCenter).padding(12.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (failed) {
                        Text("Map unavailable", style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f, fill = false))
                        TextButton(onClick = { ready = false; failed = false; attempt++ }) { Text("Retry") }
                    } else {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Loading map…", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
