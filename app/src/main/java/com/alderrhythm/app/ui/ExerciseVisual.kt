package com.alderrhythm.app.ui

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import com.alderrhythm.app.media.MediaCatalog
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Volatile
private var cachedCatalog: MediaCatalog? = null
private val catalogLock = Any()
private data class MediaLoad(val catalog: MediaCatalog? = null, val failed: Boolean = false)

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
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > limit || bounds.outHeight / sample > limit) sample *= 2
    return assets.open(path).use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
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
    val assets = LocalContext.current.applicationContext.assets
    var frame by remember(exerciseId) { mutableIntStateOf(0) }
    var playing by remember(exerciseId, autoPlay) { mutableStateOf(autoPlay) }
    var visible by remember(exerciseId) { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val images by produceState<List<ImageBitmap>?>(null, media) {
        value = null
        if (media != null) value = withContext(Dispatchers.IO) {
            try {
                media.frames.map { readImage(assets, it, 800) ?: throw IOException("Image unavailable") }
            } catch (_: IOException) {
                emptyList()
            }
        }
    }
    val count = images?.size ?: 0
    LaunchedEffect(playing, resumed, visible, count) {
        while (playing && resumed && visible && count > 1) {
            delay(1800)
            frame = (frame + 1) % count
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth().onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            visible = bounds.bottom > 0 && bounds.top < coordinates.findRootCoordinates().size.height
        },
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
                    Text("Loading illustrations…", style = MaterialTheme.typography.bodySmall)
                }
                media == null -> {
                    Text("Visual unavailable for this exercise", style = MaterialTheme.typography.titleSmall)
                    Text("A matching illustration is still needed. Follow the written instructions.", style = MaterialTheme.typography.bodySmall)
                }
                else -> {
                    Text(
                        if (media.frames.size > 1) "Pose sequence" else "Position illustration",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Box(
                        Modifier.fillMaxWidth().height(if (compact) 180.dp else 280.dp)
                            .clip(RoundedCornerShape(14.dp)).background(Color(0xFF111216)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val loaded = images
                        if (loaded == null) {
                            CircularProgressIndicator(color = Color(0xFFFFAFCD))
                        } else if (loaded.isEmpty()) {
                            Text("Image could not be loaded", color = Color.White, modifier = Modifier.padding(16.dp))
                        } else {
                            Crossfade(frame.coerceIn(loaded.indices), animationSpec = tween(350), label = "Exercise pose") { index ->
                                Image(
                                    loaded[index],
                                    contentDescription = "$exerciseName · ${media.frameLabels[index]}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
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
                                onClick = { playing = false; frame = (frame - 1 + count) % count },
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Previous pose" },
                            ) { Text("Previous") }
                            FilledTonalButton(
                                onClick = { playing = !playing },
                                modifier = Modifier.heightIn(min = 48.dp).semantics {
                                    contentDescription = if (playing) "Pause pose crossfade" else "Play pose crossfade"
                                },
                            ) { Text(if (playing) "Pause" else "Play") }
                            TextButton(
                                onClick = { playing = false; frame = (frame + 1) % count },
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Next pose" },
                            ) { Text("Next") }
                        }
                    }
                    Text(
                        if (media.generated) "AI-generated illustrations. Follow the written instructions."
                        else "Follow the written instructions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(media.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun ExerciseThumbnail(exerciseId: String, exerciseName: String, modifier: Modifier = Modifier) {
    val catalog by rememberMediaCatalog()
    val path = catalog?.find(exerciseId)?.frames?.firstOrNull()
    val assets = LocalContext.current.applicationContext.assets
    val bitmap by produceState<ImageBitmap?>(null, path) {
        value = null
        if (path != null) value = withContext(Dispatchers.IO) {
            try { readImage(assets, path, 160) } catch (_: IOException) { null }
        }
    }
    Surface(modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = null, modifier = Modifier.fillMaxSize().background(Color(0xFF111216)), contentScale = ContentScale.Fit)
        } else {
            Box(contentAlignment = Alignment.Center) { RhythmIcon(RhythmSymbol.BOOK) }
        }
    }
}
