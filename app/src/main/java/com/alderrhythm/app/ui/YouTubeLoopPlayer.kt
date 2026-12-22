package com.alderrhythm.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alderrhythm.app.media.ExerciseVideoDemo
import com.alderrhythm.app.media.VideoDemoCatalog
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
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

private fun decodeSampled(file: File, maxDim: Int = 240): ImageBitmap? {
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

private fun fetchYouTubeThumb(context: Context, videoId: String): ImageBitmap? {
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
            val conn = (URL("https://i.ytimg.com/vi/$safeId/mqdefault.jpg").openConnection() as HttpURLConnection).apply {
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
        initialValue = synchronized(ytThumbCache) { ytThumbCache.get(demo.videoId) },
        key1 = demo.videoId,
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { fetchYouTubeThumb(context, demo.videoId) }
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

private const val EMBED_ORIGIN = "https://alderrhythm.app"

private fun formatClipSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

private fun buildYouTubeLoopHtml(demo: ExerciseVideoDemo): String {
    val safeId = demo.videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    val start = demo.startSec.coerceAtLeast(0)
    val end = demo.endSec.coerceAtLeast(start + 1)
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <meta name="referrer" content="strict-origin-when-cross-origin" />
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #111318; overflow: hidden; }
            #player, #player iframe { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; pointer-events: none; }
          </style>
        </head>
        <body>
          <div id="player"></div>
          <script>
            var tag = document.createElement('script');
            tag.src = 'https://www.youtube.com/iframe_api';
            var first = document.getElementsByTagName('script')[0];
            first.parentNode.insertBefore(tag, first);
            var ytPlayer = null;
            var loopTimer = null;
            var startSec = $start;
            var endSec = $end;
            var clipLen = Math.max(1, endSec - startSec);

            function reportProgress(playing) {
              if (!window.AndroidBridge || !window.AndroidBridge.onProgress) return;
              var cur = startSec;
              try {
                if (ytPlayer && ytPlayer.getCurrentTime) cur = ytPlayer.getCurrentTime();
              } catch (err) {}
              var elapsed = Math.max(0, Math.min(clipLen, cur - startSec));
              window.AndroidBridge.onProgress(Math.round(elapsed * 1000), Math.round(clipLen * 1000), !!playing);
            }

            window.toggleLoopPlay = function() {
              if (!ytPlayer || !ytPlayer.getPlayerState) return;
              try {
                var st = ytPlayer.getPlayerState();
                if (st === YT.PlayerState.PLAYING) {
                  ytPlayer.pauseVideo();
                  reportProgress(false);
                } else {
                  var cur = ytPlayer.getCurrentTime ? ytPlayer.getCurrentTime() : startSec;
                  if (cur >= endSec - 0.3 || cur < startSec - 0.4) {
                    ytPlayer.seekTo(startSec, true);
                  }
                  ytPlayer.playVideo();
                  reportProgress(true);
                }
              } catch (err) {}
            };

            window.restartLoop = function() {
              if (!ytPlayer || !ytPlayer.seekTo) return;
              try {
                ytPlayer.seekTo(startSec, true);
                ytPlayer.playVideo();
                reportProgress(true);
              } catch (err) {}
            };

            function startLoopGuard() {
              if (loopTimer) clearInterval(loopTimer);
              loopTimer = setInterval(function() {
                if (!ytPlayer || !ytPlayer.getPlayerState || !ytPlayer.getCurrentTime) return;
                try {
                  var st = ytPlayer.getPlayerState();
                  var isPlaying = (st === YT.PlayerState.PLAYING);
                  if (isPlaying) {
                    var t = ytPlayer.getCurrentTime();
                    if (t >= endSec - 0.22 || t < startSec - 0.5) {
                      ytPlayer.seekTo(startSec, true);
                    }
                  }
                  reportProgress(isPlaying);
                } catch (err) {}
              }, 100);
            }

            function onYouTubeIframeAPIReady() {
              ytPlayer = new YT.Player('player', {
                videoId: '$safeId',
                playerVars: {
                  start: startSec,
                  end: endSec,
                  autoplay: 1,
                  mute: 1,
                  controls: 0,
                  disablekb: 1,
                  playsinline: 1,
                  modestbranding: 1,
                  rel: 0,
                  fs: 0,
                  iv_load_policy: 3,
                  cc_load_policy: 0,
                  origin: '$EMBED_ORIGIN',
                  widget_referrer: '$EMBED_ORIGIN'
                },
                events: {
                  onReady: function(e) {
                    e.target.mute();
                    e.target.seekTo(startSec, true);
                    e.target.playVideo();
                    reportProgress(true);
                    startLoopGuard();
                  },
                  onStateChange: function(e) {
                    if (e.data === YT.PlayerState.ENDED) {
                      e.target.seekTo(startSec, true);
                      e.target.playVideo();
                      reportProgress(true);
                    } else if (e.data === YT.PlayerState.PLAYING) {
                      reportProgress(true);
                    } else if (e.data === YT.PlayerState.PAUSED) {
                      reportProgress(false);
                    }
                  },
                  onError: function(e) {
                    if (window.AndroidBridge && window.AndroidBridge.onVideoError) {
                      window.AndroidBridge.onVideoError(e ? e.data : -1);
                    }
                  }
                }
              });
            }
          </script>
        </body>
        </html>
    """.trimIndent()
}

private class YouTubePlayerBridge(
    private val onError: (Int) -> Unit,
    private val onProgressUpdate: (elapsedMs: Int, durationMs: Int, playing: Boolean) -> Unit,
) {
    @android.webkit.JavascriptInterface
    fun onVideoError(code: Int) {
        onError(code)
    }

    @android.webkit.JavascriptInterface
    fun onProgress(elapsedMs: Int, durationMs: Int, playing: Boolean) {
        onProgressUpdate(elapsedMs, durationMs, playing)
    }
}

/** Official YouTube IFrame API loop embed strictly clipped to [startSec, endSec] with custom progress bar. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun YouTubeLoopPlayer(
    demo: ExerciseVideoDemo,
    modifier: Modifier = Modifier,
    onUnavailable: () -> Unit = {},
) {
    val owner = LocalLifecycleOwner.current
    val clipDurationSec = (demo.endSec - demo.startSec).coerceAtLeast(1)
    val webViewHolder = remember(demo.videoId, demo.startSec, demo.endSec) { arrayOfNulls<WebView>(1) }
    var elapsedMs by remember(demo.videoId, demo.startSec, demo.endSec) { mutableIntStateOf(0) }
    var totalMs by remember(demo.videoId, demo.startSec, demo.endSec) { mutableIntStateOf(clipDurationSec * 1000) }
    var isPlaying by remember(demo.videoId, demo.startSec, demo.endSec) { mutableStateOf(true) }
    var userPaused by remember(demo.videoId, demo.startSec, demo.endSec) { mutableStateOf(false) }

    DisposableEffect(owner, demo.videoId, demo.startSec, demo.endSec) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewHolder[0] ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> wv.onPause()
                Lifecycle.Event.ON_RESUME -> wv.onResume()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            webViewHolder[0]?.let { wv ->
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
            webViewHolder[0] = null
        }
    }

    Box(modifier.background(Color(0xFF111318))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.parseColor("#111318"))
                    isClickable = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    webChromeClient = WebChromeClient()
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        cacheMode = WebSettings.LOAD_DEFAULT
                        userAgentString = userAgentString.replace("; wv", "")
                    }
                    addJavascriptInterface(
                        YouTubePlayerBridge(
                            onError = { code ->
                                android.util.Log.w("YouTubeLoopPlayer", "Embed error $code for ${demo.videoId}")
                                post(onUnavailable)
                            },
                            onProgressUpdate = { eMs, dMs, playing ->
                                post {
                                    totalMs = dMs.coerceAtLeast(1000)
                                    elapsedMs = eMs.coerceIn(0, totalMs)
                                    isPlaying = playing
                                    if (playing) userPaused = false
                                }
                            },
                        ),
                        "AndroidBridge",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                android.util.Log.w("YouTubeLoopPlayer", "Main frame error: ${error?.description}")
                                post(onUnavailable)
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?,
                        ) {
                            if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                android.util.Log.w("YouTubeLoopPlayer", "HTTP ${errorResponse?.statusCode} for ${demo.videoId}")
                                post(onUnavailable)
                            }
                        }
                    }
                    webViewHolder[0] = this
                    loadDataWithBaseURL(
                        EMBED_ORIGIN,
                        buildYouTubeLoopHtml(demo),
                        "text/html",
                        "utf-8",
                        null,
                    )
                }
            },
            update = { /* Keep loaded player alive without reloading */ },
        )

        // Transparent Compose tap overlay prevents waking YouTube's full-length scrub bar.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (isPlaying) "Pause video clip" else "Play video clip",
                ) {
                    userPaused = isPlaying
                    webViewHolder[0]?.evaluateJavascript("window.toggleLoopPlay && window.toggleLoopPlay()", null)
                }
                .semantics {
                    contentDescription = if (isPlaying) "Pause ${demo.title} clip" else "Play ${demo.title} clip"
                },
        )

        if (userPaused) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0x99111318)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    color = Color(0xD9111318),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        RhythmIcon(RhythmSymbol.PLAY, Modifier.size(26.dp), tint = Color.White)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEB111318), Color(0xF5111318))))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RhythmIcon(
                        if (isPlaying) RhythmSymbol.PAUSE else RhythmSymbol.PLAY,
                        Modifier.size(12.dp),
                        tint = Color.White,
                    )
                    Text(
                        "${formatClipSeconds(elapsedMs / 1000)} / ${formatClipSeconds(totalMs / 1000)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
                Text(
                    "Clip · ${demo.channel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xE0FFFFFF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            LinearProgressIndicator(
                progress = { (elapsedMs.toFloat() / totalMs.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = Color.White,
                trackColor = Color(0x55FFFFFF),
            )
        }
    }
}
