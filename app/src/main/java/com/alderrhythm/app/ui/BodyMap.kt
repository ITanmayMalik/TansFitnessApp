package com.alderrhythm.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.i18n.tr
import kotlin.math.hypot

internal enum class BodySide(val caption: String) { FRONT("Front view"), BACK("Back view") }

/**
 * One tappable area of the body figure. [key] is the muscle name used by the exercise catalog (assets/catalog).
 * [fromKey] also accepts the enum name in any case ("UPPER_BACK") and these aliases:
 * delts = shoulders; abs, core = abdominals; quads = quadriceps; upper back, rhomboids = middle back;
 * hips = abductors; trapezius = traps; pecs = chest; hams = hamstrings.
 */
internal enum class BodyRegion(val key: String, val label: String) {
    NECK("neck", "Neck"),
    TRAPS("traps", "Traps"),
    SHOULDERS("shoulders", "Shoulders"),
    CHEST("chest", "Chest"),
    BICEPS("biceps", "Biceps"),
    TRICEPS("triceps", "Triceps"),
    FOREARMS("forearms", "Forearms"),
    ABDOMINALS("abdominals", "Abs"),
    OBLIQUES("obliques", "Obliques"),
    UPPER_BACK("middle back", "Upper back"),
    LATS("lats", "Lats"),
    LOWER_BACK("lower back", "Lower back"),
    ABDUCTORS("abductors", "Outer hips"),
    GLUTES("glutes", "Glutes"),
    ADDUCTORS("adductors", "Inner thighs"),
    QUADRICEPS("quadriceps", "Quads"),
    HAMSTRINGS("hamstrings", "Hamstrings"),
    CALVES("calves", "Calves"),
    ;

    fun sides(): List<BodySide> = buildList {
        if (frontShapes.any { it.region == this@BodyRegion }) add(BodySide.FRONT)
        if (backShapes.any { it.region == this@BodyRegion }) add(BodySide.BACK)
    }

    fun defaultSide(): BodySide = when (this) {
        TRICEPS, UPPER_BACK, LATS, LOWER_BACK, GLUTES, HAMSTRINGS -> BodySide.BACK
        else -> sides().firstOrNull() ?: BodySide.FRONT
    }

    companion object {
        private val aliases = mapOf(
            "delts" to SHOULDERS, "abs" to ABDOMINALS, "core" to ABDOMINALS, "quads" to QUADRICEPS,
            "upper back" to UPPER_BACK, "rhomboids" to UPPER_BACK, "hips" to ABDUCTORS,
            "trapezius" to TRAPS, "pecs" to CHEST, "hams" to HAMSTRINGS,
        )

        fun fromKey(key: String): BodyRegion? {
            val name = key.trim().lowercase().replace('_', ' ').replace('-', ' ')
            return entries.firstOrNull { it.key == name || it.name.lowercase().replace('_', ' ') == name }
                ?: aliases[name]
        }
    }
}

/**
 * Front and back figures side by side.
 *
 * @param intensity heat per muscle key, 0 (untrained) to 1 (most trained). Keys that share a region take the highest.
 * @param selected muscle keys drawn as selected.
 * @param onSelect called with [BodyRegion.key] of the tapped muscle; the figure is read-only when null.
 * @param heatMap when true, screen readers also hear how hard each muscle was trained.
 */
