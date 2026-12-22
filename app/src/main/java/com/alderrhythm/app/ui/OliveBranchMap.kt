package com.alderrhythm.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.alderrhythm.app.domain.GpsPoint
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import org.json.JSONArray

private const val MAP_HOST = "appassets.androidplatform.net"
private val MAP_ASSETS = mapOf(
    "/map/map.html" to "text/html",
    "/map/map.js" to "text/javascript",
    "/map/fitness-map.js" to "text/javascript",
    "/map/mapbox-gl.js" to "text/javascript",
    "/map/mapbox-gl.css" to "text/css",
)

private val mapAssetBytes = ConcurrentHashMap<String, ByteArray>()

/** Pre-loads local Mapbox GL assets into RAM so the map renders without asset I/O stalls. */
internal fun warmMapAssets(context: Context) {
    val assets = context.applicationContext.assets
    for (path in MAP_ASSETS.keys) {
        if (!mapAssetBytes.containsKey(path)) {
            runCatching {
                assets.open(path.removePrefix("/")).use { it.readBytes() }
            }.getOrNull()?.let { mapAssetBytes[path] = it }
        }
    }
}

private fun getCachedMapAsset(context: Context, path: String): ByteArray? {
    mapAssetBytes[path]?.let { return it }
    return runCatching {
        context.applicationContext.assets.open(path.removePrefix("/")).use { it.readBytes() }
    }.getOrNull()?.also { mapAssetBytes[path] = it }
}

private class FitnessMapGesture(private val onGesture: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface fun onUserGesture() { main.post(onGesture) }
    @JavascriptInterface fun onBearingChanged(bearing: Double) = Unit
}

/** Process-wide warm WebView session so tab switches and inline/full-screen toggles reattach instantly. */
private object OliveMapSession {
    var webView: WebView? = null
    var contextWrapper: MutableContextWrapper? = null
    var activeOwner: Any? = null
    var token: String? = null
    var ready: Boolean = false
    var failed: Boolean = false
    var onReadyChange: ((Boolean) -> Unit)? = null
    var onFailedChange: ((Boolean) -> Unit)? = null
    var onUserGesture: (() -> Unit)? = null
    var latestCommand: String = ""

    fun attachOwner(
        owner: Any,
        hostContext: Context,
        onReady: (Boolean) -> Unit,
        onFailed: (Boolean) -> Unit,
        onGesture: () -> Unit,
        command: String,
    ) {
        activeOwner = owner
        latestCommand = command
        onReadyChange = onReady
        onFailedChange = onFailed
        onUserGesture = onGesture
        contextWrapper?.baseContext = hostContext
    }

    fun releaseOwner(owner: Any, appContext: Context) {
        if (activeOwner !== owner) return
        activeOwner = null
        onReadyChange = null
        onFailedChange = null
        onUserGesture = null
        contextWrapper?.baseContext = appContext
        (webView?.parent as? ViewGroup)?.removeView(webView)
    }

