package com.alderrhythm.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class CoachPalette(
    val wallCenter: Color,
    val wallEdge: Color,
    val baseboard: Color,
    val baseboardShade: Color,
    val floorTop: Color,
    val floorBottom: Color,
    val plankLine: Color,
    val shadow: Color,
    val shadowStrong: Color,
    // Studio 3-stop volumetric skin tones (near + recessed far side)
    val skinLight: Color,
    val skinMid: Color,
    val skinShadow: Color,
    val skinBackLight: Color,
    val skinBackMid: Color,
    val skinBackShadow: Color,
    // Fitted heather-gray athletic shirt
    val shirtLight: Color,
    val shirtMid: Color,
    val shirtShadow: Color,
    val shirtBack: Color,
    // Fitted matte charcoal/black athletic shorts
    val shortsLight: Color,
    val shortsMid: Color,
    val shortsShadow: Color,
    val shortsBackLight: Color,
    val shortsBackMid: Color,
    val shortsBackShadow: Color,
    // Short dark hair + features
    val hairBase: Color,
    val hairHighlight: Color,
    val hairShadow: Color,
    // Socks + cushioned athletic trainers
    val sockLight: Color,
    val sockShadow: Color,
    val shoeUpperLight: Color,
    val shoeUpperDark: Color,
    val shoeSole: Color,
    val shoeTread: Color,
    // Props and studio equipment
    val propPadLight: Color,
    val propPadDark: Color,
    val propFrameLight: Color,
    val propFrameDark: Color,
    val wallProp: Color,
    val wallPropEdge: Color,
    val matTop: Color,
    val matEdge: Color,
    val metalLight: Color,
    val metalDark: Color,
    val equipLight: Color,
    val equipDark: Color,
    val equipAccent: Color,
    val woodLight: Color,
    val woodDark: Color,
    val band: Color,
    val bandHighlight: Color,
)

@Composable
private fun rememberCoachPalette(): CoachPalette {
    val dark = LocalIsDark.current
    return remember(dark) {
        if (dark) {
            CoachPalette(
                wallCenter = Color(0xFF282B36),
                wallEdge = Color(0xFF171920),
                baseboard = Color(0xFF2D313D),
                baseboardShade = Color(0xFF14161D),
                floorTop = Color(0xFF2E2A26),
                floorBottom = Color(0xFF1B1917),
                plankLine = Color(0x22FFFFFF),
                shadow = Color(0x48000000),
                shadowStrong = Color(0x72000000),
                skinLight = Color(0xFFF0C6A8),
                skinMid = Color(0xFFD9A27F),
                skinShadow = Color(0xFFA77151),
                skinBackLight = Color(0xFFD4A486),
                skinBackMid = Color(0xFFBA8464),
                skinBackShadow = Color(0xFF8A593E),
                shirtLight = Color(0xFFB4B9C3),
                shirtMid = Color(0xFF888F9B),
                shirtShadow = Color(0xFF5D636F),
                shirtBack = Color(0xFF535864),
                shortsLight = Color(0xFF3E424E),
                shortsMid = Color(0xFF242730),
                shortsShadow = Color(0xFF111319),
                shortsBackLight = Color(0xFF2E323C),
                shortsBackMid = Color(0xFF1B1D24),
                shortsBackShadow = Color(0xFF0C0D11),
                hairBase = Color(0xFF221D1C),
                hairHighlight = Color(0xFF4F4644),
                hairShadow = Color(0xFF120F0E),
                sockLight = Color(0xFFECEEF1),
                sockShadow = Color(0xFFB8BEC7),
                shoeUpperLight = Color(0xFFCFD4DC),
                shoeUpperDark = Color(0xFF8D95A2),
                shoeSole = Color(0xFFF4F6F9),
                shoeTread = Color(0xFF333844),
                propPadLight = Color(0xFF454A56),
                propPadDark = Color(0xFF1B1D24),
                propFrameLight = Color(0xFF8E96A4),
                propFrameDark = Color(0xFF3A3F4B),
                wallProp = Color(0xFF333845),
                wallPropEdge = Color(0xFF525A6D),
                matTop = Color(0xFF3E4654),
                matEdge = Color(0xFF232833),
                metalLight = Color(0xFFEDF0F5),
                metalDark = Color(0xFF6B7280),
                equipLight = Color(0xFF505664),
                equipDark = Color(0xFF1B1E25),
                equipAccent = Color(0xFF8B94A6),
                woodLight = Color(0xFFD5A979),
                woodDark = Color(0xFF8F6239),
                band = Color(0xFF2D8C9E),
                bandHighlight = Color(0xFF69BFD0),
            )
        } else {
            CoachPalette(
                wallCenter = Color(0xFFF8F6F2),
                wallEdge = Color(0xFFE7E3DC),
                baseboard = Color(0xFFF2EFEA),
                baseboardShade = Color(0xFFCFCAC1),
                floorTop = Color(0xFFDFC7A9),
                floorBottom = Color(0xFFCBA982),
                plankLine = Color(0x2A7E5B37),
                shadow = Color(0x26261A0E),
                shadowStrong = Color(0x4620150B),
                skinLight = Color(0xFFF4CEB3),
                skinMid = Color(0xFFE0A986),
                skinShadow = Color(0xFFB37A58),
                skinBackLight = Color(0xFFD8AC8E),
                skinBackMid = Color(0xFFC08A68),
                skinBackShadow = Color(0xFF925E40),
                shirtLight = Color(0xFFB5BAC3),
                shirtMid = Color(0xFF878E99),
                shirtShadow = Color(0xFF59606B),
                shirtBack = Color(0xFF4F5560),
                shortsLight = Color(0xFF3E424E),
                shortsMid = Color(0xFF22252E),
                shortsShadow = Color(0xFF101218),
                shortsBackLight = Color(0xFF2F333E),
                shortsBackMid = Color(0xFF191B22),
                shortsBackShadow = Color(0xFF0C0E13),
                hairBase = Color(0xFF241E1C),
                hairHighlight = Color(0xFF5A4E49),
                hairShadow = Color(0xFF14100F),
                sockLight = Color(0xFFF9FAFB),
                sockShadow = Color(0xFFC7CDD6),
                shoeUpperLight = Color(0xFFD4D8DF),
                shoeUpperDark = Color(0xFF939BA7),
                shoeSole = Color(0xFFFFFFFF),
                shoeTread = Color(0xFF4A505C),
                propPadLight = Color(0xFF404552),
                propPadDark = Color(0xFF1A1C23),
                propFrameLight = Color(0xFF9DA5B2),
                propFrameDark = Color(0xFF494F5D),
                wallProp = Color(0xFFEBE7E0),
                wallPropEdge = Color(0xFFBDB7AD),
                matTop = Color(0xFF4C5564),
                matEdge = Color(0xFF2C323D),
                metalLight = Color(0xFFF3F5F8),
                metalDark = Color(0xFF6B7280),
                equipLight = Color(0xFF4B515F),
                equipDark = Color(0xFF181B22),
                equipAccent = Color(0xFF7D8698),
                woodLight = Color(0xFFD7AA78),
                woodDark = Color(0xFF946438),
                band = Color(0xFF267B8C),
                bandHighlight = Color(0xFF64B8C9),
            )
        }
    }
}

/** Phase 0..1 of a looping routine, advanced smoothly every frame at display refresh rate. */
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
        val durationNs = (routine.cycleSeconds / speed * 1_000_000_000f).coerceAtLeast(900_000_000f)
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

