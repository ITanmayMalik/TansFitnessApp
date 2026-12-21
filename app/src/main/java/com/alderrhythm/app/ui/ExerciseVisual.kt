package com.alderrhythm.app.ui

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alderrhythm.app.media.ExerciseMedia
import com.alderrhythm.app.media.MediaCatalog
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Volatile
private var cachedCatalog: MediaCatalog? = null
private val catalogLock = Any()
private data class MediaLoad(val catalog: MediaCatalog? = null, val failed: Boolean = false)

private val thumbnailCache = LruCache<String, ImageBitmap>(72)
private val fullFrameCache = LruCache<String, ImageBitmap>(24)

@Composable
private fun rememberMediaLoad(): State<MediaLoad> {
    val assets = LocalContext.current.applicationContext.assets
    return produceState(MediaLoad(cachedCatalog), assets) {
        value = withContext(Dispatchers.IO) {
            try {
                val catalog = cachedCatalog ?: synchronized(catalogLock) {
                    cachedCatalog ?: assets.open(MediaCatalog.ASSET_PATH).use(MediaCatalog::read)
                        .also { cachedCatalog = it }
                }
                MediaLoad(catalog)
            } catch (_: IOException) {
                MediaLoad(failed = true)
            } catch (_: IllegalArgumentException) {
                MediaLoad(failed = true)
            }
        }
    }
}

@Composable
internal fun rememberMediaCatalog(): State<MediaCatalog?> {
    val load = rememberMediaLoad()
    return remember(load) { derivedStateOf { load.value.catalog } }
}

private fun readImage(assets: AssetManager, path: String, limit: Int): ImageBitmap? {
    val cache = if (limit <= 200) thumbnailCache else fullFrameCache
    val key = "$path@$limit"
    synchronized(cache) {
        cache.get(key)?.let { return it }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > limit || bounds.outHeight / sample > limit) sample *= 2
    val decoded = assets.open(path).use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }
    if (decoded != null) {
        synchronized(cache) { cache.put(key, decoded) }
    }
    return decoded
}

private fun playbackSequence(media: ExerciseMedia, count: Int): List<Int> {
    if (count <= 1) return listOf(0)
    if (media.loopMode == "pingpong" && count > 2) {
        return (0 until count).toList() + (count - 2 downTo 1).toList()
    }
    return (0 until count).toList()
}

private fun smoothStep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

@Composable
internal fun rememberResumedState(): Boolean {
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return resumed
}

@Composable
internal fun rememberLoadedMediaFrames(media: ExerciseMedia, limit: Int): List<ImageBitmap>? {
    val assets = LocalContext.current.applicationContext.assets
    val frames by produceState<List<ImageBitmap>?>(null, media, limit) {
        value = withContext(Dispatchers.IO) {
            try {
                media.frames.map { readImage(assets, it, limit) ?: throw IOException("Image unavailable") }
            } catch (_: IOException) {
                emptyList()
            }
        }
    }
    return frames
}

/** Smooth continuous alpha-blended studio motion player for 4-frame exercise loops. */
@Composable
internal fun PhotorealMotionStage(
    media: ExerciseMedia,
    exerciseName: String,
    playing: Boolean,
    frameIndexOverride: Int?,
    modifier: Modifier = Modifier,
    limit: Int = 600,
    contentScale: ContentScale = ContentScale.Crop,
    onFrameChanged: (Int) -> Unit = {},
    onLoadedState: (Boolean) -> Unit = {},
) {
    val frames = rememberLoadedMediaFrames(media, limit)
    val loaded = frames != null && frames.isNotEmpty()
    LaunchedEffect(loaded) { onLoadedState(loaded) }

    val resumed = rememberResumedState()
    var visible by remember(media) { mutableStateOf(true) }
    val count = frames?.size ?: 0
    val seq = remember(media, count) { playbackSequence(media, count) }

    var phase by remember(media) { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, resumed, visible, seq, media.frameDurationMs, frameIndexOverride) {
        if (frameIndexOverride != null && !playing) {
            val pos = seq.indexOf(frameIndexOverride.coerceIn(0, (count - 1).coerceAtLeast(0)))
            if (pos >= 0) phase = pos.toFloat()
            return@LaunchedEffect
        }
        if (!playing || !resumed || !visible || seq.size <= 1) return@LaunchedEffect
        val stepMs = media.frameDurationMs.coerceIn(150, 2000).toFloat()
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dtMs = ((ns - lastNs) / 1_000_000f).coerceIn(0f, 100f)
                    phase = (phase + dtMs / stepMs) % seq.size.toFloat()
                }
                lastNs = ns
            }
        }
    }

    val currIdx: Int
    val nextIdx: Int
    val blend: Float
    if (count > 0) {
        if (!playing && frameIndexOverride != null) {
            currIdx = frameIndexOverride.coerceIn(0, count - 1)
            nextIdx = currIdx
            blend = 0f
        } else {
            val pos = phase.toInt().coerceIn(0, seq.lastIndex)
            val nextPos = (pos + 1) % seq.size
            val frac = (phase - pos).coerceIn(0f, 1f)
            currIdx = seq[pos]
            nextIdx = seq[nextPos]
            blend = smoothStep(frac)
        }
    } else {
        currIdx = 0
        nextIdx = 0
        blend = 0f
    }

    LaunchedEffect(currIdx) {
        if (count > 0) onFrameChanged(currIdx)
    }

    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            val bounds = coords.boundsInWindow()
            visible = bounds.bottom > 0 && bounds.top < coords.findRootCoordinates().size.height
        },
        contentAlignment = Alignment.Center,
    ) {
        val bitmaps = frames
        if (bitmaps != null && bitmaps.isNotEmpty()) {
            val desc = "$exerciseName, ${media.frameLabels.getOrElse(currIdx) { "Frame ${currIdx + 1}" }}"
            Image(
                bitmap = bitmaps[currIdx],
                contentDescription = desc,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
            if (nextIdx != currIdx && blend > 0.005f) {
                Image(
                    bitmap = bitmaps[nextIdx],
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = blend },
                    contentScale = contentScale,
                )
            }
        }
    }
}