    fun destroy() {
        webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.removeJavascriptInterface("OliveMapCamera")
            wv.destroy()
        }
        webView = null
        contextWrapper = null
        activeOwner = null
        token = null
        ready = false
        failed = false
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun obtain(
        owner: Any,
        hostContext: Context,
        mapboxToken: String,
        initialCenter: GpsPoint?,
    ): WebView {
        activeOwner = owner
        val existing = webView
        if (existing != null && token == mapboxToken && !failed) {
            contextWrapper?.baseContext = hostContext
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.onResume()
            existing.resumeTimers()
            return existing
        }
        destroy()
        val appCtx = hostContext.applicationContext
        val wrapper = MutableContextWrapper(hostContext)
        contextWrapper = wrapper
        token = mapboxToken
        ready = false
        failed = false

        val created = object : WebView(wrapper) {
            private val touchSlop = ViewConfiguration.get(appCtx).scaledTouchSlop
            private var downX = 0f
            private var downY = 0f
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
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
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.allowContentAccess = false
            settings.allowFileAccess = false
            setBackgroundColor(android.graphics.Color.rgb(241, 237, 228))
            addJavascriptInterface(FitnessMapGesture { onUserGesture?.invoke() }, "OliveMapCamera")
            fun resize() {
                val cssHeight = (height / resources.displayMetrics.density).toInt().coerceAtLeast(1)
                evaluateJavascript("window.oliveResizeTo&&window.oliveResizeTo($cssHeight);", null)
            }
            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView, title: String?) {
                    when (title) {
                        "olive-map-error" -> {
                            ready = false; failed = true
                            onReadyChange?.invoke(false)
                            onFailedChange?.invoke(true)
                        }
                        "olive-map-ready" -> {
                            ready = true; failed = false
                            onReadyChange?.invoke(true)
                            onFailedChange?.invoke(false)
                            resize()
                            if (latestCommand.isNotEmpty()) evaluateJavascript(latestCommand, null)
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
                        if (mime != null) {
                            val bytes = getCachedMapAsset(appCtx, path)
                            if (bytes != null) {
                                return WebResourceResponse(mime, "UTF-8", ByteArrayInputStream(bytes))
                            }
                        }
                        return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(byteArrayOf()))
                    }
                    if (url.host == "events.mapbox.com") return WebResourceResponse(
                        "text/plain", "UTF-8", 204, "No Content",
                        mapOf(
                            "Access-Control-Allow-Origin" to "https://$MAP_HOST",
                            "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
                            "Access-Control-Allow-Headers" to "*",
                        ),
                        null,
                    )
                    return null
                }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                override fun onPageFinished(view: WebView, url: String?) {
                    resize()
                    if (latestCommand.isNotEmpty()) evaluateJavascript(latestCommand, null)
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) {
                        ready = false; failed = true
                        onReadyChange?.invoke(false)
                        onFailedChange?.invoke(true)
                    }
                }
            }
            addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
                if (r - l != or - ol || b - t != ob - ot) resize()
            }
            val hash = buildString {
                append("mapbox=")
                append(Uri.encode(mapboxToken))
                if (initialCenter != null) {
                    append("&lat=")
                    append(initialCenter.lat)
                    append("&lon=")
                    append(initialCenter.lon)
                }
            }
            loadUrl("https://$MAP_HOST/map/map.html#$hash")
        }
        webView = created
        return created
    }
}

/** OliveBranch's bundled map engine with RAM asset caching and a warm reusable WebView session. */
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
    val context = LocalContext.current
    val owner = remember { Any() }
    var failed by remember { mutableStateOf(OliveMapSession.token == token && OliveMapSession.failed) }
    var ready by remember { mutableStateOf(OliveMapSession.token == token && OliveMapSession.ready) }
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

    SideEffect {
        OliveMapSession.attachOwner(
            owner = owner,
            hostContext = context,
            onReady = { ready = it },
            onFailed = { failed = it },
            onGesture = { currentGesture() },
            command = command,
        )
    }

    LaunchedEffect(attempt) {
        if (ready) return@LaunchedEffect
        kotlinx.coroutines.delay(14_000)
        if (!ready) {
            OliveMapSession.failed = true
            failed = true
        }
    }

    DisposableEffect(owner) {
        onDispose {
            OliveMapSession.releaseOwner(owner, context.applicationContext)
        }
    }

    Box(modifier.clipToBounds()) {
        if (!failed) key(attempt) {
            AndroidView(
                modifier = Modifier.matchParentSize(),
                factory = { ctx ->
                    OliveMapSession.obtain(owner, ctx, token, livePosition ?: points.lastOrNull()).also { wv ->
                        ready = OliveMapSession.ready
                        failed = OliveMapSession.failed
                        wv.visibility = android.view.View.VISIBLE
                        wv.onResume()
                        wv.requestLayout()
                        wv.post {
                            val cssHeight = (wv.height / wv.resources.displayMetrics.density).toInt().coerceAtLeast(1)
                            wv.evaluateJavascript("window.oliveResizeTo&&window.oliveResizeTo($cssHeight,true);", null)
                            val latest = OliveMapSession.latestCommand
                            if (latest.isNotEmpty()) wv.evaluateJavascript(latest, null)
                            wv.invalidate()
                        }
                    }
                },
                update = { wv -> wv.evaluateJavascript(command, null) },
            )
        }
        if (!ready || failed) {
            OfflineFadedRouteMap(
                points.ifEmpty { listOfNotNull(livePosition) },
                Modifier.matchParentSize(),
                interactive = failed,
                follow = !failed,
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
                        Text(
                            "Map unavailable",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        TextButton(onClick = {
                            OliveMapSession.destroy()
                            ready = false
                            failed = false
                            attempt++
                        }) { Text("Retry") }
                    } else {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Loading map...", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
