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
import androidx.compose.ui.graphics.PathEffect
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
import kotlin.math.hypot
import kotlin.math.sin

private data class CoachPalette(
    val arenaOuter: Color,
    val arenaInner: Color,
    val floor: Color,
    val shadow: Color,
    val propFill: Color,
    val propStroke: Color,
    val skin: Color,
    val skinBack: Color,
    val top: Color,
    val topHighlight: Color,
    val topBack: Color,
    val leggings: Color,
    val leggingsStripe: Color,
    val leggingsBack: Color,
    val hair: Color,
    val hairHighlight: Color,
    val shoeUpper: Color,
    val shoeSole: Color,
    val equip: Color,
    val equipAccent: Color,
    val band: Color,
    val muscleGlow: Color,
    val motionArc: Color,
)

@Composable
private fun rememberCoachPalette(): CoachPalette {
    val dark = isSystemInDarkTheme()
    return remember(dark) {
        if (dark) {
            CoachPalette(
                arenaOuter = Color(0xFF1F192B),
                arenaInner = Color(0xFF2B213A),
                floor = Color(0xFF2B2138),
                shadow = Color(0x66000000),
                propFill = Color(0xFF3E3350),
                propStroke = Color(0xFF6B5B82),
                skin = Color(0xFFE7BA9E),
                skinBack = Color(0xFFC99A7E),
                top = Color(0xFFFF6079),
                topHighlight = Color(0xFFFF93A5),
                topBack = Color(0xFFC83F5B),
                leggings = Color(0xFF1D1D30),
                leggingsStripe = Color(0xFFFF6079),
                leggingsBack = Color(0xFF121220),
                hair = Color(0xFF2D202A),
                hairHighlight = Color(0xFFB5A3AF),
                shoeUpper = Color(0xFFFF7A91),
                shoeSole = Color(0xFFF6F2F5),
                equip = Color(0xFFCBC3D8),
                equipAccent = Color(0xFFFF7A91),
                band = Color(0xFFFF889C),
                muscleGlow = Color(0xFFFF6079),
                motionArc = Color(0xFFFF9AA9),
            )
        } else {
            CoachPalette(
                arenaOuter = Color(0xFFFFF0F3),
                arenaInner = Color(0xFFFFE2E8),
                floor = Color(0xFFEBECF2),
                shadow = Color(0x20180614),
                propFill = Color(0xFFE4E7F0),
                propStroke = Color(0xFFAEB4C8),
                skin = Color(0xFFEBBE9F),
                skinBack = Color(0xFFD2A386),
                top = Color(0xFFFF5572),
                topHighlight = Color(0xFFFF8CA0),
                topBack = Color(0xFFD43A57),
                leggings = Color(0xFF1A1B2E),
                leggingsStripe = Color(0xFFFF6079),
                leggingsBack = Color(0xFF2D2E46),
                hair = Color(0xFF33242E),
                hairHighlight = Color(0xFF9C8996),
                shoeUpper = Color(0xFFFF6079),
                shoeSole = Color(0xFFFFFFFF),
                equip = Color(0xFF2D2D42),
                equipAccent = Color(0xFFFF6079),
                band = Color(0xFFD81B5B),
                muscleGlow = Color(0xFFFF6079),
                motionArc = Color(0xFFD81B5B),
            )
        }
    }
}

@Composable
internal fun AnimatedCoachCard(
    exerciseId: String,
    exerciseName: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    primaryMuscles: List<String> = emptyList(),
    equipment: String? = null,
    category: String? = null,
    showChecklist: Boolean = true,
) {
    val routine = remember(exerciseId, exerciseName, primaryMuscles, equipment, category) {
        CoachCatalog.resolveForAnyExercise(exerciseId, exerciseName, primaryMuscles, equipment, category)
    }
    key(exerciseId, reducedMotion) {
        AnimatedCoachContent(routine, reducedMotion, modifier, compact, showChecklist)
    }
}

