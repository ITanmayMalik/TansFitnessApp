package com.alderrhythm.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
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
    val dark = LocalIsDark.current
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

/** Phase 0..1 of a looping routine, advanced every frame while the screen is visible and resumed. */
@Composable
private fun rememberCoachClock(
    routine: CoachRoutine,
    playing: Boolean,
    speed: Float,
    startPhase: Float,
): Pair<MutableFloatState, MutableState<Boolean>> {
    val phase = remember(routine) { mutableFloatStateOf(startPhase) }
    val visible = remember { mutableStateOf(true) }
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
    LaunchedEffect(playing, resumed, visible.value, speed, routine) {
        if (!playing || !resumed || !visible.value) return@LaunchedEffect
        val durationNs = (routine.cycleSeconds / speed * 1_000_000_000f).coerceAtLeast(1_000_000_000f)
        var lastNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val delta = (nowNs - lastNs).coerceIn(0L, 100_000_000L)
                    phase.floatValue = (phase.floatValue + delta / durationNs) % 1f
                }
                lastNs = nowNs
            }
        }
    }
    return phase to visible
}

/** The live coach. Prefers hyper-realistic studio motion frames when bundled, with instant vector fallback. */
@Composable
internal fun AnimatedCoachCard(
    exerciseId: String,
    exerciseName: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    fillAvailableSpace: Boolean = false,
) {
    val mediaCatalog by rememberMediaCatalog()
    val media = mediaCatalog?.find(exerciseId)?.takeIf { it.isMotionLoop }
    val routine = remember(exerciseId, exerciseName) {
        CoachCatalog.findExact(exerciseId, exerciseName)
    }
    if (media == null && routine == null) return

    key(exerciseId, reducedMotion, media != null) {
        var playing by remember { mutableStateOf(!reducedMotion) }
        var manualFrame by remember { mutableStateOf<Int?>(null) }
        var activePhotoFrame by remember { mutableIntStateOf(0) }
        var photoLoaded by remember { mutableStateOf(false) }

        val palette = rememberCoachPalette()
        val (phase, visible) = if (routine != null) {
            rememberCoachClock(routine, playing && !photoLoaded, 1f, 0f)
        } else {
            remember { mutableFloatStateOf(0f) } to remember { mutableStateOf(true) }
        }
        val allFrames = routine?.keyframes.orEmpty()
        val keyframes = if (allFrames.size > 1 && allFrames.last().pose == allFrames.first().pose) allFrames.dropLast(1) else allFrames
        val step by remember(routine) {
            derivedStateOf {
                if (keyframes.isEmpty()) 0
                else keyframes.indexOfLast { it.progress <= phase.floatValue }.coerceAtLeast(0)
            }
        }

        fun jumpTo(direction: Int) {
            playing = false
            if (media != null && media.frames.isNotEmpty()) {
                val next = (activePhotoFrame + direction + media.frames.size) % media.frames.size
                activePhotoFrame = next
                manualFrame = next
            } else if (keyframes.isNotEmpty()) {
                phase.floatValue = keyframes[(step + direction + keyframes.size) % keyframes.size].progress
            }
        }

        Surface(
            modifier = modifier
                .fillMaxWidth()
                .then(if (fillAvailableSpace) Modifier.fillMaxSize() else Modifier.aspectRatio(1.0f))
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInWindow()
                    visible.value = bounds.bottom > 0 && bounds.top < coords.findRootCoordinates().size.height
                },
            shape = RoundedCornerShape(28.dp),
            color = palette.arenaOuter,
        ) {
            Box(Modifier.fillMaxSize()) {
                if (routine != null && !photoLoaded) {
                    Canvas(
                        Modifier.fillMaxSize()
                            .clickable(role = Role.Button, onClickLabel = if (playing) "Pause the coach" else "Play the coach") {
                                playing = !playing
                                if (playing) manualFrame = null else manualFrame = activePhotoFrame
                            }.semantics { contentDescription = routine.accessibilityDescription },
                    ) {
                        val progress = phase.floatValue
                        drawCoachScene(routine, CoachCatalog.sample(routine, progress).pose, palette, progress, minimal = false)
                    }
                }
                if (media != null) {
                    PhotorealMotionStage(
                        media = media,
                        exerciseName = exerciseName,
                        playing = playing,
                        frameIndexOverride = manualFrame,
                        modifier = Modifier.fillMaxSize()
                            .clickable(role = Role.Button, onClickLabel = if (playing) "Pause demo" else "Play demo") {
                                playing = !playing
                                if (playing) manualFrame = null else manualFrame = activePhotoFrame
                            },
                        onFrameChanged = { activePhotoFrame = it },
                        onLoadedState = { photoLoaded = it },
                    )
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoachButton(RhythmSymbol.BACK, "Previous pose") { jumpTo(-1) }
                    CoachButton(if (playing) RhythmSymbol.PAUSE else RhythmSymbol.PLAY, if (playing) "Pause" else "Play") {
                        playing = !playing
                        if (playing) manualFrame = null else manualFrame = activePhotoFrame
                    }
                    CoachButton(RhythmSymbol.NEXT, "Next pose") { jumpTo(1) }
                }
            }
        }
    }
}

@Composable
private fun CoachButton(symbol: RhythmSymbol, description: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) { RhythmIcon(symbol, Modifier.size(20.dp)) }
    }
}

