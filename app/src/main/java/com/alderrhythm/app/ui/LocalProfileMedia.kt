package com.alderrhythm.app.ui

import android.content.Context
import android.content.ContentResolver
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alderrhythm.app.R
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ProfileAvatar(photo: String?, modifier: Modifier = Modifier) {
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photo) {
        value = withContext(Dispatchers.Default) {
            photo?.let {
                runCatching {
                    val bytes = Base64.decode(it, Base64.DEFAULT)
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    if (options.outWidth !in 1..800 || options.outHeight !in 1..800) null
                    else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    val display = image
    val shape = modifier.clip(CircleShape)
    if (display != null) {
        Image(display, "Profile picture", shape, contentScale = ContentScale.Crop)
    } else {
        androidx.compose.foundation.layout.Box(shape) {
            Image(painterResource(R.drawable.ic_tans_bg), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Image(painterResource(R.drawable.ic_tans_mark), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
    }
}

internal suspend fun importProfilePhoto(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val limit = 384.0 / max(info.size.width, info.size.height).coerceAtLeast(384)
                decoder.setTargetSize((info.size.width * limit).toInt().coerceAtLeast(1), (info.size.height * limit).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            var sample = 1
            while (max(options.outWidth, options.outHeight) / sample > 384) sample *= 2
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } ?: return@runCatching null
        try {
            val output = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 83, output))
            Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        } finally {
            bitmap.recycle()
        }
    }.getOrNull()
}

private fun Context.musicSettings() = getSharedPreferences("local_workout_music", Context.MODE_PRIVATE)

private fun ContentResolver.releaseMusicAccess(uri: String?) {
    if (uri == null) return
    runCatching { releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
}

@Composable
internal fun WorkoutMusicPicker() {
    val context = LocalContext.current
    val settings = remember(context) { context.musicSettings() }
    var name by remember { mutableStateOf(settings.getString("name", null)) }
    var error by remember { mutableStateOf(false) }
    val localAudioPicker = remember {
        object : ActivityResultContracts.OpenDocument() {
            override fun createIntent(context: Context, input: Array<String>): Intent =
                super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }
    }
    val picker = rememberLauncherForActivityResult(localAudioPicker) { uri ->
        if (uri != null) {
            val saved = runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val title = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                }.getOrNull() ?: "Local audio"
                val oldUri = settings.getString("uri", null)
                settings.edit().putString("uri", uri.toString()).putString("name", title).apply()
                if (oldUri != uri.toString()) context.contentResolver.releaseMusicAccess(oldUri)
                name = title
            }
            error = saved.isFailure
        }
    }
    Text(name ?: "Choose an audio file to play during workouts.", style = MaterialTheme.typography.bodyMedium)
    if (error) Text("The audio file could not be opened.", color = MaterialTheme.colorScheme.error)
    OutlinedButton(
        onClick = { picker.launch(arrayOf("audio/*")) }, modifier = Modifier.heightIn(min = 48.dp),
    ) { Text(if (name == null) "Choose music" else "Change music") }
    if (name != null) TextButton(
        onClick = {
            val oldUri = settings.getString("uri", null)
            settings.edit().remove("uri").remove("name").apply()
            context.contentResolver.releaseMusicAccess(oldUri)
            name = null
        },
        modifier = Modifier.heightIn(min = 48.dp),
    ) { Text("Remove music") }
}

@Composable
internal fun WorkoutMusicControls(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val uri = remember(context) { context.musicSettings().getString("uri", null)?.let(Uri::parse) } ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var player by remember(uri) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(uri) { mutableStateOf(false) }
    var error by remember(uri) { mutableStateOf(false) }

    DisposableEffect(uri, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                player?.let { if (it.isPlaying) it.pause() }
                playing = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player?.release()
        }
    }
    TextButton(
        onClick = {
            if (playing) {
                player?.pause()
                playing = false
            } else if (player != null) {
                player?.start()
                playing = true
            } else {
                val created = runCatching { MediaPlayer.create(context, uri) }.getOrNull()
                if (created == null) error = true else {
                    created.isLooping = true
                    created.start()
                    player = created
                    playing = true
                }
            }
        },
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(if (playing) "Pause music" else "Play music") }
    if (error) Text("Pick a new audio file in Profile.", color = MaterialTheme.colorScheme.error)
}