/** Lightweight animated coach preview thumbnail for workout plans, library cards, and swap sheets. */
@Composable
internal fun AnimatedCoachThumbnail(
    exerciseId: String,
    exerciseName: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    primaryMuscles: List<String> = emptyList(),
    equipment: String? = null,
    category: String? = null,
    animate: Boolean = true,
) {
    val routine = remember(exerciseId, exerciseName, primaryMuscles, equipment, category) {
        CoachCatalog.resolveForAnyExercise(exerciseId, exerciseName, primaryMuscles, equipment, category)
    }
    val palette = rememberCoachPalette()
    var phase by remember { mutableFloatStateOf(0.28f) }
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
    LaunchedEffect(animate, reducedMotion, resumed, visible, routine) {
        if (!animate || reducedMotion || !resumed || !visible) return@LaunchedEffect
        val durationNs = (routine.cycleSeconds * 1_000_000_000f).coerceAtLeast(1_500_000_000f)
        var lastNs = 0L
        while (animate && !reducedMotion && resumed && visible) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val delta = (nowNs - lastNs).coerceIn(0L, 120_000_000L)
                    phase = (phase + delta / durationNs) % 1f
                }
                lastNs = nowNs
            }
        }
    }
    val sample = CoachCatalog.sample(routine, if (reducedMotion) 0.35f else phase)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.radialGradient(listOf(palette.arenaInner, palette.arenaOuter)))
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                val rootH = coords.findRootCoordinates().size.height
                visible = bounds.bottom > 0 && bounds.top < rootH
            }
            .semantics { contentDescription = "Animated preview of $exerciseName" },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCoachScene(routine, sample.pose, palette, phase = phase, minimal = true)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimatedCoachContent(
    routine: CoachRoutine,
    reducedMotion: Boolean,
    modifier: Modifier,
    compact: Boolean,
    showChecklist: Boolean,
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
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (reducedMotion && !playing) "Coach · Step-by-step" else "Live coach",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Text(
                        sample.breath.label,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            // Flexio-inspired circular arena in Pump House blush pink
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (compact) 186.dp else 224.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.arenaOuter.copy(alpha = 0.52f))
                    .semantics {
                        contentDescription = "${routine.accessibilityDescription} Current cue: ${sample.phaseLabel}. ${sample.activeCue}"
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCoachScene(routine, sample.pose, palette, phase = phase, minimal = false)
                }
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Text(
                        "Pose ${sample.stepIndex + 1}/${sample.stepCount}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            // Synced rep tempo bar
            LinearProgressIndicator(
                progress = { phase.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                color = PumpCoral,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
            )

            // Live synced form cue banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                AnimatedContent(
                    targetState = sample.phaseLabel to sample.activeCue,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "Coach cue",
                ) { (title, cue) ->
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(cue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Play/Pause, stepping, and pace controls (all >=48dp)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = { jumpToStep(sample.stepIndex - 1) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Previous coach step" },
                ) { Text("Prev") }
                Button(
                    onClick = { playing = !playing },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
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

            if (showChecklist) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Form cues", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    routine.formChecklist.take(3).forEach { bullet ->
                        Text("• $bullet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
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

private fun DrawScope.drawCoachScene(
    routine: CoachRoutine,
    pose: CoachPose,
    pal: CoachPalette,
    phase: Float,
    minimal: Boolean,
) {
    val w = size.width
    val h = size.height
    val s = minOf(w, h)
    fun pt(v: Vec2) = Offset(v.x * w, v.y * h)

    // Circular studio arena backdrop (Flexio composition, Pump House pink tones)
    if (!minimal) {
        val arenaRadius = s * 0.45f
        val arenaCenter = Offset(w * 0.5f, h * 0.48f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(pal.arenaInner, pal.arenaOuter),
                center = arenaCenter,
                radius = arenaRadius,
            ),
            radius = arenaRadius,
            center = arenaCenter,
        )
        drawCircle(
            color = pal.muscleGlow.copy(alpha = 0.14f),
            radius = arenaRadius,
            center = arenaCenter,
            style = Stroke(width = 2.2f),
        )
    }

    // Subtle studio floor line & shadow
    val floorY = STUDIO_FLOOR_Y * h
    if (!minimal) {
        drawLine(
            pal.propStroke.copy(alpha = 0.35f),
            Offset(w * 0.08f, floorY),
            Offset(w * 0.92f, floorY),
            strokeWidth = 2.5f,
            cap = StrokeCap.Round,
        )
    }
    val shadowWidth = if (routine.prop == CoachProp.MAT) w * 0.56f else w * 0.30f
    drawOval(
        color = pal.shadow,
        topLeft = Offset(pose.pelvis.x * w - shadowWidth / 2f, floorY - s * 0.012f),
        size = Size(shadowWidth, s * 0.036f),
    )

    // Target-muscle coral-pink glow pulse
    if (!minimal) {
        val pulse = 0.55f + 0.45f * sin(phase * 2.0 * PI).toFloat()
        val glowCenter = when (CoachCatalog.targetZoneFor(routine)) {
            TargetZone.GLUTES_LEGS -> pt(pose.pelvis.lerp(pose.kneeL, 0.35f))
            TargetZone.CALVES_ANKLES -> pt(pose.kneeL.lerp(pose.ankleL, 0.55f))
            TargetZone.SHOULDERS -> pt(pose.shoulderL)
            TargetZone.CHEST_ARMS -> pt(pose.shoulderL.lerp(pose.elbowL, 0.25f))
            TargetZone.UPPER_BACK -> pt(pose.shoulderL.lerp(pose.pelvis, 0.30f))
            TargetZone.CORE_PELVIS -> pt(pose.pelvis.lerp(pose.shoulderL, 0.28f))
            TargetZone.FULL_BODY -> pt(pose.shoulderL.lerp(pose.pelvis, 0.5f))
        }
        val glowRadius = s * (0.105f + pulse * 0.035f + pose.chestExpansion * 1.4f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(pal.muscleGlow.copy(alpha = 0.24f), Color.Transparent),
                center = glowCenter,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = glowCenter,
        )
        // Subtle motion trajectory arc between first and peak keyframe
        if (routine.keyframes.size >= 2) {
            val k0 = routine.keyframes.first().pose
            val k1 = routine.keyframes[routine.keyframes.size / 2].pose
            val startPt = pt(k0.handL)
            val endPt = pt(k1.handL)
            if (hypot(endPt.x - startPt.x, endPt.y - startPt.y) > s * 0.08f) {
                val arc = Path().apply {
                    moveTo(startPt.x, startPt.y)
                    quadraticTo((startPt.x + endPt.x) * 0.5f, minOf(startPt.y, endPt.y) - s * 0.04f, endPt.x, endPt.y)
                }
                drawPath(
                    arc,
                    color = pal.motionArc.copy(alpha = 0.38f),
                    style = Stroke(
                        width = 2.6f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 9f)),
                    ),
                )
            }
        }
    }

    // Studio props behind athlete
    drawProp(routine.prop, routine.view, pose, pal, w, h, s)

    // Seated band row anchor drawn behind front limbs
    if (routine.equipment == CoachEquipment.RESISTANCE_BAND && routine.exerciseId == "band-row") {
        drawLine(pal.band, pt(pose.footL), pt(pose.handL), strokeWidth = s * 0.022f, cap = StrokeCap.Round)
    }

    val isFront = routine.view == CoachView.FRONT

    // Back limbs (anatomically tapered Bézier silhouettes)
    if (!isFront) {
        drawSculptedLimb(pt(pose.pelvis), pt(pose.kneeR), s * 0.056f, s * 0.050f, s * 0.036f, pal.leggingsBack)
        drawSculptedLimb(pt(pose.kneeR), pt(pose.ankleR), s * 0.035f, s * 0.037f, s * 0.022f, pal.leggingsBack)
        drawAthleticShoe(pt(pose.ankleR), pt(pose.footR), s, pal.shoeUpper.copy(alpha = 0.78f), pal.shoeSole.copy(alpha = 0.85f))

        drawSculptedLimb(pt(pose.shoulderR), pt(pose.elbowR), s * 0.032f, s * 0.029f, s * 0.023f, pal.skinBack)
        drawSculptedLimb(pt(pose.elbowR), pt(pose.handR), s * 0.024f, s * 0.021f, s * 0.017f, pal.skinBack)
        drawCircle(pal.skinBack, radius = s * 0.021f, center = pt(pose.handR))
    }

    if (!isFront && routine.equipment == CoachEquipment.DUMBBELL_PAIR) {
        drawDumbbell(pt(pose.handR), s * 0.058f, pal.equip, pal.equipAccent)
    }

    // Contoured torso (coral-pink racerback tank + dark high-waisted leggings)
    drawContouredTorso(pose, isFront, pal, w, h, s)

    // Front / left-right symmetric legs with sculpted quad/calf contours & pink athletic stripe
    val hipL = if (isFront) Offset((pose.pelvis.x - 0.044f) * w, pose.pelvis.y * h) else pt(pose.pelvis)
    val hipR = if (isFront) Offset((pose.pelvis.x + 0.044f) * w, pose.pelvis.y * h) else pt(pose.pelvis)

    drawSculptedLimb(hipL, pt(pose.kneeL), s * 0.059f, s * 0.054f, s * 0.038f, pal.leggings)
    drawSculptedLimb(pt(pose.kneeL), pt(pose.ankleL), s * 0.037f, s * 0.039f, s * 0.023f, pal.leggings)
    drawLine(pal.leggingsStripe.copy(alpha = 0.65f), hipL.lerp(pt(pose.kneeL), 0.12f), pt(pose.kneeL).lerp(pt(pose.ankleL), 0.4f), strokeWidth = (s * 0.008f).coerceAtLeast(1.5f), cap = StrokeCap.Round)
    drawAthleticShoe(pt(pose.ankleL), pt(pose.footL), s, pal.shoeUpper, pal.shoeSole)

    if (isFront) {
        drawSculptedLimb(hipR, pt(pose.kneeR), s * 0.059f, s * 0.054f, s * 0.038f, pal.leggings)
        drawSculptedLimb(pt(pose.kneeR), pt(pose.ankleR), s * 0.037f, s * 0.039f, s * 0.023f, pal.leggings)
        drawAthleticShoe(pt(pose.ankleR), pt(pose.footR), s, pal.shoeUpper, pal.shoeSole)
    }

    // Neck + sculpted head + headband + dynamic swaying ponytail
    drawExpressiveHead(pose, isFront, pal, w, h, s, phase)

    // Front / symmetric arms (bare sculpted shoulders & forearms in sporty sleeveless tank)
    drawSculptedLimb(pt(pose.shoulderL), pt(pose.elbowL), s * 0.034f, s * 0.031f, s * 0.025f, pal.skin)
    drawCircle(pal.top, radius = s * 0.030f, center = pt(pose.shoulderL))
    drawSculptedLimb(pt(pose.elbowL), pt(pose.handL), s * 0.025f, s * 0.022f, s * 0.018f, pal.skin)
    drawCircle(pal.skin, radius = s * 0.023f, center = pt(pose.handL))

    if (isFront) {
        drawSculptedLimb(pt(pose.shoulderR), pt(pose.elbowR), s * 0.034f, s * 0.031f, s * 0.025f, pal.skin)
        drawCircle(pal.top, radius = s * 0.030f, center = pt(pose.shoulderR))
        drawSculptedLimb(pt(pose.elbowR), pt(pose.handR), s * 0.025f, s * 0.022f, s * 0.018f, pal.skin)
        drawCircle(pal.skin, radius = s * 0.023f, center = pt(pose.handR))
    }

    // Front equipment overlays
    when (routine.equipment) {
        CoachEquipment.DUMBBELL_PAIR -> drawDumbbell(pt(pose.handL), s * 0.062f, pal.equip, pal.equipAccent)
        CoachEquipment.DUMBBELL_SINGLE -> drawDumbbell(pt(pose.handL), s * 0.064f, pal.equip, pal.equipAccent)
        CoachEquipment.KETTLEBELL -> drawKettlebell(pt(pose.handL), s * 0.090f, pal.equip, pal.equipAccent)
        CoachEquipment.BARBELL -> drawBarbell(pt(pose.handL), s * 0.148f, pal.equip, pal.equipAccent)
        CoachEquipment.RESISTANCE_BAND -> {
            if (routine.exerciseId != "band-row") {
                drawLine(pal.band, pt(pose.handL), pt(pose.handR), strokeWidth = s * 0.022f, cap = StrokeCap.Round)
            }
        }
        CoachEquipment.NONE -> Unit
    }
}

private fun DrawScope.drawSculptedLimb(
    a: Offset,
    b: Offset,
    rStart: Float,
    rMid: Float,
    rEnd: Float,
    color: Color,
) {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    val mid = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
    val path = Path().apply {
        moveTo(a.x + nx * rStart, a.y + ny * rStart)
        quadraticTo(mid.x + nx * rMid, mid.y + ny * rMid, b.x + nx * rEnd, b.y + ny * rEnd)
        lineTo(b.x - nx * rEnd, b.y - ny * rEnd)
        quadraticTo(mid.x - nx * rMid, mid.y - ny * rMid, a.x - nx * rStart, a.y - ny * rStart)
        close()
    }
    drawPath(path, color)
    drawCircle(color, radius = rStart * 0.96f, center = a)
    drawCircle(color, radius = rEnd * 0.96f, center = b)
}

private fun DrawScope.drawContouredTorso(
    pose: CoachPose,
    isFront: Boolean,
    pal: CoachPalette,
    w: Float,
    h: Float,
    s: Float,
) {
    fun pt(v: Vec2) = Offset(v.x * w, v.y * h)
    val swell = pose.chestExpansion * s * 0.50f
    if (isFront) {
        val shL = pt(pose.shoulderL)
        val shR = pt(pose.shoulderR)
        val pel = pt(pose.pelvis)
        val midY = (shL.y + pel.y) * 0.54f
        val waistHalf = ((shR.x - shL.x) * 0.34f + swell * 0.5f).coerceAtLeast(s * 0.055f)
        val hipHalf = ((shR.x - shL.x) * 0.45f).coerceAtLeast(s * 0.070f)
        val tank = Path().apply {
            moveTo(shL.x - swell * 0.2f, shL.y - s * 0.006f)
            lineTo(shR.x + swell * 0.2f, shR.y - s * 0.006f)
            cubicTo(shR.x, midY * 0.85f, pel.x + waistHalf * 1.15f, midY, pel.x + waistHalf, pel.y - s * 0.025f)
            lineTo(pel.x - waistHalf, pel.y - s * 0.025f)
            cubicTo(pel.x - waistHalf * 1.15f, midY, shL.x, midY * 0.85f, shL.x - swell * 0.2f, shL.y - s * 0.006f)
            close()
        }
        drawPath(tank, Brush.verticalGradient(listOf(pal.topHighlight, pal.top)))
        val shorts = Path().apply {
            moveTo(pel.x - waistHalf, pel.y - s * 0.032f)
            lineTo(pel.x + waistHalf, pel.y - s * 0.032f)
            lineTo(pel.x + hipHalf, pel.y + s * 0.038f)
            lineTo(pel.x - hipHalf, pel.y + s * 0.038f)
            close()
        }
        drawPath(shorts, pal.leggings)
    } else {
        val sh = pt(pose.shoulderL)
        val pel = pt(pose.pelvis)
        val dx = pel.x - sh.x
        val dy = pel.y - sh.y
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val waist = Offset(sh.x + dx * 0.68f, sh.y + dy * 0.68f)
        val tank = Path().apply {
            moveTo(sh.x + nx * (s * 0.056f + swell), sh.y + ny * (s * 0.056f + swell))
            quadraticTo(
                waist.x + nx * (s * 0.048f + swell * 0.7f),
                waist.y + ny * (s * 0.048f + swell * 0.7f),
                waist.x + nx * s * 0.045f,
                waist.y + ny * s * 0.045f,
            )
            lineTo(waist.x - nx * s * 0.046f, waist.y - ny * s * 0.046f)
            quadraticTo(
                sh.x - nx * s * 0.052f,
                sh.y - ny * s * 0.052f,
                sh.x - nx * s * 0.054f,
                sh.y - ny * s * 0.054f,
            )
            close()
        }
        drawPath(tank, Brush.linearGradient(listOf(pal.topHighlight, pal.top), sh, waist))
        drawSculptedLimb(waist, pel, s * 0.048f, s * 0.056f, s * 0.058f, pal.leggings)
    }
}

private fun DrawScope.drawExpressiveHead(
    pose: CoachPose,
    isFront: Boolean,
    pal: CoachPalette,
    w: Float,
    h: Float,
    s: Float,
    phase: Float,
) {
    fun pt(v: Vec2) = Offset(v.x * w, v.y * h)
    val neck = pt(pose.neck)
    val head = pt(pose.head)
    val r = s * 0.064f
    drawSculptedLimb(neck, head, s * 0.024f, s * 0.022f, s * 0.020f, pal.skin)

    // Swaying ponytail behind head
    val sway = sin(phase * 2.0 * PI).toFloat() * s * 0.012f
    val ponyRoot = if (isFront) Offset(head.x, head.y - r * 0.90f) else Offset(head.x - r * 0.85f, head.y - r * 0.28f)
    val pony = Path().apply {
        moveTo(ponyRoot.x, ponyRoot.y - r * 0.24f)
        quadraticTo(
            ponyRoot.x - (if (isFront) 0f else r * 1.1f),
            ponyRoot.y + r * 0.15f + sway * 0.5f,
            ponyRoot.x - (if (isFront) r * 0.2f else r * 1.25f),
            ponyRoot.y + r * 1.15f + sway,
        )
        quadraticTo(
            ponyRoot.x - (if (isFront) 0f else r * 0.55f),
            ponyRoot.y + r * 0.55f,
            ponyRoot.x + r * 0.1f,
            ponyRoot.y + r * 0.15f,
        )
        close()
    }
    drawPath(pony, pal.hair)

    // Head silhouette
    drawCircle(pal.skin, radius = r, center = head)

    // Hair cap
    val hairOffset = if (isFront) Offset(head.x, head.y - r * 0.30f) else Offset(head.x - r * 0.22f, head.y - r * 0.26f)
    drawArc(
        color = pal.hair,
        startAngle = if (isFront) 185f else 112f,
        sweepAngle = if (isFront) 170f else 172f,
        useCenter = true,
        topLeft = Offset(hairOffset.x - r * 0.92f, hairOffset.y - r * 0.72f),
        size = Size(r * 1.84f, r * 1.48f),
    )
    // Silver highlight strand
    drawArc(
        color = pal.hairHighlight,
        startAngle = if (isFront) 225f else 188f,
        sweepAngle = 55f,
        useCenter = false,
        topLeft = Offset(head.x - r * 0.88f, head.y - r * 0.90f),
        size = Size(r * 1.76f, r * 1.62f),
        style = Stroke(width = (s * 0.010f).coerceAtLeast(1.2f), cap = StrokeCap.Round),
    )
    // Sporty coral-pink headband along hairline
    drawLine(
        color = pal.top,
        start = Offset(head.x - r * (if (isFront) 0.72f else 0.76f), head.y - r * 0.48f),
        end = Offset(head.x + r * (if (isFront) 0.72f else 0.56f), head.y - r * 0.56f),
        strokeWidth = (s * 0.014f).coerceAtLeast(2f),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawAthleticShoe(ankle: Offset, toe: Offset, s: Float, upper: Color, sole: Color) {
    drawLine(sole, Offset(ankle.x, ankle.y + s * 0.020f), Offset(toe.x, toe.y + s * 0.020f), strokeWidth = s * 0.024f, cap = StrokeCap.Round)
    drawLine(upper, ankle, toe, strokeWidth = s * 0.036f, cap = StrokeCap.Round)
}

private fun DrawScope.drawDumbbell(hand: Offset, length: Float, body: Color, accent: Color) {
    val half = length * 0.42f
    drawLine(body, Offset(hand.x - half, hand.y), Offset(hand.x + half, hand.y), strokeWidth = length * 0.18f, cap = StrokeCap.Round)
    drawRoundRect(body, Offset(hand.x - half - length * 0.14f, hand.y - length * 0.25f), Size(length * 0.24f, length * 0.50f), CornerRadius(6f))
    drawRoundRect(body, Offset(hand.x + half - length * 0.10f, hand.y - length * 0.25f), Size(length * 0.24f, length * 0.50f), CornerRadius(6f))
    drawCircle(accent, radius = length * 0.07f, center = Offset(hand.x - half, hand.y))
    drawCircle(accent, radius = length * 0.07f, center = Offset(hand.x + half, hand.y))
}

private fun DrawScope.drawKettlebell(hand: Offset, size: Float, body: Color, accent: Color) {
    val bellCenter = Offset(hand.x, hand.y + size * 0.34f)
    drawArc(
        color = body,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(hand.x - size * 0.22f, hand.y - size * 0.06f),
        size = Size(size * 0.44f, size * 0.44f),
        style = Stroke(width = size * 0.09f),
    )
    drawCircle(body, radius = size * 0.28f, center = bellCenter)
    drawCircle(accent, radius = size * 0.09f, center = bellCenter)
}

private fun DrawScope.drawBarbell(hand: Offset, width: Float, body: Color, accent: Color) {
    val half = width * 0.5f
    drawLine(body, Offset(hand.x - half, hand.y), Offset(hand.x + half, hand.y), strokeWidth = width * 0.055f, cap = StrokeCap.Round)
    drawRoundRect(accent, Offset(hand.x - half - width * 0.06f, hand.y - width * 0.20f), Size(width * 0.09f, width * 0.40f), CornerRadius(6f))
    drawRoundRect(accent, Offset(hand.x + half - width * 0.03f, hand.y - width * 0.20f), Size(width * 0.09f, width * 0.40f), CornerRadius(6f))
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
                drawLine(pal.propStroke, Offset(leftX + 12f, seatY + 12f), Offset(leftX + 12f, floorY), strokeWidth = 8f, cap = StrokeCap.Round)
                drawLine(pal.propStroke, Offset(rightX - 12f, seatY + 12f), Offset(rightX - 12f, floorY), strokeWidth = 8f, cap = StrokeCap.Round)
            } else {
                val seatLeft = 0.34f * w
                val seatRight = 0.51f * w
                val seatY = 0.64f * h
                drawLine(pal.propStroke, Offset(seatLeft, 0.31f * h), Offset(seatLeft, seatY), strokeWidth = 10f, cap = StrokeCap.Round)
                drawRoundRect(pal.propFill, Offset(seatLeft - 6f, seatY - 6f), Size(seatRight - seatLeft + 16f, 16f), CornerRadius(9f))
                drawLine(pal.propStroke, Offset(seatLeft, seatY + 4f), Offset(seatRight + 4f, seatY + 4f), strokeWidth = 7f, cap = StrokeCap.Round)
                drawLine(pal.propStroke, Offset(seatLeft + 4f, seatY + 6f), Offset(seatLeft + 4f, floorY), strokeWidth = 8f, cap = StrokeCap.Round)
                drawLine(pal.propStroke, Offset(seatRight, seatY + 6f), Offset(seatRight, floorY), strokeWidth = 8f, cap = StrokeCap.Round)
            }
        }
        CoachProp.WALL -> {
            val wallX = 0.78f * w
            drawRect(pal.propFill, topLeft = Offset(wallX, 0.08f * h), size = Size(w - wallX, floorY - 0.08f * h))
            drawLine(pal.propStroke, Offset(wallX, 0.08f * h), Offset(wallX, floorY), strokeWidth = 5f)
        }
        CoachProp.COUNTER -> {
            val cx = 0.69f * w
            val cy = 0.55f * h
            drawRect(pal.propFill, topLeft = Offset(cx, cy), size = Size(w * 0.22f, floorY - cy))
            drawRoundRect(pal.propStroke, Offset(cx - 12f, cy - 10f), Size(w * 0.25f, 16f), CornerRadius(8f))
            drawLine(pal.propStroke, Offset(cx, cy), Offset(cx, floorY), strokeWidth = 4f)
        }
        CoachProp.BENCH -> {
            val left = 0.24f * w
            val right = 0.64f * w
            val benchY = 0.65f * h
            drawRoundRect(pal.propFill, Offset(left, benchY), Size(right - left, 20f), CornerRadius(10f))
            drawRoundRect(pal.propStroke, Offset(left, benchY), Size(right - left, 20f), CornerRadius(10f), style = Stroke(3f))
            drawLine(pal.propStroke, Offset(left + 20f, benchY + 18f), Offset(left + 20f, floorY), strokeWidth = 9f, cap = StrokeCap.Round)
            drawLine(pal.propStroke, Offset(right - 20f, benchY + 18f), Offset(right - 20f, floorY), strokeWidth = 9f, cap = StrokeCap.Round)
        }
        CoachProp.MAT -> {
            drawRoundRect(
                color = pal.top.copy(alpha = 0.30f),
                topLeft = Offset(0.10f * w, floorY - 9f),
                size = Size(0.80f * w, 12f),
                cornerRadius = CornerRadius(6f),
            )
        }
        CoachProp.STATIONARY_BIKE -> {
            val crank = Offset(BIKE_CRANK_CENTER.x * w, BIKE_CRANK_CENTER.y * h)
            val seat = Offset(0.41f * w, 0.51f * h)
            val stemBase = Offset(0.68f * w, floorY - 10f)
            val handlebar = Offset(0.66f * w, 0.39f * h)
            val rearBase = Offset(0.32f * w, floorY - 10f)
            drawLine(pal.propStroke, rearBase, stemBase, strokeWidth = 12f, cap = StrokeCap.Round)
            val wheelCenter = Offset(0.67f * w, 0.71f * h)
            drawCircle(pal.propFill, radius = s * 0.14f, center = wheelCenter)
            drawCircle(pal.propStroke, radius = s * 0.14f, center = wheelCenter, style = Stroke(width = 6f))
            val frame = Path().apply {
                moveTo(rearBase.x, rearBase.y)
                lineTo(seat.x, seat.y)
                lineTo(crank.x, crank.y)
                lineTo(handlebar.x, handlebar.y)
            }
            drawPath(frame, pal.propStroke, style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawRoundRect(pal.propFill, Offset(seat.x - 22f, seat.y - 9f), Size(44f, 15f), CornerRadius(8f))
            val deg = (pose.pedalAngleDeg ?: 0f) * (PI / 180.0)
            val rX = BIKE_CRANK_RADIUS * w
            val rY = BIKE_CRANK_RADIUS * h
            val p1 = Offset(crank.x + (rX * cos(deg)).toFloat(), crank.y + (rY * sin(deg)).toFloat())
            val p2 = Offset(crank.x - (rX * cos(deg)).toFloat(), crank.y - (rY * sin(deg)).toFloat())
            drawLine(pal.equip, p1, p2, strokeWidth = 6f, cap = StrokeCap.Round)
            drawCircle(pal.equipAccent, radius = 8f, center = crank)
            drawLine(pal.equip, Offset(p1.x - 10f, p1.y + 4f), Offset(p1.x + 14f, p1.y + 4f), strokeWidth = 5f, cap = StrokeCap.Round)
            drawLine(pal.equip, Offset(p2.x - 10f, p2.y + 4f), Offset(p2.x + 14f, p2.y + 4f), strokeWidth = 5f, cap = StrokeCap.Round)
        }
    }
}

private fun Offset.lerp(other: Offset, t: Float) = Offset(x + (other.x - x) * t, y + (other.y - y) * t)
