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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
private val ytThumbCache = LruCache<String, ImageBitmap>(96)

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
    val safeId = videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    val dir = File(context.cacheDir, "yt_thumbs")
    if (!dir.exists()) dir.mkdirs()
    val diskFile = File(dir, "$safeId.jpg")
    if (diskFile.isFile && diskFile.length() > 512) {
        decodeSampled(diskFile)?.let { bmp ->
            synchronized(ytThumbCache) { ytThumbCache.put(videoId, bmp) }
            return bmp
        }
    }
    return try {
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
            #player { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; }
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

            function startLoopGuard() {
              if (loopTimer) clearInterval(loopTimer);
              loopTimer = setInterval(function() {
                if (!ytPlayer || !ytPlayer.getPlayerState || !ytPlayer.getCurrentTime) return;
                try {
                  var st = ytPlayer.getPlayerState();
                  if (st === YT.PlayerState.PLAYING) {
                    var t = ytPlayer.getCurrentTime();
                    if (t >= endSec - 0.25 || t < startSec - 0.5) {
                      ytPlayer.seekTo(startSec, true);
                    }
                  }
                } catch (err) {}
              }, 220);
            }

            function onYouTubeIframeAPIReady() {
              ytPlayer = new YT.Player('player', {
                videoId: '$safeId',
                playerVars: {
                  start: startSec,
                  autoplay: 1,
                  mute: 1,
                  controls: 1,
                  playsinline: 1,
                  modestbranding: 1,
                  rel: 0,
                  fs: 0,
                  iv_load_policy: 3,
                  origin: '$EMBED_ORIGIN',
                  widget_referrer: '$EMBED_ORIGIN'
                },
                events: {
                  onReady: function(e) {
                    e.target.mute();
                    e.target.seekTo(startSec, true);
                    e.target.playVideo();
                    startLoopGuard();
                  },
                  onStateChange: function(e) {
                    if (e.data === YT.PlayerState.ENDED) {
                      e.target.seekTo(startSec, true);
                      e.target.playVideo();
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

private class YouTubeErrorBridge(private val onError: (Int) -> Unit) {
    @android.webkit.JavascriptInterface
    fun onVideoError(code: Int) {
        onError(code)
    }
}

/** Official YouTube IFrame API loop embed constrained to [startSec, endSec]. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun YouTubeLoopPlayer(
    demo: ExerciseVideoDemo,
    modifier: Modifier = Modifier,
    onUnavailable: () -> Unit = {},
) {
    val owner = LocalLifecycleOwner.current
    val webViewHolder = remember(demo.videoId) { arrayOfNulls<WebView>(1) }

    DisposableEffect(owner, demo.videoId) {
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
                        YouTubeErrorBridge { code ->
                            android.util.Log.w("YouTubeLoopPlayer", "Embed error $code for ${demo.videoId}")
                            post(onUnavailable)
                        },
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
        Surface(
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            shape = RoundedCornerShape(999.dp),
            color = Color(0xCC111318),
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "YouTube demo · ${demo.channel} (${demo.startSec}s-${demo.endSec}s loop)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
