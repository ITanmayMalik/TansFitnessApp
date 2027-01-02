package com.alderrhythm.app.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.MutableContextWrapper
import android.location.LocationManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.alderrhythm.app.FIX_INTERVAL_MS
import com.alderrhythm.app.GpsEstimate
import com.alderrhythm.app.GpsMotionFilter
import com.alderrhythm.app.R
import com.alderrhythm.app.bestLastKnownLocation
import com.alderrhythm.app.domain.GpsPoint
import com.alderrhythm.app.hasAnyLocation
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.json.JSONArray

private const val MAP_TIMEOUT_MS = 22_000L
private const val AUTO_RETRIES = 3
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

private fun routeJson(points: List<GpsPoint>) =
    JSONArray().apply { points.forEach { put(JSONArray().put(it.lat).put(it.lon).put(it.startsSegment)) } }.toString()

/** What to tell the person when the map could not load. */
internal fun mapProblemText(reason: String, online: Boolean): String = when {
    !online -> "No internet. The map loads when you are back online."
    reason == "network" -> "The map could not download. Check your connection, VPN or ad blocker."
    reason == "refused" -> "The map service refused the request."
    reason == "webgl" -> "This phone could not draw the map. Update Android System WebView in the Play Store."
    else -> "The map is taking too long to load."
}

internal fun warmMap(activity: Activity) {
    val token = activity.getString(R.string.mapbox_public_token).trim()
    if (!token.startsWith("pk.") || !isNetworkAvailable(activity)) return
    val last = if (!hasAnyLocation(activity)) null else runCatching {
        (activity.getSystemService(Context.LOCATION_SERVICE) as LocationManager).bestLastKnownLocation()
    }.getOrNull()
    runCatching { OliveMapSession.warm(activity, token, last?.let { GpsPoint(it.latitude, it.longitude, it.time) }) }
}

/** Process-wide warm WebView session so tab switches and inline/full-screen toggles reattach instantly. */
private object OliveMapSession {
    var webView: WebView? = null
    var contextWrapper: MutableContextWrapper? = null
    var activeOwner: Any? = null
    var token: String? = null
    var ready: Boolean = false
    var failed: Boolean = false
    var reason: String = ""
    var onReadyChange: ((Boolean) -> Unit)? = null
    var onFailedChange: ((Boolean) -> Unit)? = null
    var onUserGesture: (() -> Unit)? = null
    var latestCommand: () -> String = { "" }
    private var sentRoute: List<GpsPoint> = emptyList()

    /** Sends only the points that changed since last time, so an hour-long ride stays as quick as the first minute. */
    fun sync(route: List<GpsPoint>, tail: String) {
        val view = webView ?: return
        if (!ready) return
        val sent = sentRoute
        // Recent points are still being smoothed, so resend from the first one that moved.
        var from = 0
        while (from < sent.size && from < route.size && sent[from] == route[from]) from++
        view.evaluateJavascript("window.fitnessSync&&window.fitnessSync($from,${routeJson(route.subList(from, route.size))},$tail);", null)
        sentRoute = route
    }

    private fun sendAll() {
        sentRoute = emptyList()
        latestCommand().takeIf { it.isNotEmpty() }?.let { webView?.evaluateJavascript(it, null) }
    }