/** Lightweight cached studio thumbnail with optional smooth looping preview. */
@Composable
internal fun PhotorealThumbnail(
    media: ExerciseMedia,
    exerciseName: String,
    animate: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    onLoadedState: (Boolean) -> Unit = {},
) {
    val moving = animate && !reducedMotion && media.frames.size > 1
    if (moving) {
        PhotorealMotionStage(
            media = media,
            exerciseName = exerciseName,
            playing = true,
            frameIndexOverride = null,
            modifier = modifier,
            limit = 160,
            contentScale = ContentScale.Crop,
            onLoadedState = onLoadedState,
        )
    } else {
        val assets = LocalContext.current.applicationContext.assets
        val pickIndex = if (media.frames.size >= 3) 2 else 0
        val path = media.frames[pickIndex]
        val bitmap by produceState<ImageBitmap?>(null, path) {
            value = withContext(Dispatchers.IO) {
                try { readImage(assets, path, 160) } catch (_: IOException) { null }
            }
        }
        LaunchedEffect(bitmap != null) { onLoadedState(bitmap != null) }
        val img = bitmap
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = "Preview of $exerciseName",
                modifier = modifier.semantics { contentDescription = "Preview of $exerciseName" },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseVisual(
    exerciseId: String,
    exerciseName: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    autoPlay: Boolean = false,
) {
    key(exerciseId) {
        ExerciseVisualContent(exerciseId, exerciseName, modifier, compact, autoPlay)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseVisualContent(
    exerciseId: String,
    exerciseName: String,
    modifier: Modifier,
    compact: Boolean,
    autoPlay: Boolean,
) {
    val load by rememberMediaLoad()
    val media = load.catalog?.find(exerciseId)
    var frame by remember(exerciseId) { mutableIntStateOf(0) }
    var manualOverride by remember(exerciseId) { mutableStateOf<Int?>(null) }
    var playing by remember(exerciseId, autoPlay) { mutableStateOf(autoPlay) }
    val count = media?.frames?.size ?: 0

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                load.failed -> {
                    Text("Illustrations could not be loaded", style = MaterialTheme.typography.titleSmall)
                    Text("Reopen the exercise to try again.", style = MaterialTheme.typography.bodySmall)
                }
                load.catalog == null -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Loading demo...", style = MaterialTheme.typography.bodySmall)
                }
                media == null -> {
                    Text("Visual unavailable for this exercise", style = MaterialTheme.typography.titleSmall)
                    Text("A matching demo is still needed. Follow the written instructions.", style = MaterialTheme.typography.bodySmall)
                }
                else -> {
                    Text(
                        if (media.frames.size > 1) "Studio demo" else "Position illustration",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Box(
                        Modifier.fillMaxWidth().height(if (compact) 200.dp else 300.dp)
                            .clip(RoundedCornerShape(14.dp)).background(Color(0xFFECEAE6)),
                        contentAlignment = Alignment.Center,
                    ) {
                        PhotorealMotionStage(
                            media = media,
                            exerciseName = exerciseName,
                            playing = playing,
                            frameIndexOverride = manualOverride,
                            modifier = Modifier.fillMaxSize(),
                            onFrameChanged = { frame = it },
                        )
                    }
                    if (count > 0) {
                        Text(
                            "${media.frameLabels[frame.coerceIn(0, count - 1)]} · ${frame + 1}/$count",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (count > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(
                                onClick = {
                                    playing = false
                                    val next = (frame - 1 + count) % count
                                    frame = next
                                    manualOverride = next
                                },
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Previous pose" },
                            ) { Text("Previous") }
                            FilledTonalButton(
                                onClick = {
                                    playing = !playing
                                    if (playing) manualOverride = null else manualOverride = frame
                                },
                                modifier = Modifier.heightIn(min = 48.dp).semantics {
                                    contentDescription = if (playing) "Pause demo" else "Play demo"
                                },
                            ) { Text(if (playing) "Pause" else "Play") }
                            TextButton(
                                onClick = {
                                    playing = false
                                    val next = (frame + 1) % count
                                    frame = next
                                    manualOverride = next
                                },
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Next pose" },
                            ) { Text("Next") }
                        }
                    }
                    Text(
                        if (media.generated) "AI-generated studio motion frames. Follow the written instructions."
                        else "Follow the written instructions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExerciseThumbnail(exerciseId: String, exerciseName: String, modifier: Modifier = Modifier) {
    val catalog by rememberMediaCatalog()
    val media = catalog?.find(exerciseId)
    Surface(modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        if (media != null) {
            PhotorealThumbnail(
                media = media,
                exerciseName = exerciseName,
                animate = false,
                reducedMotion = true,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(contentAlignment = Alignment.Center) { RhythmIcon(RhythmSymbol.BOOK) }
        }
    }
}
