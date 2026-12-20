package com.alderrhythm.app.ui

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.PixelCopy
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.core.content.FileProvider
import com.alderrhythm.app.R
import com.alderrhythm.app.domain.*
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val WIDTH = 1000
private val ink = Color.rgb(32, 23, 47)
private val rose = Color.rgb(190, 31, 76)

private fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

internal suspend fun captureRouteMap(context: Context, bounds: ComposeRect): Bitmap? {
    val window = context.activity()?.window ?: return null
    val view = window.decorView
    val rect = Rect(
        bounds.left.roundToInt().coerceIn(0, view.width),
        bounds.top.roundToInt().coerceIn(0, view.height),
        bounds.right.roundToInt().coerceIn(0, view.width),
        bounds.bottom.roundToInt().coerceIn(0, view.height),
    )
    if (rect.width() < 2 || rect.height() < 2) return null
    val bitmap = Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { result ->
        try {
            PixelCopy.request(window, rect, bitmap, { status ->
                if (result.isActive) result.resume(bitmap.takeIf { status == PixelCopy.SUCCESS })
            }, Handler(Looper.getMainLooper()))
        } catch (_: IllegalArgumentException) {
            result.resume(null)
        }
    }
}

internal suspend fun shareWorkoutImage(context: Context, workout: Workout, points: Int) {
    val rows = workout.sets.groupBy(SetLog::slot).values.map { logs ->
        "${logs.first().exercise.name}  ·  ${logs.size} ${if (logs.size == 1) "set" else "sets"}"
    }
    val date = Instant.ofEpochMilli(workout.finishedAt ?: workout.startedAt)
        .atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    val setCount = "${workout.sets.size} ${if (workout.sets.size == 1) "set" else "sets"}"
    val metrics = "${workout.activeMinutes()} min  ·  $setCount  ·  $points points"
    shareFitnessImage(context, "workout-summary") {
        val layouts = rows.map { layout(it, 28f) }
        val height = 328 + layouts.sumOf { it.height + 14 }
        createCard(context, workout.plan.title, metrics, date, height) { canvas ->
            var y = 270f
            layouts.forEach {
                drawLayout(canvas, it, y)
                y += it.height + 14f
            }
        }
    }
}

internal suspend fun shareRouteImage(context: Context, route: GpsSession, captured: Bitmap?) {
    val metrics = "${"%.2f".format(route.distanceMeters / 1000)} km  ·  ${formatClock(route.durationSeconds)}"
    shareFitnessImage(context, "route-map") {
        createCard(context, route.title, metrics, "Recorded route", 842) { canvas ->
            val map = Rect(54, 267, WIDTH - 54, 788)
            if (captured != null) {
                val scale = minOf(map.width().toFloat() / captured.width, map.height().toFloat() / captured.height)
                val width = (captured.width * scale).roundToInt()
                val height = (captured.height * scale).roundToInt()
                val left = map.centerX() - width / 2
                val top = map.centerY() - height / 2
                canvas.drawBitmap(captured, null, Rect(left, top, left + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG))
            } else {
                drawOfflineRoute(canvas, route.points, map)
            }
        }
    }
}

private suspend fun shareFitnessImage(context: Context, name: String, render: () -> Bitmap) {
    val uri = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "share-images")
        check(directory.isDirectory || directory.mkdirs()) { "Could not prepare the image." }
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        directory.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach(File::delete)
        val file = File.createTempFile(name, ".png", directory)
        val bitmap = render()
        try {
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
        FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("Fitness recap", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share image"))
}

private fun createCard(
    context: Context, title: String, metrics: String, caption: String, baseHeight: Int,
    content: (Canvas) -> Unit,
): Bitmap {
    val heading = layout(title, 51f, bold = true)
    val extra = (heading.height - 66).coerceAtLeast(0)
    return Bitmap.createBitmap(WIDTH, baseHeight + extra, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(255, 245, 249))
        drawLayout(canvas, layout(context.getString(R.string.app_name), 24f, bold = true, color = rose), 44f)
        drawLayout(canvas, heading, 88f)
        drawLayout(canvas, layout(metrics, 32f, bold = true), 165f + extra)
        drawLayout(canvas, layout(caption, 25f), 217f + extra)
        canvas.translate(0f, extra.toFloat())
        content(canvas)
    }
}

private fun layout(text: String, size: Float, bold: Boolean = false, color: Int = ink): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, WIDTH - 108)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
}

private fun drawLayout(canvas: Canvas, text: StaticLayout, y: Float) {
    canvas.save()
    canvas.translate(54f, y)
    text.draw(canvas)
    canvas.restore()
}

private fun drawOfflineRoute(canvas: Canvas, points: List<GpsPoint>, rect: Rect) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    canvas.drawRoundRect(rect.left.toFloat(), rect.top.toFloat(), rect.right.toFloat(), rect.bottom.toFloat(), 26f, 26f, paint)
    if (points.isEmpty()) return
    val minLat = points.minOf { it.lat }
    val minLon = points.minOf { it.lon }
    val dy = points.maxOf { it.lat } - minLat
    val dx = points.maxOf { it.lon } - minLon
    val longitudeScale = cos(Math.toRadians(minLat + dy / 2))
    val scale = minOf(
        rect.width() * 0.82 / (dx * longitudeScale).coerceAtLeast(1e-6),
        rect.height() * 0.78 / dy.coerceAtLeast(1e-6),
    )
    val path = Path()
    val coordinates = points.map { point ->
        (rect.centerX() + (point.lon - minLon - dx / 2) * longitudeScale * scale).toFloat() to
            (rect.centerY() - (point.lat - minLat - dy / 2) * scale).toFloat()
    }
    coordinates.forEachIndexed { index, (x, y) ->
        if (index == 0 || points[index].startsSegment) path.moveTo(x, y) else path.lineTo(x, y)
    }
    paint.color = rose
    paint.strokeWidth = 9f
    paint.strokeJoin = Paint.Join.ROUND
    paint.strokeCap = Paint.Cap.ROUND
    paint.style = Paint.Style.STROKE
    canvas.drawPath(path, paint)
    paint.style = Paint.Style.FILL
    val (x, y) = coordinates.last()
    canvas.drawCircle(x, y, 12f, paint)
}