    /** Loads the map behind the current screen, so opening Track shows it straight away. */
    fun warm(activity: Activity, mapboxToken: String, center: GpsPoint?) {
        if (webView != null) return
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val warmer = Any()
        val view = obtain(warmer, activity, mapboxToken, center)
        activeOwner = warmer
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val main = Handler(Looper.getMainLooper())
        val deadline = SystemClock.elapsedRealtime() + MAP_TIMEOUT_MS
        fun finish(keep: Boolean) = main.post {
            if (activeOwner === warmer) {
                if (keep) releaseOwner(warmer, activity.applicationContext) else destroy()
            }
        }
        // "Ready" only means the style loaded. The slow part is the first full draw, so wait for that too.
        fun waitForFirstDraw() {
            if (activeOwner !== warmer) return
            if (SystemClock.elapsedRealtime() > deadline) {
                finish(keep = ready)
                return
            }
            view.evaluateJavascript("!!(window.fitnessDrawn&&window.fitnessDrawn())") { drawn ->
                if (ready && drawn == "true") finish(keep = true) else main.postDelayed(::waitForFirstDraw, 250)
            }
        }
        onReadyChange = null
        onFailedChange = { if (it) finish(keep = false) }
        val density = activity.resources.displayMetrics.density
        root.addView(view, 0, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (trackMapHeightDp(activity.resources.configuration.screenHeightDp) * density).roundToInt(),
        ))
        waitForFirstDraw()
    }

    fun attachOwner(
        owner: Any,
        hostContext: Context,
        onReady: (Boolean) -> Unit,
        onFailed: (Boolean) -> Unit,
        onGesture: () -> Unit,
        command: () -> String,
    ) {
        activeOwner = owner
        latestCommand = command
        onReadyChange = onReady
        onFailedChange = onFailed
        onUserGesture = onGesture
        contextWrapper?.baseContext = hostContext
    }

    fun move(owner: Any, at: GpsEstimate) {
        if (activeOwner !== owner || !ready) return
        webView?.evaluateJavascript("window.fitnessMove&&window.fitnessMove(${at.lat},${at.lon},${at.accuracyMeters},${at.bearingDeg});", null)
    }

    fun releaseOwner(owner: Any, appContext: Context) {
        if (activeOwner !== owner) return
        activeOwner = null
        onReadyChange = null
        onFailedChange = null
        onUserGesture = null
        contextWrapper?.baseContext = appContext
        (webView?.parent as? ViewGroup)?.removeView(webView)
        webView?.onPause()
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

    fun fail(why: String) {
        reason = why
        ready = false
        failed = true
        onReadyChange?.invoke(false)
        onFailedChange?.invoke(true)
        // Nobody is looking at it, so start fresh next time instead of showing an old error.
        if (activeOwner == null) Handler(Looper.getMainLooper()).post { if (activeOwner == null && failed) destroy() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun obtain(
        owner: Any,
        hostContext: Context,
        mapboxToken: String,
        initialCenter: GpsPoint?,
        lite: Boolean = false,
    ): WebView {
        activeOwner = owner
        val existing = webView
        if (existing != null && token == mapboxToken && !failed) {
            contextWrapper?.baseContext = hostContext
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            existing.onResume()
            sentRoute = emptyList()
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
                    when {
                        title.orEmpty().startsWith("olive-map-error") -> fail(title.orEmpty().substringAfter(':', "slow"))
                        title == "olive-map-ready" -> {
                            ready = true; failed = false
                            onReadyChange?.invoke(true)
                            onFailedChange?.invoke(false)
                            resize()
                            sendAll()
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
                    sendAll()
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) {
                        fail("slow")
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    // Android may reclaim the browser at any time. Losing the map must never end a recording.
                    if (view !== webView) return true
                    val readyChanged = onReadyChange
                    val failedChanged = onFailedChange
                    destroy()
                    reason = "slow"
                    readyChanged?.invoke(false)
                    failedChanged?.invoke(true)
                    return true
                }
            }
            addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
                if (r - l != or - ol || b - t != ob - ot) resize()
            }
            val hash = buildString {
                append("mapbox=")
                append(Uri.encode(mapboxToken))
                if (lite) append("&lite=1")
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
    motion: GpsMotionFilter? = null,
    recenterRequest: Int = 0,
    onUserGesture: () -> Unit = {},
) {
    val context = LocalContext.current
    val owner = remember { Any() }
    var failed by remember { mutableStateOf(OliveMapSession.token == token && OliveMapSession.failed) }
    var ready by remember { mutableStateOf(OliveMapSession.token == token && OliveMapSession.ready) }
    var attempt by remember { mutableIntStateOf(0) }
    var lite by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf(true) }
    val currentGesture by rememberUpdatedState(onUserGesture)

    val position = remember(livePosition, accuracyMeters) {
        livePosition?.let {
            JSONArray().put(it.lat).put(it.lon).put(accuracyMeters?.toDouble() ?: org.json.JSONObject.NULL).toString()
        } ?: "null"
    }
    val tail = "$position,$follow,$recenterRequest"
    val currentCommand by rememberUpdatedState { "window.fitnessSync&&window.fitnessSync(0,${routeJson(points)},$tail);" }

    SideEffect {
        OliveMapSession.attachOwner(
            owner = owner,
            hostContext = context,
            onReady = { ready = it },
            onFailed = { failed = it },
            onGesture = { currentGesture() },
            command = { currentCommand() },
        )
    }

    // Ten positions a second go straight to the map, without recomposing the screen or resending the route.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(motion, ready, lifecycle) {
        if (motion == null || !ready) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last: GpsEstimate? = null
            while (true) {
                val at = SystemClock.elapsedRealtime()
                val now = if (motion.isFresh(at)) motion.shown(at) else null
                if (now != null && now != last) {
                    last = now
                    OliveMapSession.move(owner, now)
                }
                delay(FIX_INTERVAL_MS)
            }
        }
    }

    LaunchedEffect(attempt) {
        if (ready) return@LaunchedEffect
        delay(MAP_TIMEOUT_MS)
        if (!ready && !failed) OliveMapSession.fail("slow")
    }

    fun retry() {
        // A weak connection needs another try; a phone that struggled needs the lighter map.
        lite = online && OliveMapSession.reason != "network"
        OliveMapSession.destroy()
        ready = false
        failed = false
        attempt++
    }

    // Try again without being asked: at once the first time, then a few more times, and whenever the internet returns.
    LaunchedEffect(failed, attempt) {
        if (!failed) return@LaunchedEffect
        online = isNetworkAvailable(context)
        if (!online) {
            while (!isNetworkAvailable(context)) delay(2_000)
            retry()
            online = true
        } else if (attempt < AUTO_RETRIES) {
            if (attempt > 0) delay(8_000)
            retry()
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
                    OliveMapSession.obtain(owner, ctx, token, livePosition ?: points.lastOrNull(), lite).also { wv ->
                        ready = OliveMapSession.ready
                        failed = OliveMapSession.failed
                        wv.visibility = android.view.View.VISIBLE
                        wv.onResume()
                        wv.requestLayout()
                        wv.post {
                            val cssHeight = (wv.height / wv.resources.displayMetrics.density).toInt().coerceAtLeast(1)
                            wv.evaluateJavascript("window.oliveResizeTo&&window.oliveResizeTo($cssHeight,true);", null)
                            OliveMapSession.sync(points, tail)
                            wv.invalidate()
                        }
                    }
                },
                update = { OliveMapSession.sync(points, tail) },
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
                Modifier.align(Alignment.BottomCenter).padding(Space.sm),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
            ) {
                Row(
                    Modifier.padding(horizontal = Space.sm, vertical = Space.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    if (failed) {
                        Text(
                            mapProblemText(OliveMapSession.reason, online),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        TextButton(onClick = ::retry) { Text("Retry") }
                    } else {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Loading map...", Modifier.padding(vertical = Space.xs), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
