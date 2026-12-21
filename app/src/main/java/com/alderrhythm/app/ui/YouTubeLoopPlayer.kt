package com.alderrhythm.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alderrhythm.app.media.ExerciseVideoDemo
import com.alderrhythm.app.media.VideoDemoCatalog
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Volatile
private var cachedVideoCatalog: VideoDemoCatalog? = null
private val videoCatalogLock = Any()

@Composable
internal fun rememberVideoDemoCatalog(): State<VideoDemoCatalog?> {
    val assets = LocalContext.current.applicationContext.assets
    val state = produceState(cachedVideoCatalog, assets) {
        value = withContext(Dispatchers.IO) {
            try {
                cachedVideoCatalog ?: synchronized(videoCatalogLock) {
                    cachedVideoCatalog ?: assets.open(VideoDemoCatalog.ASSET_PATH)
                        .use(VideoDemoCatalog::read)
                        .also { cachedVideoCatalog = it }
                }
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
    return remember(state) { derivedStateOf { state.value } }
}

internal fun isNetworkAvailable(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } catch (_: SecurityException) {
        false
    } catch (_: Exception) {
        false
    }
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
            function onYouTubeIframeAPIReady() {
              ytPlayer = new YT.Player('player', {
                videoId: '$safeId',
                playerVars: {
                  start: $start,
                  end: $end,
                  autoplay: 1,
                  mute: 1,
                  controls: 1,
                  playsinline: 1,
                  modestbranding: 1,
                  rel: 0,
                  fs: 0,
                  iv_load_policy: 3
                },
                events: {
                  onReady: function(e) {
                    e.target.mute();
                    e.target.seekTo($start, true);
                    e.target.playVideo();
                  },
                  onStateChange: function(e) {
                    if (e.data === YT.PlayerState.ENDED) {
                      e.target.seekTo($start, true);
                      e.target.playVideo();
                    }
                  },
                  onError: function() {
                    if (window.AndroidBridge && window.AndroidBridge.onVideoError) {
                      window.AndroidBridge.onVideoError();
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

private class YouTubeErrorBridge(private val onError: () -> Unit) {
    @android.webkit.JavascriptInterface
    fun onVideoError() {
        onError()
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
    val context = LocalContext.current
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
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }
                    addJavascriptInterface(
                        YouTubeErrorBridge { post(onUnavailable) },
                        "AndroidBridge",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                post(onUnavailable)
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?,
                        ) {
                            if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                post(onUnavailable)
                            }
                        }
                    }
                    webViewHolder[0] = this
                    loadDataWithBaseURL(
                        "https://www.youtube-nocookie.com",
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
