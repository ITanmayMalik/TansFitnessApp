package com.alderrhythm.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.alderrhythm.app.media.ExerciseVideoDemo
import com.alderrhythm.app.media.VideoDemoCatalog
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Volatile
private var cachedVideoCatalog: VideoDemoCatalog? = null
private val videoCatalogLock = Any()
private val ytThumbCache = LruCache<String, ImageBitmap>(128)
private val ytThumbInFlight = mutableMapOf<String, Any>()

internal fun preloadVideoDemoCatalog(context: Context) {
    loadVideoCatalogSync(context)
}

private fun loadVideoCatalogSync(context: Context): VideoDemoCatalog? {
    cachedVideoCatalog?.let { return it }
    return synchronized(videoCatalogLock) {
        cachedVideoCatalog ?: try {
            context.applicationContext.assets.open(VideoDemoCatalog.ASSET_PATH)
                .use(VideoDemoCatalog::read)
                .also { cachedVideoCatalog = it }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

@Composable
internal fun rememberVideoDemoCatalog(): State<VideoDemoCatalog?> {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        mutableStateOf(loadVideoCatalogSync(context))
    }
}

internal fun isNetworkAvailable(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: SecurityException) {
        true
    } catch (_: Exception) {
        true
    }
}

private fun decodeSampled(file: File, maxDim: Int = 320): ImageBitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

internal fun isThumbCached(demo: ExerciseVideoDemo): Boolean =
    synchronized(ytThumbCache) { ytThumbCache.get(demo.thumbKey) != null }

private fun fetchYouTubeThumb(context: Context, demo: ExerciseVideoDemo): ImageBitmap? {
    if (demo.thumb.isEmpty()) return null
    val videoId = demo.thumbKey
    synchronized(ytThumbCache) {
        ytThumbCache.get(videoId)?.let { return it }
    }
    val keyLock = synchronized(ytThumbInFlight) { ytThumbInFlight.getOrPut(videoId) { Any() } }
    return synchronized(keyLock) {
        synchronized(ytThumbCache) {
            ytThumbCache.get(videoId)?.let { return@synchronized it }
        }
        val safeId = videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        val dir = File(context.cacheDir, "yt_thumbs")
        if (!dir.exists()) dir.mkdirs()
        val diskFile = File(dir, "$safeId.jpg")
        if (diskFile.isFile && diskFile.length() > 512) {
            decodeSampled(diskFile)?.let { bmp ->
                synchronized(ytThumbCache) { ytThumbCache.put(videoId, bmp) }
                return@synchronized bmp
            }
        }
        try {
            val conn = (URL("https://i.ytimg.com/vi/${demo.videoId}/${demo.thumb}.jpg").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            conn.inputStream.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 512) {
                    diskFile.writeBytes(bytes)
                    decodeSampled(diskFile)?.also { bmp ->
                        synchronized(ytThumbCache) { ytThumbCache.put(videoId, bmp) }
                    }
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }
}

/** Cached YouTube thumbnail for exercise list rows with a subtle play badge overlay. */
@Composable
internal fun YouTubeThumbnailImage(
    demo: ExerciseVideoDemo,
    exerciseName: String,
    modifier: Modifier = Modifier,
    onLoaded: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<ImageBitmap?>(
        initialValue = synchronized(ytThumbCache) { ytThumbCache.get(demo.thumbKey) },
        key1 = demo.thumbKey,
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { fetchYouTubeThumb(context, demo) }
        }
    }
    val img = bitmap
    LaunchedEffect(img != null) { onLoaded(img != null) }
    if (img != null) {
        Box(modifier) {
            Image(
                bitmap = img,
                contentDescription = "Video thumbnail for $exerciseName",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(20.dp)
                    .background(Color(0xB8111318), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                RhythmIcon(RhythmSymbol.PLAY, Modifier.size(11.dp), tint = Color.White)
            }
        }
    }
}

/** The clip's own thumbnail, uncropped so it lines up with the video that replaces it. */
@Composable
private fun ClipPoster(demo: ExerciseVideoDemo, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState(synchronized(ytThumbCache) { ytThumbCache.get(demo.thumbKey) }, demo.thumbKey) {
        if (value == null) value = withContext(Dispatchers.IO) { fetchYouTubeThumb(context, demo) }
    }
    bitmap?.let { Image(it, contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit) }
}

private const val EMBED_ORIGIN = "https://alderrhythm.app"
private val PLAYER_ORIGINS = setOf("https://www.youtube.com", "https://www.youtube-nocookie.com")

/** Host page. One player lives here for the whole process and swaps clips without reloading. */
private val PLAYER_PAGE = """
    <!DOCTYPE html><html><head>
    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
    <meta name="referrer" content="strict-origin-when-cross-origin" />
    <style>
      html, body { margin: 0; width: 100%; height: 100%; background: #111318; overflow: hidden; }
      #player, iframe { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; pointer-events: none; }
    </style></head><body><div id="player"></div>
    <script src="https://www.youtube.com/iframe_api"></script>
    <script>
      var timer = 0, player = null, ready = false, apiReady = false, clip = null, wantPlay = true;
      function bridge(name) {
        if (window.AndroidBridge) window.AndroidBridge[name].apply(window.AndroidBridge, [].slice.call(arguments, 1));
      }
      function applyClip() {
        if (!clip) return;
        if (!player) {
          if (!apiReady) return;
          player = new YT.Player('player', {
            videoId: clip.id,
            playerVars: { start: Math.floor(clip.start), autoplay: 1, mute: 1, controls: 0, disablekb: 1, playsinline: 1,
              rel: 0, fs: 0, iv_load_policy: 3, cc_load_policy: 0, origin: '$EMBED_ORIGIN', widget_referrer: '$EMBED_ORIGIN' },
            events: {
              onReady: function(e) { ready = true; e.target.mute(); if (clip) applyClip(); else player.pauseVideo(); },
              onStateChange: function(e) {
                // Closed before it finished loading: never keep streaming out of sight.
                if (!clip) { if (e.data === YT.PlayerState.PLAYING) player.pauseVideo(); return; }
                if (e.data === YT.PlayerState.ENDED) { player.seekTo(clip.start, true); if (wantPlay) player.playVideo(); }
                // Holding still lets the first seconds buffer, then waits on the opening frame.
                if (e.data === YT.PlayerState.PLAYING && !wantPlay) { player.pauseVideo(); player.seekTo(clip.start, true); }
                tick();
              },
              onError: function(e) { if (clip) bridge('onVideoError', clip.token, e ? e.data : -1); }
            }
          });
          return;
        }
        if (!ready) return;
        player.loadVideoById({ videoId: clip.id, startSeconds: clip.start });
      }
      window.onYouTubeIframeAPIReady = function() { apiReady = true; applyClip(); };
      window.loadClip = function(token, id, start, end, play) {
        clip = { token: token, id: id, start: start, end: end };
        wantPlay = play;
        if (!timer) timer = setInterval(tick, 40);
        applyClip();
      };
      window.setPlaying = function(play) {
        wantPlay = play;
        if (!ready || !clip) return;
        if (play) player.playVideo(); else player.pauseVideo();
      };
      window.stopClip = function() { clearInterval(timer); timer = 0; clip = null; wantPlay = false; if (ready) player.pauseVideo(); };
      function tick() {
        if (!ready || !clip || !player.getPlayerState) return;
        var data = player.getVideoData ? player.getVideoData() : null;
        if (data && data.video_id && data.video_id !== clip.id) return;
        var t = player.getCurrentTime() || 0, playing = player.getPlayerState() === YT.PlayerState.PLAYING;
        // Jump just before the end so the outro never gets a frame on screen.
        if (playing && (t >= clip.end - 0.08 || t < clip.start - 1.2)) { player.seekTo(clip.start, true); t = clip.start; }
        bridge('onProgress', clip.token, Math.max(0, Math.min(1, (t - clip.start) / (clip.end - clip.start))), playing);
      }
    </script></body></html>
""".trimIndent()

/** Runs inside the embed so only the picture shows. Ads, errors and age checks keep their own interface. */
private val CLEAN_PICTURE_SCRIPT = """
    (function() {
      if (!/^\/embed\//.test(location.pathname)) return;
      var css = '.ytp-chrome-top,.ytp-chrome-bottom,.ytp-gradient-top,.ytp-gradient-bottom,.ytp-watermark,' +
        '.ytp-pause-overlay,.ytp-pause-overlay-container,.ytp-large-play-button,.ytp-spinner,.ytp-bezel,.ytp-bezel-text-wrapper,' +
        '.ytp-ce-element,.ytp-endscreen-content,.ytp-show-cards-title,.ytp-cards-teaser,.ytp-cards-button,.ytp-iv-player-content,' +
        '.ytp-impression-link,.ytp-youtube-button,.ytp-title,.ytp-caption-window-container,.iv-branding' +
        '{display:none!important;opacity:0!important}' +
        // Phones get a second set of controls (title, channel logo, big pause button) outside the player itself.
        'body:not(:has(.ad-showing)):not(:has(.ytp-error)) #player-controls,#bottom-sheet-wrapper,#global-loader' +
        '{display:none!important}';
      function add() {
        if (document.getElementById('clean-picture')) return;
        var style = document.createElement('style');
        style.id = 'clean-picture';
        style.textContent = css;
        (document.head || document.documentElement).appendChild(style);
      }
      if (document.documentElement) add();
      document.addEventListener('DOMContentLoaded', add);
    })();
""".trimIndent()

private class ClipBridge {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onVideoError(token: Int, code: Int) {
        Log.w("ClipPlayer", "Embed error $code")
        main.post { DemoPlayerSession.listener(token)?.onError?.invoke() }
    }

    @JavascriptInterface
    fun onProgress(token: Int, fraction: Float, playing: Boolean) {
        main.post { DemoPlayerSession.listener(token)?.onProgress?.invoke(fraction, playing) }
    }
}

private class ClipListener(val token: Int, val onProgress: (Float, Boolean) -> Unit, val onError: () -> Unit)

/** One warm player for the whole app: opening the next exercise swaps the clip instead of rebuilding a browser. */
private object DemoPlayerSession {
    private var webView: WebView? = null
    private var wrapper: MutableContextWrapper? = null
    private var active: ClipListener? = null
    private var nextToken = 0
    private var pageLoaded = false
    private val pending = mutableListOf<String>()

    fun listener(token: Int) = active?.takeIf { it.token == token }

    private fun run(script: String) {
        if (pageLoaded) webView?.evaluateJavascript(script, null) else pending += script
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun warm(context: Context): WebView {
        webView?.let { return it }
        val base = MutableContextWrapper(context.applicationContext)
        wrapper = base
        pageLoaded = false
        return WebView(base).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#111318"))
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
            addJavascriptInterface(ClipBridge(), "AndroidBridge")
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(this, CLEAN_PICTURE_SCRIPT, PLAYER_ORIGINS)
            }
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    pageLoaded = true
                    pending.forEach { view.evaluateJavascript(it, null) }
                    pending.clear()
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    // Without the API script the page can never play, so start clean next time.
                    if (request.isForMainFrame || request.url.path == "/iframe_api") fail()
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    fail()
                    return true
                }
            }
            webView = this
            loadDataWithBaseURL(EMBED_ORIGIN, PLAYER_PAGE, "text/html", "utf-8", null)
        }
    }

    private fun fail() {
        val listener = active
        destroy()
        listener?.onError?.invoke()
    }

    fun destroy() {
        webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        webView = null
        wrapper = null
        active = null
        pending.clear()
        pageLoaded = false
    }

    fun show(host: FrameLayout, demo: ExerciseVideoDemo, play: Boolean, onProgress: (Float, Boolean) -> Unit, onError: () -> Unit): Int {
        val view = warm(host.context)
        val listener = ClipListener(++nextToken, onProgress, onError)
        active = listener
        wrapper?.baseContext = host.context
        (view.parent as? ViewGroup)?.removeView(view)
        host.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        view.onResume()
        run("loadClip(${listener.token},'${demo.videoId}',${demo.startSec},${demo.endSec},$play)")
        return listener.token
    }

    fun setPlaying(token: Int, play: Boolean) {
        if (listener(token) != null) run("setPlaying($play)")
    }

    fun setForeground(token: Int, foreground: Boolean) {
        if (listener(token) == null) return
        if (foreground) webView?.onResume() else webView?.onPause()
    }

    fun release(token: Int) {
        if (listener(token) == null) return
        active = null
        run("stopClip()")
        webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.onPause()
            wrapper?.baseContext = it.context.applicationContext
        }
    }
}