/** The live 60 FPS studio-lit pure-code coach. Tap to pause, use arrows to step through poses. */
@Composable
internal fun AnimatedCoachCard(
    exerciseId: String,
    exerciseName: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    fillAvailableSpace: Boolean = false,
) {
    val routine = remember(exerciseId, exerciseName) {
        CoachCatalog.findExact(exerciseId, exerciseName)
    } ?: return
    key(exerciseId, reducedMotion) {
        var playing by remember { mutableStateOf(!reducedMotion) }
        val (phase, visible) = rememberCoachClock(routine, playing, 1f, 0f)
        val palette = rememberCoachPalette()
        val allFrames = routine.keyframes
        val keyframes = if (allFrames.size > 1 && allFrames.last().pose == allFrames.first().pose) allFrames.dropLast(1) else allFrames
        val step by remember(routine) {
            derivedStateOf { keyframes.indexOfLast { it.progress <= phase.floatValue }.coerceAtLeast(0) }
        }

        fun jumpTo(direction: Int) {
            playing = false
            phase.floatValue = keyframes[(step + direction + keyframes.size) % keyframes.size].progress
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
            color = palette.wallEdge,
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(
                    Modifier.fillMaxSize()
                        .clickable(role = Role.Button, onClickLabel = if (playing) "Pause the coach" else "Play the coach") {
                            playing = !playing
                        }.semantics { contentDescription = routine.accessibilityDescription },
                ) {
                    val progress = phase.floatValue
                    drawCoachScene(routine, CoachCatalog.sample(routine, progress).pose, palette, progress, minimal = false)
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoachButton(RhythmSymbol.BACK, "Previous pose") { jumpTo(-1) }
                    CoachButton(if (playing) RhythmSymbol.PAUSE else RhythmSymbol.PLAY, if (playing) "Pause" else "Play") {
                        playing = !playing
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

/** Small looping pure-code studio preview for plan rows, library cards and swap lists. */
@Composable
internal fun AnimatedCoachThumbnail(
    exerciseId: String,
    exerciseName: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val routine = remember(exerciseId, exerciseName) {
        CoachCatalog.findExact(exerciseId, exerciseName)
    } ?: return
    val palette = rememberCoachPalette()
    val moving = animate && !reducedMotion
    val (phase, visible) = rememberCoachClock(routine, moving, 0.85f, 0.28f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.wallEdge)
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                visible.value = bounds.bottom > 0 && bounds.top < coords.findRootCoordinates().size.height
            }
            .semantics { contentDescription = "Animated preview of $exerciseName" },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val shown = if (moving) phase.floatValue else 0.35f
            drawCoachScene(routine, CoachCatalog.sample(routine, shown).pose, palette, shown, minimal = true)
        }
    }
}

// Fixed top-front-left studio key light direction for consistent 3D shading with zero flicker
private val KEY_LIGHT_X = -0.45f
private val KEY_LIGHT_Y = -0.89f

private fun DrawScope.drawCoachScene(
    routine: CoachRoutine,
    pose: CoachPose,
    pal: CoachPalette,
    phase: Float,
    minimal: Boolean,
) {
    val s = minOf(size.width, size.height)
    val zoom = if (minimal) 1.06f else 1.0f
    translate((size.width - s) / 2f, (size.height - s) / 2f) {
        val focus = Offset(s * 0.5f, s * (if (minimal) 0.50f else 0.45f))
        val zs = s * zoom
        fun pt(v: Vec2) = Offset(focus.x + (v.x - 0.5f) * zs, focus.y + (v.y - 0.5f) * zs)
        val u = zs / 400f
        val floorY = pt(Vec2(0f, STUDIO_FLOOR_Y)).y

        // 1. Locked-off minimalist fitness studio backdrop (wall + baseboard + oak floor planks)
        drawStudioBackdrop(s, floorY, u, pal, minimal)

        // 2. Multi-point grounded contact shadows beneath feet and pelvis/mat
        drawContactShadows(routine, pose, pal, zs, ::pt, floorY)

        // 3. Props behind the athlete (bench, chair, wall, mat, machines, etc.)
        drawProp(routine, pose, pal, zs, ::pt, floorY, u)

        val front = routine.view == CoachView.FRONT
        val breathe = pose.chestExpansion * zs * 0.45f
        val facing = sideFacing(pose)

        if (routine.equipment == CoachEquipment.RESISTANCE_BAND && routine.exerciseId == "band-row") {
            drawBandLine(pt(pose.footL), pt(pose.handL), zs * 0.011f, pal)
        }

        // 4. Far side limbs (recessed slightly darker for strong 3D depth separation)
        if (!front) {
            drawLeg(
                hip = pt(pose.pelvis),
                knee = pt(pose.kneeR),
                ankle = pt(pose.ankleR),
                toe = pt(pose.footR),
                zs = zs,
                facing = facing,
                skinH = pal.skinBackLight,
                skinM = pal.skinBackMid,
                skinS = pal.skinBackShadow,
                shortH = pal.shortsBackLight,
                shortM = pal.shortsBackMid,
                shortS = pal.shortsBackShadow,
                sockH = pal.sockShadow,
                sockS = pal.sockShadow.copy(alpha = 0.85f),
                shoeLight = pal.shoeUpperDark,
                shoeDark = pal.shoeTread,
                sole = pal.shoeSole.copy(alpha = 0.86f),
                tread = pal.shoeTread,
                scale = 0.96f,
            )
            drawArm(
                shoulder = pt(pose.shoulderR),
                elbow = pt(pose.elbowR),
                hand = pt(pose.handR),
                zs = zs,
                gripAngle = pose.gripAngleR,
                skinH = pal.skinBackLight,
                skinM = pal.skinBackMid,
                skinS = pal.skinBackShadow,
                sleeveH = pal.shirtBack,
                sleeveM = pal.shirtShadow,
                sleeveS = pal.shirtBack.copy(alpha = 0.95f),
                scale = 0.95f,
            )
            if (routine.equipment == CoachEquipment.DUMBBELL_PAIR) {
                rotate(pose.gripAngleR, pt(pose.handR)) { drawDumbbell(pt(pose.handR), zs * 0.080f, pal) }
            }
        }

        // 5. Volumetric torso (fitted heather-gray athletic tee + matte charcoal training shorts)
        drawTorso(pose, front, facing, pal, zs, breathe, ::pt)

        // 6. Near leg (and both legs in front view)
        val hipHalf = if (front) BodyModel.HIP_HALF * zs else 0f
        val hipL = pt(pose.pelvis).let { Offset(it.x - hipHalf, it.y) }
        val hipR = pt(pose.pelvis).let { Offset(it.x + hipHalf, it.y) }
        drawLeg(
            hip = hipL,
            knee = pt(pose.kneeL),
            ankle = pt(pose.ankleL),
            toe = pt(pose.footL),
            zs = zs,
            facing = if (front) 0f else facing,
            skinH = pal.skinLight,
            skinM = pal.skinMid,
            skinS = pal.skinShadow,
            shortH = pal.shortsLight,
            shortM = pal.shortsMid,
            shortS = pal.shortsShadow,
            sockH = pal.sockLight,
            sockS = pal.sockShadow,
            shoeLight = pal.shoeUpperLight,
            shoeDark = pal.shoeUpperDark,
            sole = pal.shoeSole,
            tread = pal.shoeTread,
            scale = 1f,
        )
        if (front) {
            drawLeg(
                hip = hipR,
                knee = pt(pose.kneeR),
                ankle = pt(pose.ankleR),
                toe = pt(pose.footR),
                zs = zs,
                facing = 0f,
                skinH = pal.skinLight,
                skinM = pal.skinMid,
                skinS = pal.skinShadow,
                shortH = pal.shortsLight,
                shortM = pal.shortsMid,
                shortS = pal.shortsShadow,
                sockH = pal.sockLight,
                sockS = pal.sockShadow,
                shoeLight = pal.shoeUpperLight,
                shoeDark = pal.shoeUpperDark,
                sole = pal.shoeSole,
                tread = pal.shoeTread,
                scale = 1f,
            )
        }

        // 7. Sculpted 3D head, neck, and short neat dark hair
        drawHead(pose, front, facing, pal, zs, ::pt)

        // 8. Near arm (and both arms in front view)
        drawArm(
            shoulder = pt(pose.shoulderL),
            elbow = pt(pose.elbowL),
            hand = pt(pose.handL),
            zs = zs,
            gripAngle = pose.gripAngleL,
            skinH = pal.skinLight,
            skinM = pal.skinMid,
            skinS = pal.skinShadow,
            sleeveH = pal.shirtLight,
            sleeveM = pal.shirtMid,
            sleeveS = pal.shirtShadow,
            scale = 1f,
        )
        if (front) {
            drawArm(
                shoulder = pt(pose.shoulderR),
                elbow = pt(pose.elbowR),
                hand = pt(pose.handR),
                zs = zs,
                gripAngle = pose.gripAngleR,
                skinH = pal.skinLight,
                skinM = pal.skinMid,
                skinS = pal.skinShadow,
                sleeveH = pal.shirtLight,
                sleeveM = pal.shirtMid,
                sleeveS = pal.shirtShadow,
                scale = 1f,
            )
        }

        // 9. 3D-shaded studio equipment in hands
        drawEquipment(routine, pose, front, pal, zs, ::pt)
    }
}

private fun sideFacing(pose: CoachPose): Float {
    val footDx = (pose.footL.x - pose.ankleL.x) + (pose.footR.x - pose.ankleR.x)
    if (abs(footDx) > 0.015f) return if (footDx >= 0f) 1f else -1f
    val handDx = pose.handL.x - pose.shoulderL.x
    if (abs(handDx) > 0.03f) return if (handDx >= 0f) 1f else -1f
    return 1f
}

private fun DrawScope.drawStudioBackdrop(s: Float, floorY: Float, u: Float, pal: CoachPalette, minimal: Boolean) {
    val fullW = size.width
    val fullH = size.height
    val overscan = maxOf(s, fullW, fullH) * 0.5f
    // Warm softbox wall gradient
    val lightCenter = Offset(s * 0.48f, floorY * 0.44f)
    drawRect(
        Brush.radialGradient(listOf(pal.wallCenter, pal.wallEdge), lightCenter, s * 0.95f),
        topLeft = Offset(-overscan, -overscan),
        size = Size(s + overscan * 2f, floorY + overscan),
    )
    // Studio baseboard molding at exact horizon line (100% static!)
    val baseH = (if (minimal) 6f else 10f) * u
    drawRect(pal.baseboard, Offset(-overscan, floorY - baseH), Size(s + overscan * 2f, baseH))
    drawLine(pal.baseboardShade, Offset(-overscan, floorY - baseH), Offset(s + overscan, floorY - baseH), 1.4f * u)
    drawLine(pal.baseboardShade, Offset(-overscan, floorY), Offset(s + overscan, floorY), 2f * u)

    // Oak / slate studio floor plane below floorY
    drawRect(
        Brush.verticalGradient(listOf(pal.floorTop, pal.floorBottom), startY = floorY, endY = s + overscan),
        topLeft = Offset(-overscan, floorY),
        size = Size(s + overscan * 2f, s - floorY + overscan * 2f),
    )
    if (!minimal) {
        // Subtle locked-off floor plank lines for realistic spatial depth
        var row = 1
        while (row <= 4) {
            val fy = floorY + (row * row) * s * 0.011f
            if (fy < s + overscan) {
                drawLine(pal.plankLine, Offset(-overscan, fy), Offset(s + overscan, fy), 1.2f * u)
            }
            row++
        }
        val vanishX = s * 0.5f
        for (k in -3..3) {
            val bottomX = vanishX + k * s * 0.24f
            val topX = vanishX + k * s * 0.085f
            drawLine(pal.plankLine.copy(alpha = pal.plankLine.alpha * 0.65f), Offset(topX, floorY), Offset(bottomX, s + overscan), 1.1f * u)
        }
    }
}

private fun DrawScope.drawContactShadows(
    routine: CoachRoutine,
    pose: CoachPose,
    pal: CoachPalette,
    zs: Float,
    pt: (Vec2) -> Offset,
    floorY: Float,
) {
    val lowest = maxOf(pose.footL.y, pose.footR.y)
    val pelLift = ((STUDIO_FLOOR_Y - lowest) * 5f).coerceIn(0f, 1f)
    val mainW = (if (routine.prop == CoachProp.MAT) 0.62f else 0.34f) * zs * (1f - 0.20f * pelLift)
    val pelX = pt(pose.pelvis).x
    drawOval(
        Brush.radialGradient(
            listOf(pal.shadow, Color.Transparent),
            center = Offset(pelX, floorY + zs * 0.008f),
            radius = mainW * 0.52f,
        ),
        topLeft = Offset(pelX - mainW / 2f, floorY - zs * 0.014f),
        size = Size(mainW, zs * 0.044f),
    )
    listOf(pose.footL to pose.ankleL, pose.footR to pose.ankleR).forEach { (foot, ankle) ->
        val dist = (STUDIO_FLOOR_Y - maxOf(foot.y, ankle.y)).coerceAtLeast(0f)
        if (dist < 0.14f) {
            val strength = (1f - dist / 0.14f).coerceIn(0f, 1f)
            val fx = (pt(foot).x + pt(ankle).x) * 0.5f
            val fw = zs * (0.095f + 0.03f * (1f - strength))
            val fh = zs * 0.022f
            drawOval(
                pal.shadowStrong.copy(alpha = pal.shadowStrong.alpha * strength),
                Offset(fx - fw / 2f, floorY - fh * 0.35f),
                Size(fw, fh),
            )
        }
    }
}

/**
 * Draws an anatomically tapered limb with a perpendicular 3-stop cylindrical gradient
 * lit from the studio top-front-left softbox key light.
 */
private fun DrawScope.shadedLimb(
    a: Offset,
    b: Offset,
    rStart: Float,
    rMid: Float,
    rEnd: Float,
    midPos: Float,
    bulgeSideA: Float,
    bulgeSideB: Float,
    cHighlight: Color,
    cMid: Color,
    cShadow: Color,
    capStart: Boolean = true,
    capEnd: Boolean = true,
) {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / len
    val uy = dy / len
    val nx = -uy
    val ny = ux
    val mx = a.x + dx * midPos
    val my = a.y + dy * midPos

    val dotLight = nx * KEY_LIGHT_X + ny * KEY_LIGHT_Y
    val gStart = if (dotLight >= 0f) Offset(mx + nx * rMid, my + ny * rMid) else Offset(mx - nx * rMid, my - ny * rMid)
    val gEnd = if (dotLight >= 0f) Offset(mx - nx * rMid, my - ny * rMid) else Offset(mx + nx * rMid, my + ny * rMid)

    val brush = Brush.linearGradient(
        colorStops = arrayOf(0f to cHighlight, 0.52f to cMid, 1f to cShadow),
        start = gStart,
        end = gEnd,
    )
    val sideA = rMid * bulgeSideA
    val sideB = rMid * bulgeSideB
    val path = Path().apply {
        moveTo(a.x + nx * rStart, a.y + ny * rStart)
        quadraticTo(mx + nx * sideA, my + ny * sideA, b.x + nx * rEnd, b.y + ny * rEnd)
        lineTo(b.x - nx * rEnd, b.y - ny * rEnd)
        quadraticTo(mx - nx * sideB, my - ny * sideB, a.x - nx * rStart, a.y - ny * rStart)
        close()
    }
    drawPath(path, brush)
    if (capStart) {
        drawCircle(
            Brush.radialGradient(listOf(cHighlight, cMid, cShadow), a - Offset(rStart * 0.25f, rStart * 0.3f), rStart * 1.35f),
            rStart,
            a,
        )
    }
    if (capEnd) {
        drawCircle(
            Brush.radialGradient(listOf(cHighlight, cMid, cShadow), b - Offset(rEnd * 0.25f, rEnd * 0.3f), rEnd * 1.35f),
            rEnd,
            b,
        )
    }
    // Subtle bone-direction ridge sheen
    val ridgeOff = if (dotLight >= 0f) rMid * 0.30f else -rMid * 0.30f
    drawLine(
        Color.White.copy(alpha = 0.08f),
        Offset(a.x + nx * (ridgeOff * 0.7f) + ux * rStart * 0.3f, a.y + ny * (ridgeOff * 0.7f) + uy * rStart * 0.3f),
        Offset(b.x + nx * (ridgeOff * 0.5f) - ux * rEnd * 0.3f, b.y + ny * (ridgeOff * 0.5f) - uy * rEnd * 0.3f),
        (rMid * 0.28f).coerceAtLeast(1f),
        StrokeCap.Round,
    )
}

private fun DrawScope.drawArm(
    shoulder: Offset,
    elbow: Offset,
    hand: Offset,
    zs: Float,
    gripAngle: Float,
    skinH: Color,
    skinM: Color,
    skinS: Color,
    sleeveH: Color,
    sleeveM: Color,
    sleeveS: Color,
    scale: Float,
) {
    val s = zs * scale
    // Bare sculpted upper arm + forearm
    shadedLimb(shoulder, elbow, s * 0.022f, s * 0.021f, s * 0.017f, 0.45f, 1.18f, 1.08f, skinH, skinM, skinS)
    shadedLimb(elbow, hand, s * 0.017f, s * 0.016f, s * 0.0115f, 0.34f, 1.20f, 1.10f, skinH, skinM, skinS)
    // Fitted heather-gray t-shirt short sleeve covering proximal ~38% of upper arm
    val sleeveEnd = shoulder.lerp(elbow, 0.39f)
    shadedLimb(shoulder, sleeveEnd, s * 0.028f, s * 0.026f, s * 0.0235f, 0.48f, 1.08f, 1.08f, sleeveH, sleeveM, sleeveS, capStart = true, capEnd = false)
    // Soft cuff hem crease shadow
    val dx = elbow.x - shoulder.x
    val dy = elbow.y - shoulder.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    drawLine(sleeveS.copy(alpha = 0.65f), sleeveEnd + Offset(nx, ny) * (s * 0.023f), sleeveEnd - Offset(nx, ny) * (s * 0.023f), s * 0.0045f, StrokeCap.Round)
    // Shaded sculpted hand + thumb
    drawCircle(
        Brush.radialGradient(listOf(skinH, skinM, skinS), hand - Offset(s * 0.005f, s * 0.006f), s * 0.021f),
        s * 0.0145f,
        hand,
    )
    val fl = hypot(hand.x - elbow.x, hand.y - elbow.y).coerceAtLeast(1f)
    val fnx = -(hand.y - elbow.y) / fl
    val fny = (hand.x - elbow.x) / fl
    val rad = gripAngle * PI / 180.0
    val thumb = Offset((fnx * cos(rad) - fny * sin(rad)).toFloat(), (fnx * sin(rad) + fny * cos(rad)).toFloat())
    drawCircle(skinM, s * 0.006f, hand + thumb * (s * 0.0125f))
}

private fun DrawScope.drawLeg(
    hip: Offset,
    knee: Offset,
    ankle: Offset,
    toe: Offset,
    zs: Float,
    facing: Float,
    skinH: Color,
    skinM: Color,
    skinS: Color,
    shortH: Color,
    shortM: Color,
    shortS: Color,
    sockH: Color,
    sockS: Color,
    shoeLight: Color,
    shoeDark: Color,
    sole: Color,
    tread: Color,
    scale: Float,
) {
    val s = zs * scale
    // Sculpted bare lower thigh (quad + hamstring) and sculpted calf (gastrocnemius taper)
    shadedLimb(hip, knee, s * 0.036f, s * 0.033f, s * 0.022f, 0.44f, if (facing >= 0f) 1.18f else 1.05f, if (facing >= 0f) 1.05f else 1.18f, skinH, skinM, skinS)
    // Lower leg calf muscle taper
    shadedLimb(knee, ankle, s * 0.022f, s * 0.0255f, s * 0.014f, 0.34f, if (facing >= 0f) 1.05f else 1.26f, if (facing >= 0f) 1.26f else 1.05f, skinH, skinM, skinS)
    // Fitted matte-black athletic training shorts covering proximal ~50% of thigh
    val shortsHem = hip.lerp(knee, 0.50f)
    shadedLimb(hip, shortsHem, s * 0.043f, s * 0.040f, s * 0.0355f, 0.5f, 1.08f, 1.08f, shortH, shortM, shortS, capStart = true, capEnd = false)
    val tdx = knee.x - hip.x
    val tdy = knee.y - hip.y
    val tlen = hypot(tdx, tdy).coerceAtLeast(1f)
    val tnx = -tdy / tlen
    val tny = tdx / tlen
    drawLine(shortS.copy(alpha = 0.72f), shortsHem + Offset(tnx, tny) * (s * 0.035f), shortsHem - Offset(tnx, tny) * (s * 0.035f), s * 0.005f, StrokeCap.Round)
    // Low white crew sock cuff above ankle
    val sockTop = ankle.lerp(knee, 0.22f)
    shadedLimb(sockTop, ankle, s * 0.0165f, s * 0.0155f, s * 0.015f, 0.5f, 1.0f, 1.0f, sockH, sockH, sockS, capStart = false, capEnd = true)
    // Subtle kneecap studio highlight
    drawCircle(Color.White.copy(alpha = 0.14f), s * 0.0085f, knee + Offset(facing * s * 0.006f, -s * 0.005f))
    // Cushioned layered athletic trainer
    drawTrainer(ankle, toe, s, facing, shoeLight, shoeDark, sole, tread)
}

private fun DrawScope.drawTrainer(
    ankle: Offset,
    toe: Offset,
    zs: Float,
    facing: Float,
    upperLight: Color,
    upperDark: Color,
    sole: Color,
    tread: Color,
) {
    val heelOff = Offset(if (facing == 0f) 0f else -facing * zs * 0.012f, zs * 0.012f)
    val heel = ankle + heelOff
    val tip = toe + Offset(0f, zs * 0.010f)
    // Dark rubber outsole tread
    drawLine(tread, heel + Offset(0f, zs * 0.009f), tip + Offset(0f, zs * 0.008f), zs * 0.012f, StrokeCap.Round)
    // Crisp white cushioned midsole
    drawLine(sole, heel + Offset(0f, zs * 0.004f), tip + Offset(0f, zs * 0.003f), zs * 0.016f, StrokeCap.Round)
    // Contoured light-gray knit mesh upper
    drawLine(
        Brush.linearGradient(listOf(upperLight, upperDark), ankle - Offset(0f, zs * 0.02f), tip + Offset(0f, zs * 0.01f)),
        ankle,
        toe,
        zs * 0.027f,
        StrokeCap.Round,
    )
    // Subtle lace/collar highlight
    val mid = ankle.lerp(toe, 0.45f)
    drawLine(Color.White.copy(alpha = 0.35f), mid + Offset(0f, -zs * 0.007f), ankle.lerp(toe, 0.72f) + Offset(0f, -zs * 0.004f), zs * 0.004f, StrokeCap.Round)
}

private fun DrawScope.drawTorso(
    pose: CoachPose,
    front: Boolean,
    facing: Float,
    pal: CoachPalette,
    zs: Float,
    breathe: Float,
    pt: (Vec2) -> Offset,
) {
    val shL = pt(pose.shoulderL)
    val shR = pt(pose.shoulderR)
    val pel = pt(pose.pelvis)
    if (front) {
        val mid = Offset((shL.x + shR.x) / 2f, (shL.y + shR.y) / 2f)
        val waist = Offset(mid.x + (pel.x - mid.x) * 0.72f, mid.y + (pel.y - mid.y) * 0.72f)
        val halfSh = abs(shR.x - shL.x) / 2f
        val waistHalf = zs * 0.056f + breathe * 0.45f
        val hipHalf = zs * 0.068f
        val shirt = Path().apply {
            moveTo(shL.x - zs * 0.006f, shL.y - zs * 0.016f)
            lineTo(shR.x + zs * 0.006f, shR.y - zs * 0.016f)
            cubicTo(
                mid.x + halfSh * 0.96f + breathe, mid.y + zs * 0.08f,
                waist.x + waistHalf, waist.y - zs * 0.02f,
                waist.x + waistHalf, waist.y + zs * 0.012f,
            )
            lineTo(waist.x - waistHalf, waist.y + zs * 0.012f)
            cubicTo(
                waist.x - waistHalf, waist.y - zs * 0.02f,
                mid.x - halfSh * 0.96f - breathe, mid.y + zs * 0.08f,
                shL.x - zs * 0.006f, shL.y - zs * 0.016f,
            )
            close()
        }
        drawPath(
            shirt,
            Brush.linearGradient(
                colorStops = arrayOf(0f to pal.shirtLight, 0.50f to pal.shirtMid, 1f to pal.shirtShadow),
                start = Offset(shL.x, shL.y),
                end = Offset(shR.x, waist.y),
            ),
        )
        // Subtle shirt collar neckline shadow + hem crease
        drawArc(
            pal.shirtShadow.copy(alpha = 0.6f),
            0f,
            180f,
            false,
            Offset(mid.x - zs * 0.029f, mid.y - zs * 0.026f),
            Size(zs * 0.058f, zs * 0.024f),
            style = Stroke(zs * 0.005f, cap = StrokeCap.Round),
        )
        // Subtle pec/torso specular center fade
        drawOval(
            Color.White.copy(alpha = 0.09f),
            Offset(mid.x - zs * 0.048f, mid.y + zs * 0.012f),
            Size(zs * 0.096f, zs * 0.068f),
        )
        // Matte black athletic shorts pelvis block
        val shorts = Path().apply {
            moveTo(waist.x - waistHalf * 0.98f, waist.y + zs * 0.010f)
            lineTo(waist.x + waistHalf * 0.98f, waist.y + zs * 0.010f)
            lineTo(pel.x + hipHalf * 1.04f, pel.y + zs * 0.048f)
            lineTo(pel.x + zs * 0.008f, pel.y + zs * 0.048f)
            lineTo(pel.x, pel.y + zs * 0.022f)
            lineTo(pel.x - zs * 0.008f, pel.y + zs * 0.048f)
            lineTo(pel.x - hipHalf * 1.04f, pel.y + zs * 0.048f)
            close()
        }
        drawPath(
            shorts,
            Brush.linearGradient(
                colorStops = arrayOf(0f to pal.shortsLight, 0.55f to pal.shortsMid, 1f to pal.shortsShadow),
                start = Offset(pel.x - hipHalf, waist.y),
                end = Offset(pel.x + hipHalf, pel.y + zs * 0.04f),
            ),
        )
        // Subtle waistband stitch highlight
        drawLine(
            pal.shortsLight.copy(alpha = 0.65f),
            Offset(waist.x - waistHalf * 0.92f, waist.y + zs * 0.016f),
            Offset(waist.x + waistHalf * 0.92f, waist.y + zs * 0.016f),
            zs * 0.004f,
            StrokeCap.Round,
        )
    } else {
        val sh = Offset((shL.x + shR.x) / 2f, (shL.y + shR.y) / 2f)
        val dx = pel.x - sh.x
        val dy = pel.y - sh.y
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val waist = Offset(sh.x + dx * 0.72f, sh.y + dy * 0.72f)
        val chest = (zs * 0.052f + breathe)
        val back = zs * 0.047f
        val shirt = Path().apply {
            moveTo(sh.x - nx * chest * facing, sh.y - ny * chest * facing)
            quadraticTo(
                sh.x + dx * 0.28f - nx * (chest + zs * 0.007f) * facing,
                sh.y + dy * 0.28f - ny * (chest + zs * 0.007f) * facing,
                waist.x - nx * zs * 0.041f * facing,
                waist.y - ny * zs * 0.041f * facing,
            )
            lineTo(waist.x + nx * zs * 0.043f * facing, waist.y + ny * zs * 0.043f * facing)
            quadraticTo(
                sh.x + dx * 0.28f + nx * (back + zs * 0.004f) * facing,
                sh.y + dy * 0.28f + ny * (back + zs * 0.004f) * facing,
                sh.x + nx * back * facing,
                sh.y + ny * back * facing,
            )
            close()
        }
        drawPath(
            shirt,
            Brush.linearGradient(
                colorStops = arrayOf(0f to pal.shirtLight, 0.52f to pal.shirtMid, 1f to pal.shirtShadow),
                start = Offset(sh.x - nx * chest * facing, sh.y - ny * chest * facing),
                end = Offset(waist.x + nx * back * facing, waist.y + ny * back * facing),
            ),
        )
        // Fitted shorts hip block in side view
        shadedLimb(waist, pel, zs * 0.042f, zs * 0.046f, zs * 0.045f, 0.5f, 1.08f, 1.08f, pal.shortsLight, pal.shortsMid, pal.shortsShadow)
        // Subtle waistband edge
        drawLine(
            pal.shortsLight.copy(alpha = 0.65f),
            waist - Offset(nx, ny) * (zs * 0.039f),
            waist + Offset(nx, ny) * (zs * 0.040f),
            zs * 0.004f,
            StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawHead(
    pose: CoachPose,
    front: Boolean,
    facing: Float,
    pal: CoachPalette,
    zs: Float,
    pt: (Vec2) -> Offset,
) {
    val head = pt(pose.head)
    val r = BodyModel.HEAD_RADIUS * zs
    val shMid = Offset((pt(pose.shoulderL).x + pt(pose.shoulderR).x) / 2f, (pt(pose.shoulderL).y + pt(pose.shoulderR).y) / 2f)

    // Volumetric shaded neck cylinder connecting shoulder line cleanly to cranium
    shadedLimb(shMid, head, zs * 0.025f, zs * 0.020f, zs * 0.0195f, 0.5f, 1.0f, 1.0f, pal.skinLight, pal.skinMid, pal.skinShadow)
    // Soft jaw/chin cast shadow onto neck
    drawCircle(pal.skinShadow.copy(alpha = 0.42f), r * 0.72f, head + Offset(0f, r * 0.58f))

    if (front) {
        // 3D spherical face skin shading
        drawOval(
            Brush.radialGradient(
                colorStops = arrayOf(0f to pal.skinLight, 0.60f to pal.skinMid, 1f to pal.skinShadow),
                center = Offset(head.x - r * 0.25f, head.y - r * 0.30f),
                radius = r * 1.45f,
            ),
            Offset(head.x - r * 0.88f, head.y - r * 1.00f),
            Size(r * 1.76f, r * 2.02f),
        )
        // Ears
        drawCircle(pal.skinMid, r * 0.16f, Offset(head.x - r * 0.90f, head.y + r * 0.08f))
        drawCircle(pal.skinShadow, r * 0.16f, Offset(head.x + r * 0.90f, head.y + r * 0.08f))
        // Clean short neat dark hair matching studio athlete silhouette
        val hair = Path().apply {
            moveTo(head.x - r * 0.94f, head.y - r * 0.08f)
            cubicTo(head.x - r * 1.05f, head.y - r * 0.95f, head.x - r * 0.45f, head.y - r * 1.24f, head.x + r * 0.06f, head.y - r * 1.22f)
            cubicTo(head.x + r * 0.65f, head.y - r * 1.20f, head.x + r * 1.04f, head.y - r * 0.86f, head.x + r * 0.94f, head.y - r * 0.08f)
            cubicTo(head.x + r * 0.72f, head.y - r * 0.56f, head.x + r * 0.15f, head.y - r * 0.72f, head.x - r * 0.55f, head.y - r * 0.56f)
            cubicTo(head.x - r * 0.78f, head.y - r * 0.48f, head.x - r * 0.88f, head.y - r * 0.25f, head.x - r * 0.94f, head.y - r * 0.08f)
            close()
        }
        drawPath(
            hair,
            Brush.linearGradient(listOf(pal.hairHighlight, pal.hairBase, pal.hairShadow), head - Offset(r * 0.5f, r * 1.15f), head + Offset(r * 0.8f, 0f)),
        )
        // Subtle editorial facial features (brows, eyes, nose shadow, calm mouth)
        drawLine(pal.hairBase, Offset(head.x - r * 0.50f, head.y - r * 0.16f), Offset(head.x - r * 0.18f, head.y - r * 0.19f), r * 0.065f, StrokeCap.Round)
        drawLine(pal.hairBase, Offset(head.x + r * 0.18f, head.y - r * 0.19f), Offset(head.x + r * 0.50f, head.y - r * 0.16f), r * 0.065f, StrokeCap.Round)
        drawCircle(pal.hairShadow, r * 0.068f, Offset(head.x - r * 0.34f, head.y + r * 0.02f))
        drawCircle(pal.hairShadow, r * 0.068f, Offset(head.x + r * 0.34f, head.y + r * 0.02f))
        drawLine(pal.skinShadow.copy(alpha = 0.55f), Offset(head.x, head.y - r * 0.04f), Offset(head.x + r * 0.02f, head.y + r * 0.26f), r * 0.055f, StrokeCap.Round)
        drawLine(pal.skinShadow.copy(alpha = 0.65f), Offset(head.x - r * 0.22f, head.y + r * 0.48f), Offset(head.x + r * 0.22f, head.y + r * 0.48f), r * 0.05f, StrokeCap.Round)
    } else {
        // Side profile facing `facing` (+1 right, -1 left)
        drawOval(
            Brush.radialGradient(
                colorStops = arrayOf(0f to pal.skinLight, 0.58f to pal.skinMid, 1f to pal.skinShadow),
                center = Offset(head.x + facing * r * 0.16f, head.y - r * 0.26f),
                radius = r * 1.45f,
            ),
            Offset(head.x - r * 0.94f, head.y - r * 1.00f),
            Size(r * 1.88f, r * 2.02f),
        )
        // Subtle nose profile bridge
        drawCircle(pal.skinMid, r * 0.14f, Offset(head.x + facing * r * 0.94f, head.y + r * 0.16f))
        // Clean short neat dark hair hugging cranium
        val hair = Path().apply {
            moveTo(head.x + facing * r * 0.68f, head.y - r * 0.68f)
            cubicTo(
                head.x + facing * r * 0.40f, head.y - r * 1.24f,
                head.x - facing * r * 0.88f, head.y - r * 1.18f,
                head.x - facing * r * 1.04f, head.y - r * 0.10f,
            )
            cubicTo(
                head.x - facing * r * 1.04f, head.y + r * 0.46f,
                head.x - facing * r * 0.72f, head.y + r * 0.74f,
                head.x - facing * r * 0.40f, head.y + r * 0.66f,
            )
            cubicTo(
                head.x - facing * r * 0.20f, head.y + r * 0.12f,
                head.x + facing * r * 0.14f, head.y - r * 0.36f,
                head.x + facing * r * 0.68f, head.y - r * 0.68f,
            )
            close()
        }
        drawPath(
            hair,
            Brush.linearGradient(
                listOf(pal.hairHighlight, pal.hairBase, pal.hairShadow),
                head + Offset(-facing * r * 0.2f, -r * 1.15f),
                head + Offset(-facing * r * 0.8f, r * 0.5f),
            ),
        )
        // Ear + brow + eye + cheek tone
        drawCircle(pal.skinMid, r * 0.15f, Offset(head.x - facing * r * 0.22f, head.y + r * 0.14f))
        drawCircle(pal.skinShadow.copy(alpha = 0.5f), r * 0.08f, Offset(head.x - facing * r * 0.22f, head.y + r * 0.14f))
        drawLine(
            pal.hairBase,
            Offset(head.x + facing * r * 0.30f, head.y - r * 0.20f),
            Offset(head.x + facing * r * 0.66f, head.y - r * 0.18f),
            r * 0.065f,
            StrokeCap.Round,
        )
        drawCircle(pal.hairShadow, r * 0.072f, Offset(head.x + facing * r * 0.48f, head.y + r * 0.02f))
        drawLine(
            pal.skinShadow.copy(alpha = 0.58f),
            Offset(head.x + facing * r * 0.56f, head.y + r * 0.46f),
            Offset(head.x + facing * r * 0.78f, head.y + r * 0.44f),
            r * 0.045f,
            StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawBandLine(a: Offset, b: Offset, width: Float, pal: CoachPalette) {
    drawLine(pal.band, a, b, width, StrokeCap.Round)
    drawLine(pal.bandHighlight.copy(alpha = 0.6f), a, b, width * 0.35f, StrokeCap.Round)
}

private fun DrawScope.drawEquipment(
    routine: CoachRoutine,
    pose: CoachPose,
    front: Boolean,
    pal: CoachPalette,
    zs: Float,
    pt: (Vec2) -> Offset,
) {
    when (routine.equipment) {
        CoachEquipment.DUMBBELL_PAIR -> {
            rotate(pose.gripAngleL, pt(pose.handL)) { drawDumbbell(pt(pose.handL), zs * 0.080f, pal) }
            if (front) rotate(pose.gripAngleR, pt(pose.handR)) { drawDumbbell(pt(pose.handR), zs * 0.080f, pal) }
        }
        CoachEquipment.DUMBBELL_SINGLE -> rotate(pose.gripAngleL, pt(pose.handL)) { drawDumbbell(pt(pose.handL), zs * 0.080f, pal) }
        CoachEquipment.KETTLEBELL_PAIR -> {
            drawKettlebell(pt(pose.handL), zs * 0.105f, pal)
            drawKettlebell(pt(pose.handR), zs * 0.105f, pal)
        }
        CoachEquipment.KETTLEBELL -> drawKettlebell(pt(pose.handL), zs * 0.105f, pal)
        CoachEquipment.JUMP_ROPE -> {
            val angle = (pose.pedalAngleDeg ?: 0f) * PI / 180.0
            val a = pt(pose.handL)
            val b = pt(pose.handR)
            val middle = (a + b) / 2f
            val ropeY = pt(Vec2(0.5f, if (cos(angle) >= 0) 0.55f + 0.31f * cos(angle).toFloat() else 0.55f + 0.49f * cos(angle).toFloat())).y
            val rope = Path().apply {
                moveTo(a.x, a.y)
                quadraticTo(middle.x, 2f * ropeY - middle.y, b.x, b.y)
            }
            drawPath(rope, pal.equipDark, style = Stroke(zs * 0.0065f, cap = StrokeCap.Round))
            drawLine(pal.equipLight, a - Offset(0f, zs * 0.017f), a + Offset(0f, zs * 0.017f), zs * 0.015f, StrokeCap.Round)
            drawLine(pal.equipLight, b - Offset(0f, zs * 0.017f), b + Offset(0f, zs * 0.017f), zs * 0.015f, StrokeCap.Round)
        }
        CoachEquipment.LANDMINE -> {
            val grip = pt(pose.handL)
            val anchor = pt(Vec2(0.15f, 0.84f))
            drawLine(Brush.linearGradient(listOf(pal.metalLight, pal.metalDark), anchor, grip), anchor, grip, zs * 0.014f, StrokeCap.Round)
            drawPlate3D(grip, zs * 0.058f, pal)
        }
        CoachEquipment.EZ_BAR -> {
            val center = (pt(pose.handL) + pt(pose.handR)) / 2f
            val path = Path().apply {
                moveTo(center.x - zs * 0.19f, center.y)
                lineTo(center.x - zs * 0.11f, center.y)
                lineTo(center.x - zs * 0.07f, center.y - zs * 0.018f)
                lineTo(center.x, center.y)
                lineTo(center.x + zs * 0.07f, center.y - zs * 0.018f)
                lineTo(center.x + zs * 0.11f, center.y)
                lineTo(center.x + zs * 0.19f, center.y)
            }
            drawPath(path, Brush.linearGradient(listOf(pal.metalLight, pal.metalDark), center - Offset(0f, zs * 0.02f), center + Offset(0f, zs * 0.02f)), style = Stroke(zs * 0.012f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawSidePlate(center - Offset(zs * 0.16f, 0f), zs * 0.024f, zs * 0.088f, pal)
            drawSidePlate(center + Offset(zs * 0.16f, 0f), zs * 0.024f, zs * 0.088f, pal)
        }
        CoachEquipment.BARBELL -> {
            val grip = pt(pose.handL)
            if (front) {
                drawBarbell((grip + pt(pose.handR)) / 2f, zs * 0.40f, pal)
            } else {
                val radius = zs * if (routine.exerciseId == "barbell-deadlift") 0.085f else 0.058f
                drawPlate3D(grip, radius, pal)
            }
        }
        CoachEquipment.RESISTANCE_BAND -> if (routine.bandAnchor != CoachBandAnchor.HANDS) {
            fun band(a: Vec2, b: Vec2) = drawBandLine(pt(a), pt(b), zs * 0.011f, pal)
            when (routine.bandAnchor) {
                CoachBandAnchor.FEET_HANDS -> { band(pose.footL, pose.handL); band(pose.footR, pose.handR) }
                CoachBandAnchor.FOOT_HANDS -> { band(pose.footL, pose.handL); band(pose.footL, pose.handR) }
                CoachBandAnchor.FOOT_NECK -> { band(pose.footL, pose.neck); band(pose.footR, pose.neck) }
                CoachBandAnchor.POST_NECK -> band(routine.anchorPoint, pose.neck)
                CoachBandAnchor.POST_HANDS -> { band(routine.anchorPoint, pose.handL); band(routine.anchorPoint, pose.handR) }
                CoachBandAnchor.POST_ANKLE -> band(routine.anchorPoint, pose.ankleL)
                CoachBandAnchor.HIP_BELT -> { band(Vec2(0.20f, 0.84f), pose.pelvis); band(pose.pelvis, Vec2(0.77f, 0.84f)) }
                CoachBandAnchor.LEG_LOOPS -> { band(pose.ankleL, pose.ankleR); band(pose.kneeL, pose.kneeR) }
                CoachBandAnchor.HANDS -> Unit
            }
        } else when (routine.exerciseId) {
            "band-press" -> drawBandLine(pt(pose.shoulderL.lerp(pose.pelvis, 0.25f)), pt(pose.handL), zs * 0.011f, pal)
            "band-row" -> Unit
            else -> drawBandLine(pt(pose.handL), pt(pose.handR), zs * 0.011f, pal)
        }
        CoachEquipment.MEDICINE_BALL -> {
            val center = pt(pose.propPoint ?: pose.handL.lerp(pose.handR, 0.5f))
            val radius = zs * 0.056f
            drawCircle(
                Brush.radialGradient(listOf(pal.equipLight, pal.equipDark), center - Offset(radius * 0.35f, radius * 0.35f), radius * 1.45f),
                radius,
                center,
            )
            drawCircle(pal.equipAccent.copy(alpha = 0.55f), radius, center, style = Stroke(zs * 0.004f))
            drawLine(pal.equipDark.copy(alpha = 0.7f), center - Offset(radius * 0.92f, 0f), center + Offset(radius * 0.92f, 0f), zs * 0.004f)
            drawArc(pal.equipAccent.copy(alpha = 0.45f), -65f, 130f, false, center - Offset(radius * 0.4f, radius * 0.9f), Size(radius * 0.8f, radius * 1.8f), style = Stroke(zs * 0.003f))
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
                val ext = zs * 0.095f
                Offset(a.x - ux * ext, a.y - uy * ext) to Offset(b.x + ux * ext, b.y + uy * ext)
            } else {
                val mid = (a + b) / 2f
                Offset(mid.x - zs * 0.145f, mid.y + zs * 0.025f) to Offset(mid.x + zs * 0.145f, mid.y - zs * 0.025f)
            }
            drawLine(Brush.linearGradient(listOf(pal.woodLight, pal.woodDark), start, end), start, end, zs * 0.012f, StrokeCap.Round)
            drawCircle(pal.woodDark, zs * 0.007f, start)
            drawCircle(pal.woodDark, zs * 0.007f, end)
        }
        CoachEquipment.NONE -> Unit
    }
}

private fun DrawScope.drawPlate3D(center: Offset, radius: Float, pal: CoachPalette) {
    drawCircle(
        Brush.radialGradient(listOf(pal.equipLight, pal.equipDark), center - Offset(radius * 0.30f, radius * 0.32f), radius * 1.35f),
        radius,
        center,
    )
    drawCircle(pal.equipAccent.copy(alpha = 0.55f), radius * 0.80f, center, style = Stroke(radius * 0.08f))
    drawCircle(pal.metalLight, radius * 0.19f, center)
    drawCircle(pal.metalDark, radius * 0.09f, center)
}

private fun DrawScope.drawSidePlate(center: Offset, w: Float, h: Float, pal: CoachPalette) {
    drawRoundRect(
        Brush.linearGradient(listOf(pal.equipLight, pal.equipDark), center - Offset(w / 2f, h / 2f), center + Offset(w / 2f, h / 2f)),
        Offset(center.x - w / 2f, center.y - h / 2f),
        Size(w, h),
        CornerRadius(w * 0.25f),
    )
}

private fun DrawScope.drawDumbbell(hand: Offset, length: Float, pal: CoachPalette) {
    val half = length * 0.42f
    drawLine(
        Brush.linearGradient(listOf(pal.metalLight, pal.metalDark), hand - Offset(0f, length * 0.1f), hand + Offset(0f, length * 0.1f)),
        Offset(hand.x - half, hand.y),
        Offset(hand.x + half, hand.y),
        length * 0.14f,
        StrokeCap.Round,
    )
    drawSidePlate(Offset(hand.x - half, hand.y), length * 0.24f, length * 0.52f, pal)
    drawSidePlate(Offset(hand.x + half, hand.y), length * 0.24f, length * 0.52f, pal)
}

private fun DrawScope.drawKettlebell(hand: Offset, size: Float, pal: CoachPalette) {
    val bell = Offset(hand.x, hand.y + size * 0.34f)
    drawArc(
        pal.equipDark,
        180f,
        180f,
        false,
        Offset(hand.x - size * 0.22f, hand.y - size * 0.07f),
        Size(size * 0.44f, size * 0.44f),
        style = Stroke(size * 0.088f, cap = StrokeCap.Round),
    )
    drawArc(
        pal.equipLight.copy(alpha = 0.65f),
        200f,
        85f,
        false,
        Offset(hand.x - size * 0.22f, hand.y - size * 0.07f),
        Size(size * 0.44f, size * 0.44f),
        style = Stroke(size * 0.032f, cap = StrokeCap.Round),
    )
    val r = size * 0.29f
    drawCircle(
        Brush.radialGradient(listOf(pal.equipLight, pal.equipDark), bell - Offset(r * 0.32f, r * 0.36f), r * 1.45f),
        r,
        bell,
    )
    drawCircle(pal.equipAccent.copy(alpha = 0.45f), r * 0.28f, bell + Offset(-r * 0.22f, -r * 0.26f))
}

private fun DrawScope.drawBarbell(center: Offset, width: Float, pal: CoachPalette) {
    val half = width * 0.5f
    drawLine(
        Brush.linearGradient(listOf(pal.metalLight, pal.metalDark), center - Offset(0f, width * 0.02f), center + Offset(0f, width * 0.02f)),
        Offset(center.x - half, center.y),
        Offset(center.x + half, center.y),
        width * 0.024f,
        StrokeCap.Round,
    )
    drawSidePlate(Offset(center.x - half + width * 0.01f, center.y), width * 0.048f, width * 0.21f, pal)
    drawSidePlate(Offset(center.x + half - width * 0.01f, center.y), width * 0.048f, width * 0.21f, pal)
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
    if (routine.equipment == CoachEquipment.RESISTANCE_BAND && routine.bandAnchor in listOf(
            CoachBandAnchor.POST_HANDS, CoachBandAnchor.POST_NECK, CoachBandAnchor.POST_ANKLE,
        )
    ) {
        val anchor = pt(routine.anchorPoint)
        drawLine(Brush.linearGradient(listOf(pal.propFrameLight, pal.propFrameDark), anchor - Offset(zs * 0.01f, 0f), anchor + Offset(zs * 0.01f, 0f)), Offset(anchor.x, y(0.12f)), Offset(anchor.x, floorY), zs * 0.020f, StrokeCap.Round)
        drawCircle(pal.band, zs * 0.016f, anchor)
    }
    routine.support?.let { support ->
        val start = pt(support.from)
        val end = pt(support.to)
        listOf(start.lerp(end, 0.18f), start.lerp(end, 0.82f)).forEach { base ->
            drawLine(pal.propFrameDark, base, Offset(base.x, floorY), zs * 0.020f, StrokeCap.Round)
            drawLine(pal.propFrameLight, Offset(base.x - zs * 0.032f, floorY), Offset(base.x + zs * 0.032f, floorY), zs * 0.012f, StrokeCap.Round)
        }
        drawLine(pal.propPadDark, start, end, zs * 0.044f, StrokeCap.Round)
        drawLine(pal.propPadLight, start + Offset(0f, -zs * 0.006f), end + Offset(0f, -zs * 0.006f), zs * 0.028f, StrokeCap.Round)
        return
    }
    when (routine.prop) {
        CoachProp.STABILITY_BALL -> {
            val center = pt(pose.propPoint ?: Vec2(0.73f, 0.80f))
            val radius = zs * 0.098f
            drawOval(pal.shadow, Offset(center.x - radius * 0.7f, floorY - zs * 0.01f), Size(radius * 1.4f, zs * 0.022f))
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFBCC4D0), Color(0xFF7D8798), Color(0xFF454C59)), center - Offset(radius * 0.34f, radius * 0.34f), radius * 1.45f),
                radius,
                center,
            )
            drawOval(Color.White.copy(alpha = 0.14f), center - Offset(radius * 0.36f, radius * 0.94f), Size(radius * 0.72f, radius * 1.88f), style = Stroke(zs * 0.003f))
            drawLine(Color.Black.copy(alpha = 0.12f), center - Offset(radius * 0.96f, 0f), center + Offset(radius * 0.96f, 0f), zs * 0.003f)
        }
        CoachProp.AB_ROLLER -> {
            val gripMid = pt(pose.handL.lerp(pose.handR, 0.5f))
            val radius = zs * 0.044f
            val center = Offset(gripMid.x, floorY - radius)
            drawMat(x(0.10f), floorY, zs * 0.36f, u, pal)
            drawCircle(
                Brush.radialGradient(listOf(pal.equipLight, pal.equipDark), center - Offset(radius * 0.3f, radius * 0.3f), radius * 1.4f),
                radius,
                center,
            )
            drawCircle(pal.equipAccent, zs * 0.028f, center, style = Stroke(zs * 0.005f))
            drawLine(pal.metalLight, Offset(gripMid.x - zs * 0.056f, gripMid.y), Offset(gripMid.x + zs * 0.056f, gripMid.y), zs * 0.012f, StrokeCap.Round)
        }
        CoachProp.STEP -> {
            val topLeft = pt(Vec2(0.51f, 0.735f))
            drawRoundRect(
                Brush.verticalGradient(listOf(pal.propPadLight, pal.propPadDark), startY = topLeft.y, endY = floorY),
                topLeft,
                Size(zs * 0.24f, floorY - topLeft.y),
                CornerRadius(zs * 0.012f),
            )
            drawLine(pal.propFrameLight, topLeft + Offset(zs * 0.01f, zs * 0.004f), topLeft + Offset(zs * 0.23f, zs * 0.004f), zs * 0.008f, StrokeCap.Round)
        }
        CoachProp.NONE -> Unit
        CoachProp.CHAIR -> {
            val seatY = y(0.64f)
            if (routine.view == CoachView.FRONT) {
                val left = x(0.35f)
                val right = x(0.65f)
                drawLine(pal.propFrameDark, Offset(left + 10f * u, seatY + 10f * u), Offset(left + 10f * u, floorY), 6.5f * u, StrokeCap.Round)
                drawLine(pal.propFrameDark, Offset(right - 10f * u, seatY + 10f * u), Offset(right - 10f * u, floorY), 6.5f * u, StrokeCap.Round)
                drawRoundRect(Brush.verticalGradient(listOf(pal.woodLight, pal.woodDark), y(0.30f), seatY), Offset(left, y(0.30f)), Size(right - left, seatY - y(0.30f)), CornerRadius(14f * u))
                drawRoundRect(Brush.verticalGradient(listOf(pal.woodLight, pal.woodDark), seatY, seatY + 16f * u), Offset(left - 8f * u, seatY), Size(right - left + 16f * u, 14f * u), CornerRadius(7f * u))
            } else {
                val left = x(0.34f)
                val right = x(0.51f)
                drawLine(pal.propFrameDark, Offset(left + 3f * u, seatY + 5f * u), Offset(left + 3f * u, floorY), 6.5f * u, StrokeCap.Round)
                drawLine(pal.propFrameDark, Offset(right, seatY + 5f * u), Offset(right, floorY), 6.5f * u, StrokeCap.Round)
                drawLine(Brush.linearGradient(listOf(pal.woodLight, pal.woodDark), Offset(left, y(0.31f)), Offset(left, seatY)), Offset(left, y(0.31f)), Offset(left, seatY), 8.5f * u, StrokeCap.Round)
                drawRoundRect(Brush.verticalGradient(listOf(pal.woodLight, pal.woodDark), seatY - 5f * u, seatY + 10f * u), Offset(left - 5f * u, seatY - 5f * u), Size(right - left + 13f * u, 14f * u), CornerRadius(7f * u))
            }
        }
        CoachProp.WALL -> {
            val wallX = x(0.78f)
            drawRect(pal.wallProp, Offset(wallX, y(0.06f)), Size(x(1.25f) - wallX, floorY - y(0.06f)))
            drawLine(pal.wallPropEdge, Offset(wallX, y(0.06f)), Offset(wallX, floorY), 3.5f * u)
        }
        CoachProp.COUNTER -> {
            val cx = x(0.69f)
            val cy = y(0.55f)
            drawRect(Brush.linearGradient(listOf(pal.wallProp, pal.baseboardShade), Offset(cx, cy), Offset(cx + zs * 0.24f, cy)), Offset(cx, cy), Size(zs * 0.24f, floorY - cy))
            drawRoundRect(Brush.verticalGradient(listOf(pal.woodLight, pal.woodDark), cy - 8f * u, cy + 7f * u), Offset(cx - 12f * u, cy - 8f * u), Size(zs * 0.27f, 14f * u), CornerRadius(6f * u))
        }
        CoachProp.BENCH -> {
            val rearFoot = routine.exerciseId == "bulgarian-split-squat"
            val left = x(if (rearFoot) 0.12f else 0.24f)
            val right = x(if (rearFoot) 0.34f else 0.64f)
            val top = y(if (rearFoot) 0.719f else 0.65f)
            drawLine(pal.propFrameDark, Offset(left + 16f * u, top + 15f * u), Offset(left + 16f * u, floorY), 8f * u, StrokeCap.Round)
            drawLine(pal.propFrameDark, Offset(right - 16f * u, top + 15f * u), Offset(right - 16f * u, floorY), 8f * u, StrokeCap.Round)
            drawLine(pal.propFrameLight, Offset(left + 4f * u, floorY), Offset(left + 28f * u, floorY), 6f * u, StrokeCap.Round)
            drawLine(pal.propFrameLight, Offset(right - 28f * u, floorY), Offset(right - 4f * u, floorY), 6f * u, StrokeCap.Round)
            drawRoundRect(Brush.verticalGradient(listOf(pal.propPadLight, pal.propPadDark), top, top + 18f * u), Offset(left, top), Size(right - left, 18f * u), CornerRadius(8f * u))
            drawLine(Color.White.copy(alpha = 0.14f), Offset(left + 8f * u, top + 3f * u), Offset(right - 8f * u, top + 3f * u), 2f * u, StrokeCap.Round)
        }
        CoachProp.MAT -> drawMat(x(0.10f), floorY, zs * 0.80f, u, pal)
        CoachProp.TREADMILL -> {
            drawRoundRect(Brush.verticalGradient(listOf(pal.propPadLight, pal.propPadDark), y(0.84f), y(0.89f)), Offset(x(0.15f), y(0.84f)), Size(zs * 0.66f, zs * 0.044f), CornerRadius(zs * 0.014f))
            drawLine(pal.propFrameDark, pt(Vec2(0.78f, 0.85f)), pt(Vec2(0.81f, 0.35f)), zs * 0.020f, StrokeCap.Round)
            drawLine(pal.propPadLight, pt(Vec2(0.73f, 0.34f)), pt(Vec2(0.88f, 0.34f)), zs * 0.025f, StrokeCap.Round)
            drawRoundRect(pal.propPadDark, pt(Vec2(0.76f, 0.25f)), Size(zs * 0.12f, zs * 0.075f), CornerRadius(zs * 0.01f))
        }
        CoachProp.RECUMBENT_BIKE -> {
            drawLine(pal.propFrameDark, pt(Vec2(0.18f, 0.84f)), pt(Vec2(0.80f, 0.84f)), zs * 0.026f, StrokeCap.Round)
            drawLine(pal.propPadDark, pt(Vec2(0.20f, 0.43f)), pt(Vec2(0.29f, 0.66f)), zs * 0.056f, StrokeCap.Round)
            drawLine(pal.propPadLight, pt(Vec2(0.24f, 0.67f)), pt(Vec2(0.38f, 0.67f)), zs * 0.036f, StrokeCap.Round)
            drawLine(pal.propFrameDark, pt(Vec2(0.29f, 0.68f)), pt(Vec2(0.29f, 0.84f)), zs * 0.02f)
            val w = pt(Vec2(0.70f, 0.71f))
            drawCircle(Brush.radialGradient(listOf(pal.propPadLight, pal.propPadDark), w - Offset(zs * 0.04f, zs * 0.04f), zs * 0.16f), zs * 0.12f, w)
            val crank = pt(Vec2(0.59f, 0.71f))
            drawLine(pal.metalLight, pt(pose.footL), pt(pose.footR), zs * 0.012f)
            drawCircle(pal.equipAccent, zs * 0.018f, crank)
        }
        CoachProp.ELLIPTICAL -> {
            drawLine(pal.propFrameDark, pt(Vec2(0.17f, 0.85f)), pt(Vec2(0.83f, 0.85f)), zs * 0.024f, StrokeCap.Round)
            val w = pt(Vec2(0.73f, 0.73f))
            drawCircle(Brush.radialGradient(listOf(pal.propPadLight, pal.propPadDark), w - Offset(zs * 0.04f, zs * 0.04f), zs * 0.16f), zs * 0.12f, w)
            listOf(pose.handL to pose.footL, pose.handR to pose.footR).forEach { (hand, foot) ->
                drawLine(pal.propFrameLight, pt(Vec2(0.72f, 0.73f)), pt(foot), zs * 0.014f, StrokeCap.Round)
                drawLine(pal.propFrameDark, pt(foot), pt(hand), zs * 0.014f, StrokeCap.Round)
                val pedal = pt(foot)
                drawLine(pal.equipDark, pedal - Offset(zs * 0.065f, 0f), pedal + Offset(zs * 0.025f, 0f), zs * 0.018f, StrokeCap.Round)
            }
        }
        CoachProp.ROWER -> {
            drawLine(pal.metalLight, pt(Vec2(0.20f, 0.68f)), pt(Vec2(0.75f, 0.68f)), zs * 0.022f, StrokeCap.Round)
            drawLine(pal.propFrameDark, pt(Vec2(0.24f, 0.68f)), pt(Vec2(0.24f, 0.85f)), zs * 0.016f)
            drawLine(pal.propFrameDark, pt(Vec2(0.72f, 0.68f)), pt(Vec2(0.72f, 0.85f)), zs * 0.016f)
            val seat = pt(Vec2(pose.pelvis.x, pose.pelvis.y + 0.025f))
            drawLine(pal.propPadDark, seat - Offset(zs * 0.065f, 0f), seat + Offset(zs * 0.065f, 0f), zs * 0.024f, StrokeCap.Round)
            drawLine(pal.propFrameDark, pt(Vec2(0.61f, 0.71f)), pt(Vec2(0.73f, 0.80f)), zs * 0.02f)
            val w = pt(Vec2(0.84f, 0.72f))
            drawCircle(Brush.radialGradient(listOf(pal.propPadLight, pal.propPadDark), w - Offset(zs * 0.04f, zs * 0.04f), zs * 0.16f), zs * 0.12f, w)
            drawLine(pal.equipAccent, pt(Vec2(0.95f, 0.62f)), pt(pose.handL), zs * 0.006f)
            drawLine(pal.equipDark, pt(pose.handL) - Offset(0f, zs * 0.026f), pt(pose.handL) + Offset(0f, zs * 0.026f), zs * 0.015f, StrokeCap.Round)
        }
        CoachProp.UPRIGHT_DUMBBELL -> {
            val center = pt(Vec2(0.70f, 0.82f))
            rotate(90f, center) { drawDumbbell(center, zs * 0.088f, pal) }
        }
        CoachProp.PULL_UP_BAR -> {
            val top = y(routine.anchorPoint.y)
            drawLine(pal.propFrameDark, Offset(x(0.20f), top), Offset(x(0.20f), floorY), zs * 0.016f, StrokeCap.Round)
            drawLine(pal.propFrameDark, Offset(x(0.80f), top), Offset(x(0.80f), floorY), zs * 0.016f, StrokeCap.Round)
            drawLine(Brush.linearGradient(listOf(pal.metalLight, pal.metalDark), Offset(x(0.20f), top - 6f * u), Offset(x(0.20f), top + 6f * u)), Offset(x(0.20f), top), Offset(x(0.80f), top), zs * 0.018f, StrokeCap.Round)
        }
        CoachProp.STATIONARY_BIKE, CoachProp.FAN_BIKE -> {
            val crank = pt(BIKE_CRANK_CENTER)
            val seat = pt(Vec2(0.43f, 0.545f))
            val stemBase = Offset(x(0.68f), floorY - 8f * u)
            val handlebar = pt(Vec2(0.66f, 0.39f))
            val rearBase = Offset(x(0.32f), floorY - 8f * u)
            drawLine(pal.propFrameDark, rearBase, stemBase, 10f * u, StrokeCap.Round)
            val wheel = pt(Vec2(0.67f, 0.71f))
            drawCircle(Brush.radialGradient(listOf(pal.propPadLight, pal.propPadDark), wheel - Offset(zs * 0.04f, zs * 0.04f), zs * 0.19f), zs * 0.14f, wheel)
            drawCircle(pal.propFrameLight.copy(alpha = 0.5f), zs * 0.14f, wheel, style = Stroke(3.5f * u))
            val frame = Path().apply {
                moveTo(rearBase.x, rearBase.y)
                lineTo(seat.x, seat.y)
                lineTo(crank.x, crank.y)
                lineTo(handlebar.x, handlebar.y)
            }
            drawPath(frame, pal.propFrameDark, style = Stroke(8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawRoundRect(pal.propPadDark, Offset(seat.x - 18f * u, seat.y - 2f * u), Size(36f * u, 12f * u), CornerRadius(6f * u))
            val deg = (pose.pedalAngleDeg ?: 0f) * (PI / 180.0)
            val r = BIKE_CRANK_RADIUS * zs
            val p1 = Offset(crank.x + (r * cos(deg)).toFloat(), crank.y + (r * sin(deg)).toFloat())
            val p2 = Offset(crank.x - (r * cos(deg)).toFloat(), crank.y - (r * sin(deg)).toFloat())
            drawLine(pal.metalLight, p1, p2, 5f * u, StrokeCap.Round)
            drawCircle(pal.equipAccent, 7f * u, crank)
            if (routine.prop == CoachProp.FAN_BIKE) {
                listOf(pose.handL, pose.handR).forEach { hand ->
                    drawLine(pal.propFrameDark, pt(Vec2(0.68f, 0.70f)), pt(hand), zs * 0.015f, StrokeCap.Round)
                    drawCircle(pal.equipDark, zs * 0.014f, pt(hand))
                }
            }
        }
    }
}

private fun DrawScope.drawMat(left: Float, floorY: Float, width: Float, u: Float, pal: CoachPalette) {
    drawRoundRect(
        Brush.verticalGradient(listOf(pal.matTop, pal.matEdge), floorY - 8f * u, floorY + 4f * u),
        Offset(left, floorY - 7f * u),
        Size(width, 11f * u),
        CornerRadius(5f * u),
    )
    drawLine(Color.White.copy(alpha = 0.14f), Offset(left + 6f * u, floorY - 5f * u), Offset(left + width - 6f * u, floorY - 5f * u), 1.5f * u, StrokeCap.Round)
}

private fun Offset.lerp(other: Offset, t: Float) = Offset(x + (other.x - x) * t, y + (other.y - y) * t)