/** Small looping preview for plan rows, library cards and swap lists. */
@Composable
internal fun AnimatedCoachThumbnail(
    exerciseId: String,
    exerciseName: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val mediaCatalog by rememberMediaCatalog()
    val media = mediaCatalog?.find(exerciseId)?.takeIf { it.isMotionLoop }
    val routine = remember(exerciseId, exerciseName) {
        CoachCatalog.findExact(exerciseId, exerciseName)
    }
    if (media == null && routine == null) return

    val palette = rememberCoachPalette()
    var photoLoaded by remember(exerciseId, media != null) { mutableStateOf(false) }
    val moving = animate && !reducedMotion
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.radialGradient(listOf(palette.arenaInner, palette.arenaOuter)))
            .semantics { contentDescription = "Animated preview of $exerciseName" },
    ) {
        if (routine != null && !photoLoaded) {
            val (phase, visible) = rememberCoachClock(routine, moving, 0.8f, 0.28f)
            Canvas(
                Modifier.fillMaxSize().onGloballyPositioned { coords ->
                    val bounds = coords.boundsInWindow()
                    visible.value = bounds.bottom > 0 && bounds.top < coords.findRootCoordinates().size.height
                },
            ) {
                val shown = if (moving) phase.floatValue else 0.35f
                drawCoachScene(routine, CoachCatalog.sample(routine, shown).pose, palette, shown, minimal = true)
            }
        }
        if (media != null) {
            PhotorealThumbnail(
                media = media,
                exerciseName = exerciseName,
                animate = animate,
                reducedMotion = reducedMotion,
                modifier = Modifier.fillMaxSize(),
                onLoadedState = { photoLoaded = it },
            )
        }
    }
}


/**
 * Draws the coach in a centred square so one unit is the same length across and down; combined with the
 * fixed bone lengths of [BodyModel] this keeps every proportion true at any card size.
 */