@Composable
internal fun BodyMap(
    modifier: Modifier = Modifier,
    intensity: Map<String, Float> = emptyMap(),
    selected: Set<String> = emptySet(),
    onSelect: ((String) -> Unit)? = null,
    heatMap: Boolean = intensity.isNotEmpty(),
    onSelectRegion: ((BodyRegion, BodySide) -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        BodySide.entries.forEach { side ->
            val sideCallback: ((String) -> Unit)? = when {
                onSelectRegion != null -> { key ->
                    BodyRegion.fromKey(key)?.let { onSelectRegion(it, side) }
                    onSelect?.invoke(key)
                }
                onSelect != null -> onSelect
                else -> null
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BodyFigure(side, Modifier.fillMaxWidth(), intensity, selected, sideCallback, heatMap)
                Text(
                    side.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

/** Zoomed-in anatomical view centered on [region] with dimmed neighbouring muscles for context. */
@Composable
internal fun BodyMuscleZoom(
    region: BodyRegion,
    intensity: Map<String, Float> = emptyMap(),
    modifier: Modifier = Modifier,
    preferredSide: BodySide? = null,
) {
    val availableSides = region.sides()
    val side = when {
        preferredSide != null && preferredSide in availableSides -> preferredSide
        else -> region.defaultSide()
    }
    val shapes = if (side == BodySide.FRONT) frontShapes else backShapes
    val focusShapes = if (region in lateralZoomRegions) {
        shapes.filter { it.region == region && !it.mirrored }
    } else {
        shapes.filter { it.region == region }
    }.ifEmpty { shapes.filter { it.region == region } }
    if (focusShapes.isEmpty()) return

    val level = intensity.entries.fold(0f) { best, (key, value) ->
        if (BodyRegion.fromKey(key) == region) {
            maxOf(best, if (value.isNaN()) 0f else value.coerceIn(0f, 1f))
        } else {
            best
        }
    }

    val pts = focusShapes.flatMap { it.points }
    val rawMinX = pts.minOf { it.x }
    val rawMaxX = pts.maxOf { it.x }
    val rawMinY = pts.minOf { it.y }
    val rawMaxY = pts.maxOf { it.y }
    val boxW = (rawMaxX - rawMinX).coerceAtLeast(24f)
    val boxH = (rawMaxY - rawMinY).coerceAtLeast(24f)
    val lateral = region in lateralZoomRegions
    val padLeft = if (lateral) boxW * 0.65f else boxW * 0.7f
    val padRight = if (lateral) boxW * 1.15f else boxW * 0.7f
    val padTop = boxH * 0.55f
    val padBottom = boxH * 0.55f
    val cropMinX = (rawMinX - padLeft).coerceAtLeast(0f)
    val cropMaxX = (rawMaxX + padRight).coerceAtMost(VIEW_WIDTH)
    val cropMinY = (rawMinY - padTop).coerceAtLeast(0f)
    val cropMaxY = (rawMaxY + padBottom).coerceAtMost(VIEW_HEIGHT)
    val cropW = (cropMaxX - cropMinX).coerceAtLeast(1f)
    val cropH = (cropMaxY - cropMinY).coerceAtLeast(1f)
    val cropCenterX = (cropMinX + cropMaxX) / 2f
    val cropCenterY = (cropMinY + cropMaxY) / 2f

    val colors = MaterialTheme.colorScheme
    val silhouetteColor = colors.surfaceContainerHighest
    val idle = lerp(colors.surfaceContainerHighest, colors.outline, 0.4f)
    val contextFill = lerp(colors.surfaceContainerHigh, idle, 0.35f)
    val accent = colors.primary
    val gap = colors.surface
    val trainedFill = if (level > 0f) lerp(idle, accent, 0.3f + 0.7f * level) else idle
    val focusRing = if (level > 0f) colors.onSurface else accent
    val description = "${tr(region.label)}, ${tr(side.caption)}, ${tr(levelText(level))}"

    Box(
        modifier
            .clip(RoundedCornerShape(Space.md))
            .clipToBounds()
            .semantics { contentDescription = description },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(colors.surfaceContainer)
            val zoomScale = minOf(size.width / cropW, size.height / cropH)
            val offsetX = size.width / 2f - cropCenterX * zoomScale
            val offsetY = size.height / 2f - cropCenterY * zoomScale
            translate(offsetX, offsetY) {
                scale(zoomScale, zoomScale, pivot = Offset.Zero) {
                    drawPath(silhouette, silhouetteColor)
                    val separator = Stroke(1.2.dp.toPx() / zoomScale)
                    shapes.forEach { shape ->
                        if (shape.region != region) {
                            drawPath(shape.path, contextFill)
                            drawPath(shape.path, gap, style = separator)
                        }
                    }
                    val targetOutline = Stroke(2.2.dp.toPx() / zoomScale)
                    shapes.forEach { shape ->
                        if (shape.region == region) {
                            drawPath(shape.path, trainedFill)
                            drawPath(shape.path, gap, style = separator)
                            drawPath(shape.path, focusRing, style = targetOutline)
                        }
                    }
                }
            }
        }
    }
}

/** Heat intensity legend matching the exact color ramp used by [BodyFigure]. */
@Composable
internal fun BodyHeatLegend(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val idle = lerp(colors.surfaceContainerHighest, colors.outline, 0.4f)
    val lowHeat = lerp(idle, colors.primary, 0.3f)
    val accent = colors.primary
    val legendDescription = tr("Heat map scale from rested to trained hard")
    Row(
        modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = legendDescription },
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Rested",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        Canvas(
            Modifier
                .weight(1f)
                .height(Space.xs),
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            val swatchWidth = (size.width * 0.18f).coerceAtMost(24.dp.toPx())
            val gapPx = 4.dp.toPx()
            drawRoundRect(
                color = idle,
                topLeft = Offset.Zero,
                size = Size(swatchWidth, size.height),
                cornerRadius = radius,
            )
            val rampLeft = swatchWidth + gapPx
            val rampWidth = (size.width - rampLeft).coerceAtLeast(1f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(lowHeat, accent),
                    startX = rampLeft,
                    endX = rampLeft + rampWidth,
                ),
                topLeft = Offset(rampLeft, 0f),
                size = Size(rampWidth, size.height),
                cornerRadius = radius,
            )
        }
        Text(
            "Hard",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** One view of the body; its height follows from its width. Parameters are as in [BodyMap]. */
@Composable
internal fun BodyFigure(
    side: BodySide,
    modifier: Modifier = Modifier,
    intensity: Map<String, Float> = emptyMap(),
    selected: Set<String> = emptySet(),
    onSelect: ((String) -> Unit)? = null,
    heatMap: Boolean = intensity.isNotEmpty(),
) {
    val shapes = if (side == BodySide.FRONT) frontShapes else backShapes
    val heat = HashMap<BodyRegion, Float>()
    intensity.forEach { (key, value) ->
        val region = BodyRegion.fromKey(key) ?: return@forEach
        heat[region] = maxOf(heat[region] ?: 0f, if (value.isNaN()) 0f else value.coerceIn(0f, 1f))
    }
    val chosen = selected.mapNotNullTo(HashSet()) { BodyRegion.fromKey(it) }
    val select by rememberUpdatedState(onSelect)

    val colors = MaterialTheme.colorScheme
    val silhouetteColor = colors.surfaceContainerHighest
    val idle = lerp(colors.surfaceContainerHighest, colors.outline, 0.4f)
    val accent = colors.primary
    val gap = colors.surface
    val ring = colors.onSurface

    val tap = if (onSelect == null) Modifier else Modifier.pointerInput(side) {
        detectTapGestures { position ->
            val unit = size.width / VIEW_WIDTH
            regionAt(shapes, position.x / unit, position.y / unit, 12.dp.toPx() / unit)
                ?.let { select?.invoke(it.key) }
        }
    }

    BoxWithConstraints(modifier.aspectRatio(VIEW_WIDTH / VIEW_HEIGHT).then(tap)) {
        val unit = maxWidth / VIEW_WIDTH
        Canvas(Modifier.fillMaxSize()) {
            val factor = size.width / VIEW_WIDTH
            scale(factor, factor, pivot = Offset.Zero) {
                drawPath(silhouette, silhouetteColor)
                val separator = Stroke(1.dp.toPx() / factor)
                shapes.forEach { shape ->
                    val level = heat[shape.region] ?: 0f
                    val fill: Color = when {
                        level > 0f -> lerp(idle, accent, 0.3f + 0.7f * level)
                        shape.region in chosen -> accent
                        else -> idle
                    }
                    drawPath(shape.path, fill)
                    drawPath(shape.path, gap, style = separator)
                }
                // Rings go last so that a neighbouring muscle never paints over them.
                val outline = Stroke(2.dp.toPx() / factor)
                shapes.forEach { if (it.region in chosen) drawPath(it.path, ring, style = outline) }
            }
        }
        // Invisible nodes for screen readers, one per muscle on the left half of the figure. Touches pass through.
        shapes.filter { !it.mirrored }.groupBy { it.region }.forEach { (region, parts) ->
            val points = parts.flatMap { it.points }
            val left = points.minOf { it.x }
            val top = points.minOf { it.y }
            val label = tr(region.label)
            val level = if (heatMap) tr(levelText(heat[region] ?: 0f)) else null
            Box(
                Modifier
                    .offset(unit * left, unit * top)
                    .size(unit * (points.maxOf { it.x } - left), unit * (points.maxOf { it.y } - top))
                    .semantics {
                        contentDescription = label
                        if (level != null) stateDescription = level
                        if (onSelect != null) {
                            role = Role.Button
                            this.selected = region in chosen
                            onClick { select?.invoke(region.key); true }
                        }
                    },
            )
        }
    }
}

private fun levelText(level: Float): String = when {
    level <= 0f -> "Not trained"
    level < 0.34f -> "Lightly trained"
    level < 0.67f -> "Moderately trained"
    else -> "Trained hard"
}

private val lateralZoomRegions = setOf(
    BodyRegion.SHOULDERS,
    BodyRegion.BICEPS,
    BodyRegion.TRICEPS,
    BodyRegion.FOREARMS,
    BodyRegion.OBLIQUES,
    BodyRegion.ABDUCTORS,
)

private const val VIEW_WIDTH = 200f
private const val VIEW_HEIGHT = 422f

private class MuscleShape(val region: BodyRegion, val points: List<Offset>, val mirrored: Boolean) {
    val path = smoothPath(points)
}

private fun points(data: String): List<Offset> = data.split(' ').map { pair ->
    val (x, y) = pair.split(',')
    Offset(x.toFloat(), y.toFloat())
}

private fun List<Offset>.mirror(): List<Offset> = map { Offset(VIEW_WIDTH - it.x, it.y) }

/** Closed curve that uses the points as controls and passes through the middle of each edge. */
private fun smoothPath(points: List<Offset>): Path = Path().apply {
    fun middle(a: Offset, b: Offset) = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
    val start = middle(points.last(), points.first())
    moveTo(start.x, start.y)
    points.forEachIndexed { index, point ->
        val end = middle(point, points[(index + 1) % points.size])
        quadraticTo(point.x, point.y, end.x, end.y)
    }
    close()
}

/** Muscles are drawn for the viewer's left half and mirrored to the right. */
private fun shapes(vararg parts: Pair<BodyRegion, String>): List<MuscleShape> = parts.flatMap { (region, data) ->
    val half = points(data)
    listOf(MuscleShape(region, half, false), MuscleShape(region, half.mirror(), true))
}

/** The muscle under the point, or else the closest one within [slop] so that small muscles are easy to hit. */
private fun regionAt(shapes: List<MuscleShape>, x: Float, y: Float, slop: Float): BodyRegion? {
    shapes.lastOrNull { contains(it.points, x, y) }?.let { return it.region }
    var best: BodyRegion? = null
    var bestDistance = slop
    shapes.forEach { shape ->
        shape.points.indices.forEach { i ->
            val distance = distanceToSegment(x, y, shape.points[i], shape.points[(i + 1) % shape.points.size])
            if (distance <= bestDistance) {
                best = shape.region
                bestDistance = distance
            }
        }
    }
    return best
}

private fun contains(polygon: List<Offset>, x: Float, y: Float): Boolean {
    var inside = false
    var previous = polygon.last()
    polygon.forEach { point ->
        if ((point.y > y) != (previous.y > y) &&
            x < (previous.x - point.x) * (y - point.y) / (previous.y - point.y) + point.x
        ) inside = !inside
        previous = point
    }
    return inside
}

private fun distanceToSegment(x: Float, y: Float, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val length = dx * dx + dy * dy
    val t = if (length == 0f) 0f else (((x - a.x) * dx + (y - a.y) * dy) / length).coerceIn(0f, 1f)
    return hypot(x - a.x - t * dx, y - a.y - t * dy)
}

private val silhouette: Path by lazy {
    val half = points(
        "100,3 88,5 82,16 83,30 88,41 91,46 91,56 82,62 66,65 52,70 44,81 42,98 40,119 35,142 32,159 26,184 " +
            "21,207 17,215 14,229 16,241 22,245 25,235 29,243 34,233 35,214 43,189 51,165 55,147 59,127 62,110 " +
            "66,128 69,148 71,166 68,186 64,208 62,236 64,266 69,292 68,310 65,330 67,356 73,388 73,400 66,412 " +
            "68,419 90,419 93,410 89,396 90,372 95,338 94,312 92,296 96,270 99,238 100,222",
    )
    smoothPath(half + half.mirror().reversed())
}

private val frontShapes: List<MuscleShape> by lazy {
    shapes(
        BodyRegion.NECK to "92,47 99,53 99,64 93,61",
        BodyRegion.TRAPS to "90,55 91,63 73,68 84,61",
        BodyRegion.SHOULDERS to "73,69 57,71 47,80 44,95 47,107 55,99 63,85",
        BodyRegion.CHEST to "99,70 83,68 73,73 64,86 63,98 70,110 83,113 99,108",
        BodyRegion.BICEPS to "47,108 55,101 60,106 58,122 52,142 44,147 41,136 43,120",
        BodyRegion.FOREARMS to "40,149 46,152 53,148 51,165 43,188 34,210 26,208 30,186 35,163",
        BodyRegion.ABDOMINALS to "87,116 99,115 99,131 86,132",
        BodyRegion.ABDOMINALS to "86,134 99,133 99,150 87,151",
        BodyRegion.ABDOMINALS to "87,153 99,152 99,170 88,170",
        BodyRegion.ABDOMINALS to "88,172 99,172 99,203 92,193",
        BodyRegion.OBLIQUES to "67,111 83,118 83,150 86,180 73,171 74,150 69,129",
        BodyRegion.ABDUCTORS to "72,175 80,184 73,198 65,216 66,196",
        BodyRegion.QUADRICEPS to "72,206 82,189 88,214 92,250 91,278 86,291 75,292 68,272 65,242 66,224",
        BodyRegion.ADDUCTORS to "85,190 98,214 97,236 93,258 90,226",
        BodyRegion.CALVES to "70,303 78,300 81,320 79,356 75,384 70,354 67,328",
        BodyRegion.CALVES to "86,302 93,312 92,334 86,356 82,328",
    )
}

private val backShapes: List<MuscleShape> by lazy {
    shapes(
        BodyRegion.NECK to "92,45 99,45 99,58 92,58",
        BodyRegion.TRAPS to "99,59 92,61 72,68 84,75 91,94 99,119",
        BodyRegion.SHOULDERS to "72,70 57,71 47,80 44,95 47,107 55,99 65,86",
        BodyRegion.UPPER_BACK to "73,73 83,77 89,96 97,122 87,120 76,103 66,89",
        BodyRegion.LATS to "64,93 75,107 86,124 98,130 94,150 84,166 74,159 70,134 63,111",
        BodyRegion.TRICEPS to "47,108 55,101 60,107 58,124 52,144 47,136 42,140 43,120",
        BodyRegion.FOREARMS to "40,149 46,152 53,148 51,165 43,188 34,210 26,208 30,186 35,163",
        BodyRegion.LOWER_BACK to "99,134 99,185 88,184 83,170 95,153",
        BodyRegion.ABDUCTORS to "73,169 84,185 74,191 66,203 69,184",
        BodyRegion.GLUTES to "67,204 78,191 92,188 99,193 99,224 89,234 74,233 64,222",
        BodyRegion.HAMSTRINGS to "66,237 79,240 80,266 78,292 70,291 65,264",
        BodyRegion.HAMSTRINGS to "81,240 92,238 91,264 88,291 82,290 82,266",
        BodyRegion.ADDUCTORS to "93,238 98,233 96,254 92,268",
        BodyRegion.CALVES to "71,300 79,297 80,320 80,350 72,356 66,328",
        BodyRegion.CALVES to "81,297 90,303 93,322 88,348 82,354 82,320",
    )
}