/** Gets the player ready while the user is still reading, so the first clip starts sooner. */
internal fun warmDemoPlayer(context: Context) {
    if (isNetworkAvailable(context)) runCatching { DemoPlayerSession.warm(context) }
}

/** The movement on a seamless loop, with one play and pause button and a thin time bar. */
@Composable
internal fun YouTubeLoopPlayer(
    demo: ExerciseVideoDemo,
    modifier: Modifier = Modifier,
    startPaused: Boolean = false,
    /** Loads the clip and waits on its first frame, ready to move the moment this turns false. */
    hold: Boolean = false,
    onUnavailable: () -> Unit = {},
    /** Puts the play button and time bar under the picture, so nothing covers the person. */
    controlsBelow: Boolean = false,
) {
    val owner = LocalLifecycleOwner.current
    val currentUnavailable by rememberUpdatedState(onUnavailable)
    val progress = remember(demo) { mutableFloatStateOf(0f) }
    var started by remember(demo) { mutableStateOf(false) }
    var playing by rememberSaveable(demo.videoId) { mutableStateOf(!startPaused) }
    val token = remember { mutableIntStateOf(-1) }

    LaunchedEffect(hold) { DemoPlayerSession.setPlaying(token.intValue, playing && !hold) }
    LaunchedEffect(demo, hold) {
        // A clip that never starts falls back to the offline coach instead of a black box.
        if (hold) return@LaunchedEffect
        delay(15_000)
        if (!started && playing) currentUnavailable()
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> DemoPlayerSession.setForeground(token.intValue, false)
                Lifecycle.Event.ON_RESUME -> DemoPlayerSession.setForeground(token.intValue, true)
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    fun toggle() {
        playing = !playing
        DemoPlayerSession.setPlaying(token.intValue, playing)
    }
    val controls: @Composable (Modifier) -> Unit = { rowModifier ->
        if (!hold) Row(
            rowModifier.fillMaxWidth().padding(start = 8.dp, end = 22.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = ::toggle)
                    .semantics { contentDescription = if (playing) "Pause ${demo.title} video" else "Play ${demo.title} video" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(36.dp).background(Color(0x99111318), CircleShape), contentAlignment = Alignment.Center) {
                    RhythmIcon(if (playing) RhythmSymbol.PAUSE else RhythmSymbol.PLAY, Modifier.size(16.dp), tint = Color.White)
                }
            }
            // Drawn straight from the progress state, so 25 updates a second never recompose the screen.
            Canvas(Modifier.weight(1f).padding(start = 6.dp).height(4.dp)) {
                val round = CornerRadius(size.height / 2)
                drawRoundRect(Color(0x66111318), cornerRadius = round)
                drawRoundRect(Color(0x59FFFFFF), cornerRadius = round)
                drawRoundRect(Color.White, size = Size(size.width * progress.floatValue, size.height), cornerRadius = round)
            }
        }
    }
    Column(modifier.background(Color(0xFF111318))) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(demo) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        FrameLayout(context).also { host ->
                            token.intValue = DemoPlayerSession.show(
                                host, demo, playing && !hold,
                                onProgress = { fraction, isPlaying ->
                                    progress.floatValue = fraction
                                    if (isPlaying) started = true
                                },
                                onError = { currentUnavailable() },
                            )
                        }
                    },
                )
                DisposableEffect(Unit) {
                    val mine = token.intValue
                    onDispose { DemoPlayerSession.release(mine) }
                }
            }
            // The still picture covers the player until the first moving frame.
            androidx.compose.animation.AnimatedVisibility(!started, enter = EnterTransition.None, exit = fadeOut(tween(220))) {
                Box(Modifier.fillMaxSize().background(Color(0xFF111318))) {
                    ClipPoster(demo, Modifier.fillMaxSize())
                }
            }
            Box(
                Modifier.fillMaxSize().clickable(
                    enabled = !hold,
                    interactionSource = null,
                    indication = null,
                    onClick = ::toggle,
                ).clearAndSetSemantics { },
            )
            if (!controlsBelow) controls(Modifier.align(Alignment.BottomCenter))
        }
        if (controlsBelow) controls(Modifier)
    }
}