private fun DrawScope.drawCoachScene(
    routine: CoachRoutine,
    pose: CoachPose,
    pal: CoachPalette,
    phase: Float,
    minimal: Boolean,
) {
    val s = minOf(size.width, size.height)
    // Minimal thumbnails frame the figure tighter so it fills the tile.
    val zoom = if (minimal) 1.04f else 1f
    translate((size.width - s) / 2f, (size.height - s) / 2f) {
        val focus = Offset(s * 0.5f, s * (if (minimal) 0.5f else 0.46f))
        val zs = s * zoom
        fun pt(v: Vec2) = Offset(focus.x + (v.x - 0.5f) * zs, focus.y + (v.y - 0.5f) * zs)
        val u = zs / 400f
        val floorY = pt(Vec2(0f, STUDIO_FLOOR_Y)).y

        if (!minimal) {
            val centre = Offset(s * 0.5f, s * 0.46f)
            drawCircle(
                Brush.radialGradient(listOf(pal.arenaInner, pal.arenaOuter), centre, s * 0.47f),
                radius = s * 0.47f,
                center = centre,
            )
            drawLine(pal.propStroke.copy(alpha = 0.30f), Offset(s * 0.12f, floorY), Offset(s * 0.88f, floorY), 2f * u, StrokeCap.Round)
        }
        val lowest = maxOf(pose.footL.y, pose.footR.y)
        val lift = ((STUDIO_FLOOR_Y - lowest) * 6f).coerceIn(0f, 1f)
        val shadowW = (if (routine.prop == CoachProp.MAT) 0.58f else 0.30f) * zs * (1f - 0.25f * lift)
        drawOval(
            pal.shadow,
            Offset(pt(pose.pelvis).x - shadowW / 2f, floorY - zs * 0.010f),
            Size(shadowW, zs * 0.030f),
        )

        drawProp(routine, pose, pal, zs, ::pt, floorY, u)

        val front = routine.view == CoachView.FRONT
        val breathe = pose.chestExpansion * zs * 0.45f

        if (routine.equipment == CoachEquipment.RESISTANCE_BAND && routine.exerciseId == "band-row") {
            drawLine(pal.band, pt(pose.footL), pt(pose.handL), zs * 0.010f, StrokeCap.Round)
        }

        // Far side first so the near side overlaps it.
        if (!front) {
            limb(pt(pose.pelvis), pt(pose.kneeR), zs * 0.033f, zs * 0.030f, zs * 0.022f, pal.leggingsBack)
            limb(pt(pose.kneeR), pt(pose.ankleR), zs * 0.022f, zs * 0.023f, zs * 0.014f, pal.leggingsBack)
            shoe(pt(pose.ankleR), pt(pose.footR), zs, pal.shoeUpper.copy(alpha = 0.8f), pal.shoeSole.copy(alpha = 0.85f))
            limb(pt(pose.shoulderR), pt(pose.elbowR), zs * 0.021f, zs * 0.020f, zs * 0.016f, pal.skinBack)
            limb(pt(pose.elbowR), pt(pose.handR), zs * 0.016f, zs * 0.015f, zs * 0.011f, pal.skinBack)
            drawCircle(pal.skinBack, zs * 0.014f, pt(pose.handR))
            if (routine.equipment == CoachEquipment.DUMBBELL_PAIR) rotate(pose.gripAngleR, pt(pose.handR)) { drawDumbbell(pt(pose.handR), zs * 0.075f, pal.equip, pal.equipAccent) }
        }

        torso(pose, front, pal, zs, breathe, ::pt)

        val hipHalf = if (front) BodyModel.HIP_HALF * zs else 0f
        val hipL = pt(pose.pelvis).let { Offset(it.x - hipHalf, it.y) }
        val hipR = pt(pose.pelvis).let { Offset(it.x + hipHalf, it.y) }
        limb(hipL, pt(pose.kneeL), zs * 0.034f, zs * 0.031f, zs * 0.023f, pal.leggings)
        limb(pt(pose.kneeL), pt(pose.ankleL), zs * 0.023f, zs * 0.024f, zs * 0.014f, pal.leggings)
        shoe(pt(pose.ankleL), pt(pose.footL), zs, pal.shoeUpper, pal.shoeSole)
        if (front) {
            limb(hipR, pt(pose.kneeR), zs * 0.034f, zs * 0.031f, zs * 0.023f, pal.leggings)
            limb(pt(pose.kneeR), pt(pose.ankleR), zs * 0.023f, zs * 0.024f, zs * 0.014f, pal.leggings)
            shoe(pt(pose.ankleR), pt(pose.footR), zs, pal.shoeUpper, pal.shoeSole)
        }

        head(pose, front, pal, zs, phase, ::pt)

        arm(pt(pose.shoulderL), pt(pose.elbowL), pt(pose.handL), zs, pal, pose.gripAngleL)
        if (front) arm(pt(pose.shoulderR), pt(pose.elbowR), pt(pose.handR), zs, pal, pose.gripAngleR)

        when (routine.equipment) {
            CoachEquipment.DUMBBELL_PAIR -> {
                rotate(pose.gripAngleL, pt(pose.handL)) { drawDumbbell(pt(pose.handL), zs * 0.075f, pal.equip, pal.equipAccent) }
                if (front) rotate(pose.gripAngleR, pt(pose.handR)) { drawDumbbell(pt(pose.handR), zs * 0.075f, pal.equip, pal.equipAccent) }
            }
            CoachEquipment.DUMBBELL_SINGLE -> rotate(pose.gripAngleL, pt(pose.handL)) { drawDumbbell(pt(pose.handL), zs * 0.075f, pal.equip, pal.equipAccent) }
            CoachEquipment.KETTLEBELL_PAIR -> {
                drawKettlebell(pt(pose.handL), zs * .10f, pal.equip, pal.equipAccent)
                drawKettlebell(pt(pose.handR), zs * .10f, pal.equip, pal.equipAccent)
            }
            CoachEquipment.JUMP_ROPE -> {
                val angle=(pose.pedalAngleDeg ?: 0f)*PI/180.0
                val a=pt(pose.handL);val b=pt(pose.handR)
                val middle=(a+b)/2f
                val ropeY=pt(Vec2(.5f,if(cos(angle)>=0).55f+.31f*cos(angle).toFloat() else .55f+.49f*cos(angle).toFloat())).y
                val rope=Path().apply {
                    moveTo(a.x,a.y)
                    quadraticTo(middle.x,2f*ropeY-middle.y,b.x,b.y)
                }
                drawPath(rope,pal.equipAccent,style=Stroke(zs*.006f,cap=StrokeCap.Round))
                drawLine(pal.equip,a-Offset(0f,zs*.015f),a+Offset(0f,zs*.015f),zs*.015f,StrokeCap.Round)
                drawLine(pal.equip,b-Offset(0f,zs*.015f),b+Offset(0f,zs*.015f),zs*.015f,StrokeCap.Round)
            }
            CoachEquipment.LANDMINE -> {
                val grip = pt(pose.handL)
                val anchor = pt(Vec2(.15f,.84f))
                drawLine(pal.equip, anchor, grip, zs*.014f, StrokeCap.Round)
                drawCircle(pal.equip, zs*.055f, grip)
                drawCircle(pal.equipAccent, zs*.04f, grip, style=Stroke(zs*.006f))
            }
            CoachEquipment.EZ_BAR -> {
                val a = pt(pose.handL)
                val b = pt(pose.handR)
                val center = (a + b) / 2f
                val path = Path().apply {
                    moveTo(center.x - zs * .19f, center.y)
                    lineTo(center.x - zs * .11f, center.y)
                    lineTo(center.x - zs * .07f, center.y - zs * .018f)
                    lineTo(center.x, center.y)
                    lineTo(center.x + zs * .07f, center.y - zs * .018f)
                    lineTo(center.x + zs * .11f, center.y)
                    lineTo(center.x + zs * .19f, center.y)
                }
                drawPath(path, pal.equip, style = Stroke(zs * .012f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawLine(pal.equipAccent, center - Offset(zs * .16f, zs * .04f), center - Offset(zs * .16f, -zs * .04f), zs * .025f)
                drawLine(pal.equipAccent, center + Offset(zs * .16f, -zs * .04f), center + Offset(zs * .16f, zs * .04f), zs * .025f)
            }
            CoachEquipment.KETTLEBELL -> drawKettlebell(pt(pose.handL), zs * 0.10f, pal.equip, pal.equipAccent)
            CoachEquipment.BARBELL -> {
                val grip = pt(pose.handL)
                if (front) {
                    drawBarbell((grip + pt(pose.handR)) / 2f, zs * 0.38f, pal.equip, pal.equipAccent)
                } else {
                    val radius = zs * if (routine.exerciseId == "barbell-deadlift") 0.082f else 0.054f
                    drawCircle(pal.equip, radius, grip)
                    drawCircle(pal.equipAccent, radius * 0.80f, grip, style = Stroke(zs * 0.006f))
                    drawCircle(pal.propStroke, radius * 0.20f, grip)
                }
            }
            CoachEquipment.RESISTANCE_BAND -> if (routine.bandAnchor != CoachBandAnchor.HANDS) {
                fun band(a: Vec2,b: Vec2) = drawLine(pal.band,pt(a),pt(b),zs*.010f,StrokeCap.Round)
                when(routine.bandAnchor) {
                    CoachBandAnchor.FEET_HANDS -> { band(pose.footL,pose.handL); band(pose.footR,pose.handR) }
                    CoachBandAnchor.FOOT_NECK -> { band(pose.footL,pose.neck); band(pose.footR,pose.neck) }
                    CoachBandAnchor.POST_NECK -> band(routine.anchorPoint,pose.neck)
                    CoachBandAnchor.POST_HANDS -> { band(routine.anchorPoint,pose.handL); band(routine.anchorPoint,pose.handR) }
                    CoachBandAnchor.POST_ANKLE -> band(routine.anchorPoint,pose.ankleL)
                    CoachBandAnchor.HIP_BELT -> { band(Vec2(.20f,.84f),pose.pelvis); band(pose.pelvis,Vec2(.77f,.84f)) }
                    CoachBandAnchor.LEG_LOOPS -> { band(pose.ankleL,pose.ankleR); band(pose.kneeL,pose.kneeR) }
                    CoachBandAnchor.FOOT_HANDS -> { band(pose.footL,pose.handL); band(pose.footL,pose.handR) }
                    CoachBandAnchor.HANDS -> Unit
                }
            } else when (routine.exerciseId) {
                    "band-press" -> {
                        val anchor = pt(pose.shoulderL.lerp(pose.pelvis, 0.25f))
                        drawLine(pal.band, anchor, pt(pose.handL), zs * 0.010f, StrokeCap.Round)
                    }
                    "band-row" -> Unit
                    else -> drawLine(pal.band, pt(pose.handL), pt(pose.handR), zs * 0.010f, StrokeCap.Round)
                }
            CoachEquipment.MEDICINE_BALL -> {
                val center = pt(pose.propPoint ?: pose.handL.lerp(pose.handR, .5f))
                val radius = zs * .052f
                drawCircle(pal.equip, radius, center)
                drawCircle(pal.equipAccent, radius, center, style = Stroke(zs * .005f))
                drawLine(pal.equipAccent, center - Offset(radius, 0f), center + Offset(radius, 0f), zs * .004f)
                drawLine(pal.equipAccent, center - Offset(0f, radius), center + Offset(0f, radius), zs * .004f)
            }
            CoachEquipment.POLE -> {
                val a = pt(pose.handL)
                val b = pt(pose.handR)
                val dx = b.x - a.x
                val dy = b.y - a.y
                val dist = hypot(dx, dy)
                val (start, end) = if (dist > zs * 0.04f) {
                    val ux = dx / dist
                    val uy = dy / dist
                    val ext = zs * 0.09f
                    Offset(a.x - ux * ext, a.y - uy * ext) to Offset(b.x + ux * ext, b.y + uy * ext)
                } else {
                    val mid = (a + b) / 2f
                    Offset(mid.x - zs * 0.14f, mid.y + zs * 0.025f) to Offset(mid.x + zs * 0.14f, mid.y - zs * 0.025f)
                }
                drawLine(pal.equip, start, end, zs * 0.011f, StrokeCap.Round)
                drawCircle(pal.equipAccent, zs * 0.008f, start)
                drawCircle(pal.equipAccent, zs * 0.008f, end)
            }
            CoachEquipment.NONE -> Unit
        }
    }
}

private fun DrawScope.arm(shoulder: Offset, elbow: Offset, hand: Offset, zs: Float, pal: CoachPalette, gripAngle: Float = 0f) {
    limb(shoulder, elbow, zs * 0.021f, zs * 0.020f, zs * 0.016f, pal.skin)
    drawCircle(pal.top, zs * 0.024f, shoulder) // sleeveless strap over the shoulder joint
    limb(elbow, hand, zs * 0.016f, zs * 0.015f, zs * 0.011f, pal.skin)
    drawCircle(pal.skin, zs * 0.015f, hand)
    val length=hypot(hand.x-elbow.x,hand.y-elbow.y).coerceAtLeast(1f)
    val nx=-(hand.y-elbow.y)/length
    val ny=(hand.x-elbow.x)/length
    val radians=gripAngle*PI/180.0
    val thumb=Offset((nx*cos(radians)-ny*sin(radians)).toFloat(),(nx*sin(radians)+ny*cos(radians)).toFloat())
    drawCircle(pal.skin,zs*.006f,hand+thumb*(zs*.013f))
}

/** A limb that tapers from [rStart] through a mid-point bulge [rMid] to [rEnd]. */
private fun DrawScope.limb(a: Offset, b: Offset, rStart: Float, rMid: Float, rEnd: Float, color: Color) {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    val mx = (a.x + b.x) * 0.5f
    val my = (a.y + b.y) * 0.5f
    val path = Path().apply {
        moveTo(a.x + nx * rStart, a.y + ny * rStart)
        quadraticTo(mx + nx * rMid * 1.1f, my + ny * rMid * 1.1f, b.x + nx * rEnd, b.y + ny * rEnd)
        lineTo(b.x - nx * rEnd, b.y - ny * rEnd)
        quadraticTo(mx - nx * rMid * 1.1f, my - ny * rMid * 1.1f, a.x - nx * rStart, a.y - ny * rStart)
        close()
    }
    drawPath(path, color)
    drawCircle(color, rStart, a)
    drawCircle(color, rEnd, b)
}

private fun DrawScope.torso(pose: CoachPose, front: Boolean, pal: CoachPalette, zs: Float, breathe: Float, pt: (Vec2) -> Offset) {
    val shL = pt(pose.shoulderL)
    val shR = pt(pose.shoulderR)
    val pel = pt(pose.pelvis)
    if (front) {
        val mid = Offset((shL.x + shR.x) / 2f, (shL.y + shR.y) / 2f)
        val waist = Offset(mid.x + (pel.x - mid.x) * 0.62f, mid.y + (pel.y - mid.y) * 0.62f)
        val halfShoulder = (shR.x - shL.x) / 2f
        val waistHalf = zs * 0.052f + breathe * 0.5f
        val hipHalf = zs * 0.062f
        val tank = Path().apply {
            moveTo(shL.x - zs * 0.004f, shL.y - zs * 0.012f)
            lineTo(shR.x + zs * 0.004f, shR.y - zs * 0.012f)
            cubicTo(mid.x + halfShoulder * 0.95f + breathe, mid.y + zs * 0.07f, waist.x + waistHalf, waist.y - zs * 0.02f, waist.x + waistHalf, waist.y)
            lineTo(pel.x + hipHalf * 0.95f, pel.y - zs * 0.012f)
            lineTo(pel.x - hipHalf * 0.95f, pel.y - zs * 0.012f)
            lineTo(waist.x - waistHalf, waist.y)
            cubicTo(waist.x - waistHalf, waist.y - zs * 0.02f, mid.x - halfShoulder * 0.95f - breathe, mid.y + zs * 0.07f, shL.x - zs * 0.004f, shL.y - zs * 0.012f)
            close()
        }
        drawPath(tank, Brush.verticalGradient(listOf(pal.topHighlight, pal.top), startY = shL.y, endY = pel.y))
        val shorts = Path().apply {
            moveTo(pel.x - hipHalf, pel.y - zs * 0.02f)
            lineTo(pel.x + hipHalf, pel.y - zs * 0.02f)
            lineTo(pel.x + hipHalf * 1.05f, pel.y + zs * 0.045f)
            lineTo(pel.x - hipHalf * 1.05f, pel.y + zs * 0.045f)
            close()
        }
        drawPath(shorts, pal.leggings)
    } else {
        val sh = Offset((shL.x + shR.x) / 2f, (shL.y + shR.y) / 2f)
        val dx = pel.x - sh.x
        val dy = pel.y - sh.y
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len // points toward the back for a figure facing right
        val ny = dx / len
        val waist = Offset(sh.x + dx * 0.66f, sh.y + dy * 0.66f)
        val chest = zs * 0.046f + breathe
        val tank = Path().apply {
            moveTo(sh.x - nx * chest, sh.y - ny * chest)
            quadraticTo(sh.x + dx * 0.25f - nx * (chest + zs * 0.004f), sh.y + dy * 0.25f - ny * (chest + zs * 0.004f), waist.x - nx * zs * 0.036f, waist.y - ny * zs * 0.036f)
            lineTo(waist.x + nx * zs * 0.038f, waist.y + ny * zs * 0.038f)
            quadraticTo(sh.x + dx * 0.25f + nx * zs * 0.046f, sh.y + dy * 0.25f + ny * zs * 0.046f, sh.x + nx * zs * 0.044f, sh.y + ny * zs * 0.044f)
            close()
        }
        drawPath(tank, Brush.linearGradient(listOf(pal.topHighlight, pal.top), sh, waist))
        limb(waist, pel, zs * 0.036f, zs * 0.040f, zs * 0.040f, pal.leggings)
    }
}

private fun DrawScope.head(pose: CoachPose, front: Boolean, pal: CoachPalette, zs: Float, phase: Float, pt: (Vec2) -> Offset) {
    val neck = pt(pose.neck)
    val head = pt(pose.head)
    val r = BodyModel.HEAD_RADIUS * zs
    // Which way the face points: along the line from the neck to the head, mirrored by the pose direction.
    val facing = if (pose.handL.x >= pose.pelvis.x - 0.02f || pose.shoulderL.x >= pose.pelvis.x) 1f else 1f
    val shoulderMid = Offset((pt(pose.shoulderL).x + pt(pose.shoulderR).x) / 2f, (pt(pose.shoulderL).y + pt(pose.shoulderR).y) / 2f)
    // A visible neck from the shoulder line up into the head, wide enough to read at a glance.
    fun drawNeck() = limb(shoulderMid, head, zs * 0.026f, zs * 0.021f, zs * 0.020f, pal.skin)
    if (!front) drawNeck()

    val sway = sin(phase * 2.0 * PI).toFloat() * zs * 0.010f
    if (front) {
        // Hair falls behind the shoulders, then the head and a fringe of hair frame the face.
        val back = Path().apply {
            moveTo(head.x - r * 1.0f, head.y)
            quadraticTo(head.x - r * 1.25f, head.y + r * 1.9f + sway, head.x - r * 0.35f, head.y + r * 2.3f + sway)
            lineTo(head.x + r * 0.35f, head.y + r * 2.3f - sway)
            quadraticTo(head.x + r * 1.25f, head.y + r * 1.9f - sway, head.x + r * 1.0f, head.y)
            close()
        }
        drawPath(back, pal.hair)
        drawNeck()
        // Soft shadow under the chin so the neck reads as a separate shape.
        drawCircle(pal.skinBack.copy(alpha = 0.45f), r * 0.78f, Offset(head.x, head.y + r * 0.62f))
        drawCircle(pal.skin, r, head)
        // Face oval left uncovered; hair covers the crown and sweeps down both sides.
        drawArc(pal.hair, 180f, 180f, true, Offset(head.x - r * 1.05f, head.y - r * 1.05f), Size(r * 2.1f, r * 2.0f))
        drawArc(pal.skin, 0f, 180f, true, Offset(head.x - r * 0.78f, head.y - r * 0.55f), Size(r * 1.56f, r * 1.7f))
        drawLine(pal.hairHighlight, Offset(head.x - r * 0.1f, head.y - r * 0.95f), Offset(head.x - r * 0.55f, head.y - r * 0.25f), r * 0.14f, StrokeCap.Round)
        drawCircle(pal.hair, r * 0.07f, Offset(head.x - r * 0.32f, head.y + r * 0.12f))
        drawCircle(pal.hair, r * 0.07f, Offset(head.x + r * 0.32f, head.y + r * 0.12f))
    } else {
        // Ponytail swinging behind the head.
        val root = Offset(head.x - r * 0.92f, head.y - r * 0.15f)
        val tail = Path().apply {
            moveTo(root.x + r * 0.2f, root.y - r * 0.3f)
            cubicTo(root.x - r * 0.9f, root.y - r * 0.2f + sway, root.x - r * 1.5f, root.y + r * 0.9f + sway, root.x - r * 1.0f, root.y + r * 1.9f + sway)
            cubicTo(root.x - r * 0.5f, root.y + r * 1.1f, root.x - r * 0.1f, root.y + r * 0.7f, root.x + r * 0.35f, root.y + r * 0.5f)
            close()
        }
        drawPath(tail, pal.hair)
        drawCircle(pal.skin, r, head)
        // Hair over the crown and the back of the head, with the face left open at the front.
        val hairline = Path().apply {
            moveTo(head.x + r * 0.62f, head.y - r * 0.78f)
            cubicTo(head.x + r * 0.3f, head.y - r * 1.12f, head.x - r * 0.9f, head.y - r * 1.05f, head.x - r * 1.04f, head.y + r * 0.05f)
            cubicTo(head.x - r * 1.0f, head.y + r * 0.62f, head.x - r * 0.72f, head.y + r * 0.85f, head.x - r * 0.45f, head.y + r * 0.78f)
            cubicTo(head.x - r * 0.25f, head.y + r * 0.2f, head.x + r * 0.1f, head.y - r * 0.3f, head.x + r * 0.62f, head.y - r * 0.78f)
            close()
        }
        drawPath(hairline, pal.hair)
        drawLine(pal.hairHighlight, Offset(head.x + r * 0.2f, head.y - r * 0.9f), Offset(head.x - r * 0.6f, head.y - r * 0.5f), r * 0.12f, StrokeCap.Round)
        drawLine(
            pal.top,
            Offset(head.x - r * 0.85f, head.y - r * 0.55f),
            Offset(head.x + r * 0.55f, head.y - r * 0.82f),
            (zs * 0.008f).coerceAtLeast(2f),
            StrokeCap.Round,
        )
        // Eye, brow and a small nose give the face a direction.
        drawCircle(pal.hair, r * 0.075f, Offset(head.x + r * 0.45f, head.y + r * 0.02f))
        drawLine(pal.hair, Offset(head.x + r * 0.3f, head.y - r * 0.2f), Offset(head.x + r * 0.62f, head.y - r * 0.22f), r * 0.07f, StrokeCap.Round)
        drawCircle(pal.skin, r * 0.12f, Offset(head.x + r * 0.98f, head.y + r * 0.22f))
        drawCircle(pal.skinBack.copy(alpha = 0.35f), r * 0.20f, Offset(head.x + r * 0.45f, head.y + r * 0.45f)) // soft cheek
    }
}

private fun DrawScope.shoe(ankle: Offset, toe: Offset, zs: Float, upper: Color, sole: Color) {
    drawLine(sole, Offset(ankle.x, ankle.y + zs * 0.014f), Offset(toe.x, toe.y + zs * 0.014f), zs * 0.018f, StrokeCap.Round)
    drawLine(upper, ankle, toe, zs * 0.026f, StrokeCap.Round)
}

private fun DrawScope.drawDumbbell(hand: Offset, length: Float, body: Color, accent: Color) {
    val half = length * 0.42f
    drawLine(body, Offset(hand.x - half, hand.y), Offset(hand.x + half, hand.y), length * 0.16f, StrokeCap.Round)
    drawRoundRect(body, Offset(hand.x - half - length * 0.14f, hand.y - length * 0.25f), Size(length * 0.24f, length * 0.50f), CornerRadius(length * 0.06f))
    drawRoundRect(body, Offset(hand.x + half - length * 0.10f, hand.y - length * 0.25f), Size(length * 0.24f, length * 0.50f), CornerRadius(length * 0.06f))
    drawCircle(accent, length * 0.06f, Offset(hand.x - half, hand.y))
    drawCircle(accent, length * 0.06f, Offset(hand.x + half, hand.y))
}

private fun DrawScope.drawKettlebell(hand: Offset, size: Float, body: Color, accent: Color) {
    val bell = Offset(hand.x, hand.y + size * 0.34f)
    drawArc(body, 180f, 180f, false, Offset(hand.x - size * 0.22f, hand.y - size * 0.06f), Size(size * 0.44f, size * 0.44f), style = Stroke(size * 0.09f))
    drawCircle(body, size * 0.28f, bell)
    drawCircle(accent, size * 0.09f, bell)
}

private fun DrawScope.drawBarbell(hand: Offset, width: Float, body: Color, accent: Color) {
    val half = width * 0.5f
    drawLine(body, Offset(hand.x - half, hand.y), Offset(hand.x + half, hand.y), width * 0.025f, StrokeCap.Round)
    drawRoundRect(accent, Offset(hand.x - half - width * 0.03f, hand.y - width * 0.10f), Size(width * 0.045f, width * 0.20f), CornerRadius(width * 0.01f))
    drawRoundRect(accent, Offset(hand.x + half - width * 0.015f, hand.y - width * 0.10f), Size(width * 0.045f, width * 0.20f), CornerRadius(width * 0.01f))
}

private fun DrawScope.drawProp(
    routine: CoachRoutine,
    pose: CoachPose,
    pal: CoachPalette,
    zs: Float,
    pt: (Vec2) -> Offset,
    floorY: Float,
    u: Float,
) {
    fun x(v: Float) = pt(Vec2(v, 0f)).x
    fun y(v: Float) = pt(Vec2(0f, v)).y
    if(routine.equipment==CoachEquipment.RESISTANCE_BAND && routine.bandAnchor in listOf(
        CoachBandAnchor.POST_HANDS,CoachBandAnchor.POST_NECK,CoachBandAnchor.POST_ANKLE)) {
        val anchor=pt(routine.anchorPoint)
        drawLine(pal.propStroke,Offset(anchor.x,y(.12f)),Offset(anchor.x,floorY),zs*.018f,StrokeCap.Round)
        drawCircle(pal.equipAccent,zs*.016f,anchor)
    }
    routine.support?.let { support ->
        val start = pt(support.from)
        val end = pt(support.to)
        drawLine(pal.propStroke, start, end, zs * .042f, StrokeCap.Round)
        drawLine(pal.propFill, start, end, zs * .030f, StrokeCap.Round)
        listOf(start.lerp(end, .18f), start.lerp(end, .82f)).forEach { base ->
            drawLine(pal.propStroke, base, Offset(base.x, floorY), zs * .016f, StrokeCap.Round)
        }
        return
    }
    when (routine.prop) {
        CoachProp.STABILITY_BALL -> {
            val center = pt(pose.propPoint ?: Vec2(.73f,.80f))
            val radius = zs * .095f
            drawCircle(pal.propFill, radius, center)
            drawCircle(pal.propStroke, radius, center, style = Stroke(zs * .006f))
            drawOval(pal.propStroke, center - Offset(radius*.40f,radius), Size(radius*.80f,radius*2f), style=Stroke(zs*.003f))
            drawLine(pal.propStroke,center-Offset(radius,0f),center+Offset(radius,0f),zs*.003f)
        }
        CoachProp.AB_ROLLER -> {
            val gripMid = pt(pose.handL.lerp(pose.handR, 0.5f))
            val radius = zs * 0.042f
            val center = Offset(gripMid.x, floorY - radius)
            drawRoundRect(
                pal.top.copy(alpha = 0.25f),
                Offset(pt(Vec2(0.10f, 0f)).x, floorY - 6f * u),
                Size(zs * 0.34f, 8f * u),
                CornerRadius(4f * u),
            )
            drawCircle(pal.equip, radius, center)
            drawCircle(pal.equipAccent, zs * 0.028f, center, style = Stroke(zs * 0.006f))
            drawLine(pal.propStroke, Offset(gripMid.x - zs * 0.055f, gripMid.y), Offset(gripMid.x + zs * 0.055f, gripMid.y), zs * 0.012f, StrokeCap.Round)
        }
        CoachProp.STEP -> {
            val topLeft=pt(Vec2(.51f,.735f))
            drawRoundRect(pal.propFill,topLeft,Size(zs*.24f,floorY-topLeft.y),CornerRadius(zs*.012f))
            drawLine(pal.propStroke,topLeft,topLeft+Offset(zs*.24f,0f),zs*.015f,StrokeCap.Round)
        }
        CoachProp.NONE -> Unit
        CoachProp.CHAIR -> {
            val seatY = y(0.64f)
            if (routine.view == CoachView.FRONT) {
                val left = x(0.35f)
                val right = x(0.65f)
                drawRoundRect(pal.propFill, Offset(left, y(0.30f)), Size(right - left, seatY - y(0.30f)), CornerRadius(14f * u))
                drawRoundRect(pal.propStroke, Offset(left, y(0.30f)), Size(right - left, seatY - y(0.30f)), CornerRadius(14f * u), style = Stroke(2.5f * u))
                drawRoundRect(pal.propFill, Offset(left - 8f * u, seatY), Size(right - left + 16f * u, 14f * u), CornerRadius(7f * u))
                drawLine(pal.propStroke, Offset(left + 10f * u, seatY + 10f * u), Offset(left + 10f * u, floorY), 6f * u, StrokeCap.Round)
                drawLine(pal.propStroke, Offset(right - 10f * u, seatY + 10f * u), Offset(right - 10f * u, floorY), 6f * u, StrokeCap.Round)
            } else {
                val left = x(0.34f)
                val right = x(0.51f)
                drawLine(pal.propStroke, Offset(left, y(0.31f)), Offset(left, seatY), 8f * u, StrokeCap.Round)
                drawRoundRect(pal.propFill, Offset(left - 5f * u, seatY - 5f * u), Size(right - left + 13f * u, 13f * u), CornerRadius(7f * u))
                drawLine(pal.propStroke, Offset(left + 3f * u, seatY + 5f * u), Offset(left + 3f * u, floorY), 6f * u, StrokeCap.Round)
                drawLine(pal.propStroke, Offset(right, seatY + 5f * u), Offset(right, floorY), 6f * u, StrokeCap.Round)
            }
        }
        CoachProp.WALL -> {
            val wallX = x(0.78f)
            drawRect(pal.propFill, Offset(wallX, y(0.08f)), Size(x(1.2f) - wallX, floorY - y(0.08f)))
            drawLine(pal.propStroke, Offset(wallX, y(0.08f)), Offset(wallX, floorY), 4f * u)
        }
        CoachProp.COUNTER -> {
            val cx = x(0.69f)
            val cy = y(0.55f)
            drawRect(pal.propFill, Offset(cx, cy), Size(zs * 0.22f, floorY - cy))
            drawRoundRect(pal.propStroke, Offset(cx - 10f * u, cy - 8f * u), Size(zs * 0.25f, 13f * u), CornerRadius(6f * u))
        }
        CoachProp.BENCH -> {
            val rearFoot = routine.exerciseId == "bulgarian-split-squat"
            val left = x(if (rearFoot) 0.12f else 0.24f)
            val right = x(if (rearFoot) 0.34f else 0.64f)
            val top = y(if (rearFoot) 0.719f else 0.65f)
            drawRoundRect(pal.propFill, Offset(left, top), Size(right - left, 17f * u), CornerRadius(8f * u))
            drawRoundRect(pal.propStroke, Offset(left, top), Size(right - left, 17f * u), CornerRadius(8f * u), style = Stroke(2.5f * u))
            drawLine(pal.propStroke, Offset(left + 16f * u, top + 15f * u), Offset(left + 16f * u, floorY), 7f * u, StrokeCap.Round)
            drawLine(pal.propStroke, Offset(right - 16f * u, top + 15f * u), Offset(right - 16f * u, floorY), 7f * u, StrokeCap.Round)
        }
        CoachProp.MAT -> drawRoundRect(
            pal.top.copy(alpha = 0.30f),
            Offset(x(0.10f), floorY - 7f * u),
            Size(zs * 0.80f, 10f * u),
            CornerRadius(5f * u),
        )
        CoachProp.TREADMILL -> {
            drawRoundRect(pal.propStroke,Offset(x(.15f),y(.85f)),Size(zs*.66f,zs*.04f),CornerRadius(zs*.014f))
            drawLine(pal.propStroke,pt(Vec2(.78f,.85f)),pt(Vec2(.81f,.35f)),zs*.018f,StrokeCap.Round)
            drawLine(pal.propStroke,pt(Vec2(.73f,.34f)),pt(Vec2(.88f,.34f)),zs*.025f,StrokeCap.Round)
            drawRoundRect(pal.propFill,pt(Vec2(.76f,.25f)),Size(zs*.12f,zs*.075f),CornerRadius(zs*.01f))
        }
        CoachProp.RECUMBENT_BIKE -> {
            drawLine(pal.propStroke,pt(Vec2(.18f,.84f)),pt(Vec2(.80f,.84f)),zs*.025f,StrokeCap.Round)
            drawLine(pal.propFill,pt(Vec2(.20f,.43f)),pt(Vec2(.29f,.66f)),zs*.055f,StrokeCap.Round)
            drawLine(pal.propStroke,pt(Vec2(.24f,.67f)),pt(Vec2(.38f,.67f)),zs*.035f,StrokeCap.Round)
            drawLine(pal.propStroke,pt(Vec2(.29f,.68f)),pt(Vec2(.29f,.84f)),zs*.02f)
            drawCircle(pal.propFill,zs*.12f,pt(Vec2(.70f,.71f)))
            drawCircle(pal.propStroke,zs*.12f,pt(Vec2(.70f,.71f)),style=Stroke(zs*.012f))
            val crank=pt(Vec2(.59f,.71f))
            drawLine(pal.equip,pt(pose.footL),pt(pose.footR),zs*.012f)
            drawCircle(pal.equipAccent,zs*.018f,crank)
        }
        CoachProp.ELLIPTICAL -> {
            drawLine(pal.propStroke,pt(Vec2(.17f,.85f)),pt(Vec2(.83f,.85f)),zs*.024f,StrokeCap.Round)
            drawCircle(pal.propFill,zs*.12f,pt(Vec2(.73f,.73f)))
            listOf(pose.handL to pose.footL,pose.handR to pose.footR).forEach { (hand,foot) ->
                drawLine(pal.propStroke,pt(Vec2(.72f,.73f)),pt(foot),zs*.014f,StrokeCap.Round)
                drawLine(pal.propStroke,pt(foot),pt(hand),zs*.014f,StrokeCap.Round)
                val pedal=pt(foot)
                drawLine(pal.equip,pedal-Offset(zs*.065f,0f),pedal+Offset(zs*.025f,0f),zs*.018f,StrokeCap.Round)
            }
        }
        CoachProp.ROWER -> {
            drawLine(pal.propStroke,pt(Vec2(.20f,.68f)),pt(Vec2(.75f,.68f)),zs*.022f,StrokeCap.Round)
            drawLine(pal.propStroke,pt(Vec2(.24f,.68f)),pt(Vec2(.24f,.85f)),zs*.015f)
            drawLine(pal.propStroke,pt(Vec2(.72f,.68f)),pt(Vec2(.72f,.85f)),zs*.015f)
            val seat=pt(pose.pelvis.offset(0f,.025f))
            drawLine(pal.equip,seat-Offset(zs*.065f,0f),seat+Offset(zs*.065f,0f),zs*.024f,StrokeCap.Round)
            drawLine(pal.equip,pt(Vec2(.61f,.71f)),pt(Vec2(.73f,.80f)),zs*.02f)
            drawCircle(pal.propFill,zs*.12f,pt(Vec2(.84f,.72f)))
            drawCircle(pal.propStroke,zs*.12f,pt(Vec2(.84f,.72f)),style=Stroke(zs*.012f))
            drawLine(pal.equipAccent,pt(Vec2(.95f,.62f)),pt(pose.handL),zs*.006f)
            drawLine(pal.equip,pt(pose.handL).let { it-Offset(0f,zs*.025f) },pt(pose.handL).let { it+Offset(0f,zs*.025f) },zs*.015f,StrokeCap.Round)
        }
        CoachProp.UPRIGHT_DUMBBELL -> {
            val center=pt(Vec2(.70f,.82f))
            rotate(90f,center) { drawDumbbell(center,zs*.085f,pal.equip,pal.equipAccent) }
        }
        CoachProp.PULL_UP_BAR -> {
            val top=y(routine.anchorPoint.y)
            drawLine(pal.propStroke,Offset(x(.20f),top),Offset(x(.80f),top),zs*.016f,StrokeCap.Round)
            drawLine(pal.propStroke,Offset(x(.20f),top),Offset(x(.20f),floorY),zs*.012f,StrokeCap.Round)
            drawLine(pal.propStroke,Offset(x(.80f),top),Offset(x(.80f),floorY),zs*.012f,StrokeCap.Round)
        }
        CoachProp.STATIONARY_BIKE, CoachProp.FAN_BIKE -> {
            val crank = pt(BIKE_CRANK_CENTER)
            val seat = pt(Vec2(0.43f, 0.545f))
            val stemBase = Offset(x(0.68f), floorY - 8f * u)
            val handlebar = pt(Vec2(0.66f, 0.39f))
            val rearBase = Offset(x(0.32f), floorY - 8f * u)
            drawLine(pal.propStroke, rearBase, stemBase, 10f * u, StrokeCap.Round)
            val wheel = pt(Vec2(0.67f, 0.71f))
            drawCircle(pal.propFill, zs * 0.14f, wheel)
            drawCircle(pal.propStroke, zs * 0.14f, wheel, style = Stroke(5f * u))
            val frame = Path().apply {
                moveTo(rearBase.x, rearBase.y)
                lineTo(seat.x, seat.y)
                lineTo(crank.x, crank.y)
                lineTo(handlebar.x, handlebar.y)
            }
            drawPath(frame, pal.propStroke, style = Stroke(8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawRoundRect(pal.propFill, Offset(seat.x - 18f * u, seat.y - 2f * u), Size(36f * u, 12f * u), CornerRadius(6f * u))
            val deg = (pose.pedalAngleDeg ?: 0f) * (PI / 180.0)
            val r = BIKE_CRANK_RADIUS * zs
            val p1 = Offset(crank.x + (r * cos(deg)).toFloat(), crank.y + (r * sin(deg)).toFloat())
            val p2 = Offset(crank.x - (r * cos(deg)).toFloat(), crank.y - (r * sin(deg)).toFloat())
            drawLine(pal.equip, p1, p2, 5f * u, StrokeCap.Round)
            drawCircle(pal.equipAccent, 7f * u, crank)
            if(routine.prop==CoachProp.FAN_BIKE) {
                listOf(pose.handL,pose.handR).forEach { hand ->
                    drawLine(pal.propStroke,pt(Vec2(.68f,.70f)),pt(hand),zs*.015f,StrokeCap.Round)
                    drawCircle(pal.equip,zs*.014f,pt(hand))
                }
            }
        }
    }
}

private fun Offset.lerp(other: Offset, t: Float) = Offset(x + (other.x - x) * t, y + (other.y - y) * t)
