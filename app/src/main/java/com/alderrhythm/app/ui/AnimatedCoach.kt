package com.alderrhythm.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alderrhythm.app.coach.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class CoachPalette(
    val studioTop: Color,
    val studioBottom: Color,
    val floor: Color,
    val shadow: Color,
    val propFill: Color,
    val propStroke: Color,
    val skin: Color,
    val skinBack: Color,
    val top: Color,
    val topBack: Color,
    val leggings: Color,
    val leggingsBack: Color,
    val hair: Color,
    val silverHair: Color,
    val shoe: Color,
    val equip: Color,
    val band: Color,
    val breathGlow: Color,
)

@Composable
private fun rememberCoachPalette(): CoachPalette {
    val dark = isSystemInDarkTheme()
    return remember(dark) {
        if (dark) {
            CoachPalette(
                studioTop = Color(0xFF2B1C30),
                studioBottom = Color(0xFF1D1322),
                floor = Color(0xFF392840),
                shadow = Color(0x55000000),
                propFill = Color(0xFF4C3A54),
                propStroke = Color(0xFF7B6385),
                skin = Color(0xFFE0B499),
                skinBack = Color(0xFFC2977E),
                top = Color(0xFFC5608D),
                topBack = Color(0xFF9C466D),
                leggings = Color(0xFF6B5387),
                leggingsBack = Color(0xFF4E3B65),
                hair = Color(0xFF33262E),
                silverHair = Color(0xFFD7CBD4),
                shoe = Color(0xFFFFD9E7),
                equip = Color(0xFFBBA3C7),
                band = Color(0xFFD8BFFA),
                breathGlow = Color(0xFFFFAFCD),
            )
        } else {
            CoachPalette(
                studioTop = Color(0xFFFFF0F5),
                studioBottom = Color(0xFFF3E4EE),
                floor = Color(0xFFE4CFE0),
                shadow = Color(0x243E1A32),
                propFill = Color(0xFFD8C2D4),
                propStroke = Color(0xFF9E7F97),
                skin = Color(0xFFE5B89B),
                skinBack = Color(0xFFCAA085),
                top = Color(0xFF8C2A57),
                topBack = Color(0xFF6C1F43),
                leggings = Color(0xFF564272),
                leggingsBack = Color(0xFF3F2F56),
                hair = Color(0xFF3A2934),
                silverHair = Color(0xFFD0C5CE),
                shoe = Color(0xFFFBF3F7),
                equip = Color(0xFF4B374C),
                band = Color(0xFF7851A9),
                breathGlow = Color(0xFF9B3260),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnimatedCoachCard(
    exerciseId: String,
    exerciseName: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val routine = remember(exerciseId) { CoachCatalog.find(exerciseId) }
    if (routine == null) {
        ExerciseVisual(exerciseId, exerciseName, modifier = modifier, compact = compact)
        return
    }
    key(exerciseId, reducedMotion) {
        AnimatedCoachContent(routine, reducedMotion, modifier, compact)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimatedCoachContent(
    routine: CoachRoutine,
    reducedMotion: Boolean,
    modifier: Modifier,
    compact: Boolean,
) {
    var playing by remember { mutableStateOf(!reducedMotion) }
    var slowPace by remember { mutableStateOf(false) }
    var phase by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(true) }
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) {
        mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(playing, resumed, visible, slowPace, routine) {
        if (!playing || !resumed || !visible) return@LaunchedEffect
        val speed = if (slowPace) 0.72f else 1.0f
        val durationNs = (routine.cycleSeconds / speed * 1_000_000_000f).coerceAtLeast(1_000_000_000f)
        var lastNs = 0L
        while (playing && resumed && visible) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val delta = (nowNs - lastNs).coerceIn(0L, 100_000_000L)
                    phase = (phase + delta / durationNs) % 1f
                }
                lastNs = nowNs
            }
        }
    }

    val sample = CoachCatalog.sample(routine, phase)
    val palette = rememberCoachPalette()
    val kfs = routine.keyframes

    fun jumpToStep(index: Int) {
        playing = false
        val safe = ((index % kfs.size) + kfs.size) % kfs.size
        phase = kfs[safe].progress
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                val rootH = coords.findRootCoordinates().size.height
                visible = bounds.bottom > 0 && bounds.top < rootH
            },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (reducedMotion && !playing) "Coach · Step-by-step" else "Animated coach",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        sample.breath.label,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (compact) 172.dp else 204.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(palette.studioTop, palette.studioBottom)))
                    .semantics {
                        contentDescription = "${routine.accessibilityDescription} Current cue: ${sample.phaseLabel}. ${sample.activeCue}"
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCoachScene(routine, sample.pose, palette)
                }
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        "Pose ${sample.stepIndex + 1}/${sample.stepCount}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            // Live synced form cue banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                AnimatedContent(
                    targetState = sample.phaseLabel to sample.activeCue,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "Coach cue",
                ) { (title, cue) ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = MaterialTheme.typography.labelLarge)
                        Text(cue, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Play/Pause, stepping, and pace controls (all >=48dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = { jumpToStep(sample.stepIndex - 1) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Previous coach step" },
                ) { Text("Prev") }
                FilledTonalButton(
                    onClick = { playing = !playing },
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = if (playing) "Pause coach demonstration" else "Play coach demonstration"
                    },
                ) { Text(if (playing) "Pause" else "Play") }
                TextButton(
                    onClick = { jumpToStep(sample.stepIndex + 1) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Next coach step" },
                ) { Text("Next") }
                if (!reducedMotion) {
                    FilterChip(
                        selected = slowPace,
                        onClick = { slowPace = !slowPace },
                        label = { Text(if (slowPace) "0.75×" else "1×") },
                        modifier = Modifier.heightIn(min = 48.dp).semantics {
                            contentDescription = if (slowPace) "Coach speed slow, tap for normal" else "Coach speed normal, tap for slow"
                        },
                    )
                }
            }

            // Accessible form checklist (readable with zero reliance on animation)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Form cues", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                routine.formChecklist.forEach { bullet ->
                    Text("• $bullet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (reducedMotion) {
                Text(
                    "Reduced motion is on — coach starts paused for step-by-step viewing.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun DrawScope.drawCoachScene(routine: CoachRoutine, pose: CoachPose, pal: CoachPalette) {
    val w = size.width
    val h = size.height
    val s = minOf(w, h)
    fun pt(v: Vec2) = Offset(v.x * w, v.y * h)

    // Floor strip & horizon
    val floorY = STUDIO_FLOOR_Y * h
    drawRect(color = pal.floor, topLeft = Offset(0f, floorY), size = Size(w, h - floorY))
    drawLine(pal.propStroke.copy(alpha = 0.35f), Offset(0f, floorY), Offset(w, floorY), strokeWidth = 2f)

    // Soft grounded shadow
    val shadowCenterX = pose.pelvis.x * w
    val shadowWidth = if (routine.prop == CoachProp.MAT) w * 0.62f else w * 0.36f
    drawOval(
        color = pal.shadow,
        topLeft = Offset(shadowCenterX - shadowWidth / 2f, floorY - s * 0.016f),
        size = Size(shadowWidth, s * 0.042f),
    )

    // Breathing halo behind coach torso for restorative breathing
    if (pose.chestExpansion > 0.004f) {
        val chest = Offset((pose.shoulderL.x + pose.shoulderR.x) * 0.5f * w, (pose.shoulderL.y + pose.pelvis.y) * 0.44f * h)
        val haloRadius = s * (0.14f + pose.chestExpansion * 1.9f)
        drawCircle(
            color = pal.breathGlow.copy(alpha = (0.12f + pose.chestExpansion * 2.2f).coerceAtMost(0.32f)),
            radius = haloRadius,
            center = chest,
        )
        drawCircle(
            color = pal.breathGlow.copy(alpha = 0.35f),
            radius = haloRadius,
            center = chest,
            style = Stroke(width = 2.5f),
        )
    }

    // Props behind coach
    drawProp(routine.prop, routine.view, pose, pal, w, h, s)

    // Resistance band anchored to feet (for seated band row) drawn behind front limbs
    if (routine.equipment == CoachEquipment.RESISTANCE_BAND && routine.exerciseId == "band-row") {
        drawLine(pal.band, pt(pose.footL), pt(pose.handL), strokeWidth = s * 0.020f, cap = StrokeCap.Round)
    }

    val isFront = routine.view == CoachView.FRONT
    val limbThigh = s * 0.068f
    val limbCalf = s * 0.052f
    val limbUpperArm = s * 0.048f
    val limbForearm = s * 0.040f

    // Back leg + back arm (depth shading)
    if (!isFront) {
        drawLimb(pt(pose.pelvis), pt(pose.kneeR), limbThigh, pal.leggingsBack)
        drawLimb(pt(pose.kneeR), pt(pose.ankleR), limbCalf, pal.leggingsBack)
        drawShoe(pt(pose.ankleR), pt(pose.footR), s, pal.shoe.copy(alpha = 0.85f), pal.propStroke)

        drawLimb(pt(pose.shoulderR), pt(pose.elbowR), limbUpperArm, pal.topBack)
        drawLimb(pt(pose.elbowR), pt(pose.handR), limbForearm, pal.skinBack)
        drawCircle(pal.skinBack, radius = s * 0.024f, center = pt(pose.handR))
    }

    // Back-side equipment (dumbbell pair back hand)
    if (!isFront && routine.equipment == CoachEquipment.DUMBBELL_PAIR) {
        drawDumbbell(pt(pose.handR), s * 0.056f, pal.equip)
    }

    // Sculpted torso
    drawTorso(pose, isFront, pal, w, h, s)

    // Front / symmetric legs
    val hipL = if (isFront) Offset((pose.pelvis.x - 0.045f) * w, pose.pelvis.y * h) else pt(pose.pelvis)
    val hipR = if (isFront) Offset((pose.pelvis.x + 0.045f) * w, pose.pelvis.y * h) else pt(pose.pelvis)

    drawLimb(hipL, pt(pose.kneeL), limbThigh, pal.leggings)
    drawLimb(pt(pose.kneeL), pt(pose.ankleL), limbCalf, pal.leggings)
    drawShoe(pt(pose.ankleL), pt(pose.footL), s, pal.shoe, pal.propStroke)

    if (isFront) {
        drawLimb(hipR, pt(pose.kneeR), limbThigh, pal.leggings)
        drawLimb(pt(pose.kneeR), pt(pose.ankleR), limbCalf, pal.leggings)
        drawShoe(pt(pose.ankleR), pt(pose.footR), s, pal.shoe, pal.propStroke)
    }

    // Neck + sculpted head with midlife silver-streaked hair bun
    drawHead(pose, isFront, pal, w, h, s)

    // Front / symmetric arms
    drawLimb(pt(pose.shoulderL), pt(pose.elbowL), limbUpperArm, pal.top)
    drawLimb(pt(pose.elbowL), pt(pose.handL), limbForearm, pal.skin)
    drawCircle(pal.skin, radius = s * 0.026f, center = pt(pose.handL))

    if (isFront) {
        drawLimb(pt(pose.shoulderR), pt(pose.elbowR), limbUpperArm, pal.top)
        drawLimb(pt(pose.elbowR), pt(pose.handR), limbForearm, pal.skin)
        drawCircle(pal.skin, radius = s * 0.026f, center = pt(pose.handR))
    }

    // Front equipment overlays
    when (routine.equipment) {
        CoachEquipment.DUMBBELL_PAIR -> drawDumbbell(pt(pose.handL), s * 0.060f, pal.equip)
        CoachEquipment.DUMBBELL_SINGLE -> drawDumbbell(pt(pose.handL), s * 0.062f, pal.equip)
        CoachEquipment.KETTLEBELL -> drawKettlebell(pt(pose.handL), s * 0.088f, pal.equip)
        CoachEquipment.BARBELL -> drawBarbell(pt(pose.handL), s * 0.145f, pal.equip)
        CoachEquipment.RESISTANCE_BAND -> {
            if (routine.exerciseId != "band-row") {
                drawLine(pal.band, pt(pose.handL), pt(pose.handR), strokeWidth = s * 0.022f, cap = StrokeCap.Round)
            }
        }
        CoachEquipment.NONE -> Unit
    }
}

private fun DrawScope.drawTorso(pose: CoachPose, isFront: Boolean, pal: CoachPalette, w: Float, h: Float, s: Float) {
    fun pt(v: Vec2) = Offset(v.x * w, v.y * h)
    val swell = pose.chestExpansion * s * 0.45f
    if (isFront) {
        val shL = pt(pose.shoulderL)
        val shR = pt(pose.shoulderR)
        val pel = pt(pose.pelvis)
        val waistHalf = (shR.x - shL.x) * 0.36f + swell * 0.6f
        val hipHalf = (shR.x - shL.x) * 0.46f
        val path = Path().apply {
            moveTo(shL.x - swell * 0.3f, shL.y)
            lineTo(shR.x + swell * 0.3f, shR.y)
            lineTo(pel.x + waistHalf, (shR.y + pel.y) * 0.56f)
            lineTo(pel.x + hipHalf, pel.y + s * 0.025f)
            lineTo(pel.x - hipHalf, pel.y + s * 0.025f)
            lineTo(pel.x - waistHalf, (shL.y + pel.y) * 0.56f)
            close()
        }
        drawPath(path, pal.top)
        // High-waisted leggings band
        drawLine(
            pal.leggings,
            Offset(pel.x - hipHalf * 0.96f, pel.y + s * 0.01f),
            Offset(pel.x + hipHalf * 0.96f, pel.y + s * 0.01f),
            strokeWidth = s * 0.048f,
            cap = StrokeCap.Round,
        )
    } else {
        val sh = pt(pose.shoulderL)
        val pel = pt(pose.pelvis)
        drawLine(pal.top, sh, pel, strokeWidth = s * 0.115f + swell, cap = StrokeCap.Round)
        drawCircle(pal.leggings, radius = s * 0.056f, center = pel)
    }
}

private fun DrawScope.drawHead(pose: CoachPose, isFront: Boolean, pal: CoachPalette, w: Float, h: Float, s: Float) {
    fun pt(v: Vec2) = Offset(v.x * w, v.y * h)
    val neck = pt(pose.neck)
    val head = pt(pose.head)
    val r = s * 0.068f
    drawLine(pal.skin, neck, head, strokeWidth = s * 0.036f, cap = StrokeCap.Round)
    // Hair bun (behind head for side view)
    val bunCenter = if (isFront) Offset(head.x, head.y - r * 0.92f) else Offset(head.x - r * 0.92f, head.y - r * 0.25f)
    drawCircle(pal.hair, radius = r * 0.52f, center = bunCenter)
    drawCircle(pal.silverHair, radius = r * 0.22f, center = Offset(bunCenter.x + r * 0.12f, bunCenter.y - r * 0.12f))
    // Head
    drawCircle(pal.skin, radius = r, center = head)
    // Hair cap with silver streak
    val hairOffset = if (isFront) Offset(head.x, head.y - r * 0.28f) else Offset(head.x - r * 0.25f, head.y - r * 0.25f)
    drawArc(
        color = pal.hair,
        startAngle = if (isFront) 190f else 110f,
        sweepAngle = if (isFront) 160f else 175f,
        useCenter = true,
        topLeft = Offset(hairOffset.x - r * 0.92f, hairOffset.y - r * 0.72f),
        size = Size(r * 1.84f, r * 1.5f),
    )
    drawArc(
        color = pal.silverHair,
        startAngle = if (isFront) 235f else 195f,
        sweepAngle = 55f,
        useCenter = false,
        topLeft = Offset(head.x - r * 0.92f, head.y - r * 0.94f),
        size = Size(r * 1.84f, r * 1.7f),
        style = Stroke(width = s * 0.012f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawLimb(a: Offset, b: Offset, width: Float, color: Color) {
    drawLine(color, a, b, strokeWidth = width, cap = StrokeCap.Round)
}

private fun DrawScope.drawShoe(ankle: Offset, toe: Offset, s: Float, fill: Color, stroke: Color) {
    drawLine(fill, ankle, toe, strokeWidth = s * 0.044f, cap = StrokeCap.Round)
    drawLine(stroke.copy(alpha = 0.5f), Offset(ankle.x, ankle.y + s * 0.018f), Offset(toe.x, toe.y + s * 0.018f), strokeWidth = 3f, cap = StrokeCap.Round)
}

private fun DrawScope.drawDumbbell(hand: Offset, length: Float, color: Color) {
    val half = length * 0.42f
    drawLine(color, Offset(hand.x - half, hand.y), Offset(hand.x + half, hand.y), strokeWidth = length * 0.22f, cap = StrokeCap.Round)
    drawCircle(color, radius = length * 0.28f, center = Offset(hand.x - half, hand.y))
    drawCircle(color, radius = length * 0.28f, center = Offset(hand.x + half, hand.y))
}

private fun DrawScope.drawKettlebell(hand: Offset, size: Float, color: Color) {
    val bellCenter = Offset(hand.x, hand.y + size * 0.34f)
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(hand.x - size * 0.22f, hand.y - size * 0.06f),
        size = Size(size * 0.44f, size * 0.44f),
        style = Stroke(width = size * 0.09f),
    )
    drawCircle(color, radius = size * 0.28f, center = bellCenter)
}

private fun DrawScope.drawBarbell(hand: Offset, width: Float, color: Color) {
    val half = width * 0.5f
    drawLine(color, Offset(hand.x - half, hand.y), Offset(hand.x + half, hand.y), strokeWidth = width * 0.06f, cap = StrokeCap.Round)
    drawRoundRect(color, Offset(hand.x - half - width * 0.06f, hand.y - width * 0.19f), Size(width * 0.09f, width * 0.38f), CornerRadius(6f))
    drawRoundRect(color, Offset(hand.x + half - width * 0.03f, hand.y - width * 0.19f), Size(width * 0.09f, width * 0.38f), CornerRadius(6f))
}

private fun DrawScope.drawProp(
    prop: CoachProp,
    view: CoachView,
    pose: CoachPose,
    pal: CoachPalette,
    w: Float,
    h: Float,
    s: Float,
) {
    val floorY = STUDIO_FLOOR_Y * h
    when (prop) {
        CoachProp.NONE -> Unit
        CoachProp.CHAIR -> {
            if (view == CoachView.FRONT) {
                val seatY = 0.64f * h
                val leftX = 0.35f * w
                val rightX = 0.65f * w
                drawRoundRect(pal.propFill, Offset(leftX, 0.30f * h), Size(rightX - leftX, seatY - 0.30f * h), CornerRadius(18f))
                drawRoundRect(pal.propStroke, Offset(leftX, 0.30f * h), Size(rightX - leftX, seatY - 0.30f * h), CornerRadius(18f), style = Stroke(3f))
                drawRoundRect(pal.propFill, Offset(leftX - 10f, seatY), Size(rightX - leftX + 20f, 18f), CornerRadius(9f))
                drawLine(pal.propStroke, Offset(leftX + 12f, seatY + 12f), Offset(leftX + 12f, floorY), strokeWidth = 9f, cap = StrokeCap.Round)
                drawLine(pal.propStroke, Offset(rightX - 12f, seatY + 12f), Offset(rightX - 12f, floorY), strokeWidth = 9f, cap = StrokeCap.Round)
            } else {
                val seatLeft = 0.34f * w
                val seatRight = 0.51f * w
                val seatY = 0.64f * h
                // Backrest
                drawLine(pal.propStroke, Offset(seatLeft, 0.31f * h), Offset(seatLeft, seatY), strokeWidth = 12f, cap = StrokeCap.Round)
                // Seat pad
                drawRoundRect(pal.propFill, Offset(seatLeft - 6f, seatY - 6f), Size(seatRight - seatLeft + 16f, 18f), CornerRadius(9f))
                drawLine(pal.propStroke, Offset(seatLeft, seatY + 4f), Offset(seatRight + 4f, seatY + 4f), strokeWidth = 8f, cap = StrokeCap.Round)
                // Legs
                drawLine(pal.propStroke, Offset(seatLeft + 4f, seatY + 6f), Offset(seatLeft + 4f, floorY), strokeWidth = 9f, cap = StrokeCap.Round)
                drawLine(pal.propStroke, Offset(seatRight, seatY + 6f), Offset(seatRight, floorY), strokeWidth = 9f, cap = StrokeCap.Round)
            }
        }
        CoachProp.WALL -> {
            val wallX = 0.78f * w
            drawRect(pal.propFill, topLeft = Offset(wallX, 0.06f * h), size = Size(w - wallX, floorY - 0.06f * h))
            drawLine(pal.propStroke, Offset(wallX, 0.06f * h), Offset(wallX, floorY), strokeWidth = 6f)
        }
        CoachProp.COUNTER -> {
            val cx = 0.69f * w
            val cy = 0.55f * h
            drawRect(pal.propFill, topLeft = Offset(cx, cy), size = Size(w * 0.22f, floorY - cy))
            drawRoundRect(pal.propStroke, Offset(cx - 12f, cy - 10f), Size(w * 0.25f, 18f), CornerRadius(8f))
            drawLine(pal.propStroke, Offset(cx, cy), Offset(cx, floorY), strokeWidth = 4f)
        }
        CoachProp.BENCH -> {
            val left = 0.24f * w
            val right = 0.64f * w
            val benchY = 0.65f * h
            drawRoundRect(pal.propFill, Offset(left, benchY), Size(right - left, 22f), CornerRadius(10f))
            drawRoundRect(pal.propStroke, Offset(left, benchY), Size(right - left, 22f), CornerRadius(10f), style = Stroke(3f))
            drawLine(pal.propStroke, Offset(left + 20f, benchY + 20f), Offset(left + 20f, floorY), strokeWidth = 10f, cap = StrokeCap.Round)
            drawLine(pal.propStroke, Offset(right - 20f, benchY + 20f), Offset(right - 20f, floorY), strokeWidth = 10f, cap = StrokeCap.Round)
        }
        CoachProp.MAT -> {
            drawRoundRect(
                color = pal.band.copy(alpha = 0.35f),
                topLeft = Offset(0.10f * w, floorY - 10f),
                size = Size(0.80f * w, 14f),
                cornerRadius = CornerRadius(7f),
            )
        }
        CoachProp.STATIONARY_BIKE -> {
            val crank = Offset(BIKE_CRANK_CENTER.x * w, BIKE_CRANK_CENTER.y * h)
            val seat = Offset(0.41f * w, 0.51f * h)
            val stemBase = Offset(0.68f * w, floorY - 12f)
            val handlebar = Offset(0.66f * w, 0.39f * h)
            val rearBase = Offset(0.32f * w, floorY - 12f)
            // Base stabilizer
            drawLine(pal.propStroke, rearBase, stemBase, strokeWidth = 14f, cap = StrokeCap.Round)
            // Flywheel
            val wheelCenter = Offset(0.67f * w, 0.71f * h)
            drawCircle(pal.propFill, radius = s * 0.145f, center = wheelCenter)
            drawCircle(pal.propStroke, radius = s * 0.145f, center = wheelCenter, style = Stroke(width = 7f))
            // Frame
            val frame = Path().apply {
                moveTo(rearBase.x, rearBase.y)
                lineTo(seat.x, seat.y)
                lineTo(crank.x, crank.y)
                lineTo(handlebar.x, handlebar.y)
            }
            drawPath(frame, pal.propStroke, style = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // Seat
            drawRoundRect(pal.propFill, Offset(seat.x - 24f, seat.y - 10f), Size(48f, 16f), CornerRadius(8f))
            // Rotating crank arm & pedals
            val deg = (pose.pedalAngleDeg ?: 0f) * (PI / 180.0)
            val rX = BIKE_CRANK_RADIUS * w
            val rY = BIKE_CRANK_RADIUS * h
            val p1 = Offset(crank.x + (rX * cos(deg)).toFloat(), crank.y + (rY * sin(deg)).toFloat())
            val p2 = Offset(crank.x - (rX * cos(deg)).toFloat(), crank.y - (rY * sin(deg)).toFloat())
            drawLine(pal.equip, p1, p2, strokeWidth = 7f, cap = StrokeCap.Round)
            drawCircle(pal.equip, radius = 9f, center = crank)
            drawLine(pal.equip, Offset(p1.x - 12f, p1.y + 4f), Offset(p1.x + 18f, p1.y + 4f), strokeWidth = 6f, cap = StrokeCap.Round)
            drawLine(pal.equip, Offset(p2.x - 12f, p2.y + 4f), Offset(p2.x + 18f, p2.y + 4f), strokeWidth = 6f, cap = StrokeCap.Round)
        }
    }
}
