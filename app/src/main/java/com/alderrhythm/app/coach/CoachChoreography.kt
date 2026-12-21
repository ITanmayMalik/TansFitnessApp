package com.alderrhythm.app.coach

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

internal data class Vec2(val x: Float, val y: Float) {
    fun lerp(other: Vec2, t: Float) = Vec2(x + (other.x - x) * t, y + (other.y - y) * t)
    fun distanceTo(other: Vec2): Float = hypot(other.x - x, other.y - y)
}

internal enum class CoachView { SIDE, FRONT, THREE_QUARTER }

internal enum class CoachProp { NONE, CHAIR, WALL, BENCH, MAT, COUNTER, STATIONARY_BIKE, PULL_UP_BAR, UPRIGHT_DUMBBELL, TREADMILL, RECUMBENT_BIKE, ELLIPTICAL, ROWER, FAN_BIKE, STABILITY_BALL, AB_ROLLER, STEP }

internal enum class CoachEquipment { NONE, DUMBBELL_PAIR, DUMBBELL_SINGLE, KETTLEBELL, BARBELL, RESISTANCE_BAND, KETTLEBELL_PAIR, EZ_BAR, LANDMINE, JUMP_ROPE, MEDICINE_BALL, POLE }

internal enum class CoachBandAnchor { HANDS, FEET_HANDS, FOOT_NECK, POST_NECK, POST_HANDS, POST_ANKLE, HIP_BELT, LEG_LOOPS, FOOT_HANDS }

internal enum class TargetZone { GLUTES_LEGS, CHEST_ARMS, UPPER_BACK, SHOULDERS, CORE_PELVIS, CALVES_ANKLES, FULL_BODY }

internal enum class BreathPhase(val label: String) {
    INHALE("Inhale"),
    EXHALE("Exhale"),
    STEADY("Breathe steadily"),
}

internal data class CoachPose(
    val head: Vec2,
    val neck: Vec2,
    val shoulderL: Vec2,
    val shoulderR: Vec2,
    val elbowL: Vec2,
    val elbowR: Vec2,
    val handL: Vec2,
    val handR: Vec2,
    val pelvis: Vec2,
    val kneeL: Vec2,
    val kneeR: Vec2,
    val ankleL: Vec2,
    val ankleR: Vec2,
    val footL: Vec2,
    val footR: Vec2,
    val chestExpansion: Float = 0f,
    val pedalAngleDeg: Float? = null,
    val gripAngleL: Float = 0f,
    val gripAngleR: Float = 0f,
    // Perspective foreshortening, without changing the coach's anatomical bone length.
    val thighProjectionL: Float = 1f,
    val thighProjectionR: Float = 1f,
    val shoulderElevation: Float = 0f,
    val forearmProjectionL: Float = 1f,
    val forearmProjectionR: Float = 1f,
    val propPoint: Vec2? = null,
    val projectedArms: Boolean = false,
    val upperArmProjectionL: Float = 1f,
    val upperArmProjectionR: Float = 1f,
) {
    fun allLandmarks(): List<Vec2> = listOf(
        head, neck, shoulderL, shoulderR, elbowL, elbowR, handL, handR,
        pelvis, kneeL, kneeR, ankleL, ankleR, footL, footR,
    )

    fun lerp(other: CoachPose, t: Float): CoachPose = CoachPose(
        head = head.lerp(other.head, t),
        neck = neck.lerp(other.neck, t),
        shoulderL = shoulderL.lerp(other.shoulderL, t),
        shoulderR = shoulderR.lerp(other.shoulderR, t),
        elbowL = elbowL.lerp(other.elbowL, t),
        elbowR = elbowR.lerp(other.elbowR, t),
        handL = handL.lerp(other.handL, t),
        handR = handR.lerp(other.handR, t),
        pelvis = pelvis.lerp(other.pelvis, t),
        kneeL = kneeL.lerp(other.kneeL, t),
        kneeR = kneeR.lerp(other.kneeR, t),
        ankleL = ankleL.lerp(other.ankleL, t),
        ankleR = ankleR.lerp(other.ankleR, t),
        footL = footL.lerp(other.footL, t),
        footR = footR.lerp(other.footR, t),
        chestExpansion = chestExpansion + (other.chestExpansion - chestExpansion) * t,
        pedalAngleDeg = other.pedalAngleDeg ?: pedalAngleDeg,
        gripAngleL = gripAngleL + (other.gripAngleL - gripAngleL) * t,
        gripAngleR = gripAngleR + (other.gripAngleR - gripAngleR) * t,
        thighProjectionL = thighProjectionL + (other.thighProjectionL - thighProjectionL) * t,
        thighProjectionR = thighProjectionR + (other.thighProjectionR - thighProjectionR) * t,
        shoulderElevation = shoulderElevation + (other.shoulderElevation - shoulderElevation) * t,
        forearmProjectionL = forearmProjectionL + (other.forearmProjectionL - forearmProjectionL) * t,
        forearmProjectionR = forearmProjectionR + (other.forearmProjectionR - forearmProjectionR) * t,
        propPoint = propPoint?.lerp(other.propPoint ?: propPoint, t) ?: other.propPoint,
    projectedArms = projectedArms || other.projectedArms,
        upperArmProjectionL = upperArmProjectionL + (other.upperArmProjectionL - upperArmProjectionL) * t,
        upperArmProjectionR = upperArmProjectionR + (other.upperArmProjectionR - upperArmProjectionR) * t,
    )
}

internal data class CoachKeyframe(
    val progress: Float,
    val label: String,
    val cue: String,
    val breath: BreathPhase,
    val pose: CoachPose,
)

/** Bench endpoints are authored with the pose, including incline and decline support. */
internal data class CoachSupport(val from: Vec2, val to: Vec2)

internal data class CoachRoutine(
    val exerciseId: String,
    val title: String,
    val view: CoachView,
    val prop: CoachProp,
    val equipment: CoachEquipment,
    val cycleSeconds: Float,
    val keyframes: List<CoachKeyframe>,
    val formChecklist: List<String>,
    val accessibilityDescription: String,
    val cyclic: Boolean = false,
    val support: CoachSupport? = null,
    val bandAnchor: CoachBandAnchor = CoachBandAnchor.HANDS,
    val anchorPoint: Vec2 = Vec2(.85f,.5f),
    val continuousKeyframes: Boolean = false,
)

internal data class CoachSample(
    val pose: CoachPose,
    val stepIndex: Int,
    val stepCount: Int,
    val phaseLabel: String,
    val activeCue: String,
    val breath: BreathPhase,
)

/** Solves a 2-bone hinge (e.g. hip -> knee -> ankle) so the knee stays naturally bent toward bendSign (+1 right/forward). */
internal fun solveTwoBone(root: Vec2, target: Vec2, len1: Float, len2: Float, bendSign: Float = 1f): Vec2 {
    val dx = target.x - root.x
    val dy = target.y - root.y
    val dist = hypot(dx, dy).coerceIn(0.01f, len1 + len2 - 0.002f)
    val a = (len1 * len1 - len2 * len2 + dist * dist) / (2f * dist)
    val hSq = (len1 * len1 - a * a).coerceAtLeast(0f)
    val h = sqrt(hSq)
    val mx = root.x + a * dx / dist
    val my = root.y + a * dy / dist
    // Perpendicular vector oriented so positive bendSign bends knee forward (+x) when leg points down.
    val px = dy / dist
    val py = -dx / dist
    return Vec2(mx + h * px * bendSign, my + h * py * bendSign)
}

/** Quintic smootherstep: zero velocity and acceleration at both ends, so movements settle instead of snapping. */
private fun easeInOutCos(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

private fun p(x: Float, y: Float) = Vec2(x, y)

// Shared studio floor height (normalized 0..1)
internal const val STUDIO_FLOOR_Y = 0.86f
internal val BIKE_CRANK_CENTER = Vec2(0.54f, 0.72f)
internal const val BIKE_CRANK_RADIUS = 0.088f

// Reusable seated side pose (facing right, sitting on chair at x=0.38..0.49, seat y=0.63)
private fun seatedSidePose(
    trunkLeanX: Float = 0f,
    shoulderYOffset: Float = 0f,
    handL: Vec2 = p(0.51f, 0.56f),
    handR: Vec2 = p(0.52f, 0.57f),
    elbowL: Vec2 = p(0.45f, 0.48f),
    elbowR: Vec2 = p(0.44f, 0.49f),
    kneeL: Vec2 = p(0.58f, 0.62f),
    kneeR: Vec2 = p(0.56f, 0.62f),
    ankleL: Vec2 = p(0.59f, 0.83f),
    ankleR: Vec2 = p(0.57f, 0.83f),
    footL: Vec2 = p(0.65f, 0.85f),
    footR: Vec2 = p(0.63f, 0.85f),
    chestExpansion: Float = 0f,
): CoachPose {
    val pelvis = p(0.43f, 0.61f)
    val neck = p(0.42f + trunkLeanX, 0.34f + shoulderYOffset)
    val head = p(0.43f + trunkLeanX * 1.1f, 0.25f + shoulderYOffset)
    val sh = p(0.42f + trunkLeanX, 0.38f + shoulderYOffset)
    return CoachPose(
        head = head, neck = neck,
        shoulderL = p(sh.x + 0.01f, sh.y), shoulderR = p(sh.x - 0.01f, sh.y + 0.01f),
        elbowL = elbowL, elbowR = elbowR,
        handL = handL, handR = handR,
        pelvis = pelvis,
        kneeL = kneeL, kneeR = kneeR,
        ankleL = ankleL, ankleR = ankleR,
        footL = footL, footR = footR,
        chestExpansion = chestExpansion,
    )
}

// Standing side pose (facing right, feet centered around x=0.48)
private fun standingSidePose(
    pelvisX: Float = 0.47f,
    pelvisY: Float = 0.50f,
    trunkLeanX: Float = 0.01f,
    elbowL: Vec2 = p(0.47f, 0.43f),
    elbowR: Vec2 = p(0.46f, 0.44f),
    handL: Vec2 = p(0.50f, 0.53f),
    handR: Vec2 = p(0.49f, 0.54f),
    kneeL: Vec2 = p(0.49f, 0.68f),
    kneeR: Vec2 = p(0.47f, 0.68f),
    ankleL: Vec2 = p(0.48f, 0.83f),
    ankleR: Vec2 = p(0.46f, 0.83f),
    footL: Vec2 = p(0.55f, 0.85f),
    footR: Vec2 = p(0.53f, 0.85f),
    chestExpansion: Float = 0f,
): CoachPose {
    val pelvis = p(pelvisX, pelvisY)
    val sh = p(pelvisX + trunkLeanX, pelvisY - 0.22f)
    val neck = p(sh.x + 0.005f, sh.y - 0.04f)
    val head = p(neck.x + 0.01f, neck.y - 0.08f)
    return CoachPose(
        head = head, neck = neck,
        shoulderL = p(sh.x + 0.01f, sh.y), shoulderR = p(sh.x - 0.01f, sh.y + 0.01f),
        elbowL = elbowL, elbowR = elbowR,
        handL = handL, handR = handR,
        pelvis = pelvis,
        kneeL = kneeL, kneeR = kneeR,
        ankleL = ankleL, ankleR = ankleR,
        footL = footL, footR = footR,
        chestExpansion = chestExpansion,
    )
}

// Standing front pose (centered at x=0.50)
private fun standingFrontPose(
    elbowL: Vec2 = p(0.39f, 0.43f),
    elbowR: Vec2 = p(0.61f, 0.43f),
    handL: Vec2 = p(0.38f, 0.54f),
    handR: Vec2 = p(0.62f, 0.54f),
    hipShiftX: Float = 0f,
    stanceHalf: Float = 0.065f,
    kneeLY: Float = 0.68f,
    kneeRY: Float = 0.68f,
    footLY: Float = 0.85f,
    footRY: Float = 0.85f,
): CoachPose = CoachPose(
    head = p(0.50f + hipShiftX * 0.4f, 0.19f),
    neck = p(0.50f + hipShiftX * 0.3f, 0.26f),
    shoulderL = p(0.42f + hipShiftX * 0.25f, 0.30f),
    shoulderR = p(0.58f + hipShiftX * 0.25f, 0.30f),
    elbowL = elbowL, elbowR = elbowR,
    handL = handL, handR = handR,
    pelvis = p(0.50f + hipShiftX, 0.50f),
    kneeL = p(0.50f - stanceHalf, kneeLY),
    kneeR = p(0.50f + stanceHalf, kneeRY),
    ankleL = p(0.50f - stanceHalf - 0.005f, footLY - 0.025f),
    ankleR = p(0.50f + stanceHalf + 0.005f, footRY - 0.025f),
    footL = p(0.50f - stanceHalf - 0.025f, footLY),
    footR = p(0.50f + stanceHalf + 0.025f, footRY),
)

internal object CoachCatalog {

    private val baseRoutines: List<CoachRoutine> = listOf(
        // --- Warm-ups ---
        CoachRoutine(
            exerciseId = "warmup-march",
            title = "Gentle warm-up march",
            view = CoachView.SIDE,
            prop = CoachProp.NONE,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 2.8f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Left knee lift", "Lift left knee gently while right arm swings forward.", BreathPhase.STEADY,
                    standingSidePose(
                        elbowL = p(0.40f, 0.40f), handL = p(0.36f, 0.48f),
                        elbowR = p(0.52f, 0.40f), handR = p(0.60f, 0.37f),
                        kneeL = p(0.60f, 0.58f), ankleL = p(0.59f, 0.72f), footL = p(0.64f, 0.73f),
                        kneeR = p(0.48f, 0.68f), ankleR = p(0.47f, 0.83f), footR = p(0.54f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.25f, "Soft landing", "Set foot down quietly and stand tall.", BreathPhase.STEADY,
                    standingSidePose(
                        elbowL = p(0.47f, 0.43f), handL = p(0.51f, 0.50f),
                        elbowR = p(0.47f, 0.43f), handR = p(0.51f, 0.50f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Right knee lift", "Lift right knee comfortably and swing left arm forward.", BreathPhase.STEADY,
                    standingSidePose(
                        elbowL = p(0.52f, 0.40f), handL = p(0.60f, 0.37f),
                        elbowR = p(0.40f, 0.40f), handR = p(0.36f, 0.48f),
                        kneeR = p(0.60f, 0.58f), ankleR = p(0.59f, 0.72f), footR = p(0.64f, 0.73f),
                        kneeL = p(0.48f, 0.68f), ankleL = p(0.47f, 0.83f), footL = p(0.54f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.75f, "Easy transition", "Keep shoulders relaxed and breathing conversational.", BreathPhase.STEADY,
                    standingSidePose(
                        elbowL = p(0.47f, 0.43f), handL = p(0.51f, 0.50f),
                        elbowR = p(0.47f, 0.43f), handR = p(0.51f, 0.50f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep your chest tall and gaze forward.",
                "Land softly through the whole foot.",
                "Match height and pace to your comfort.",
            ),
            accessibilityDescription = "Animated coach demonstrating a gentle warm-up march in place, alternating soft knee lifts with relaxed opposite arm swings.",
        ),

        CoachRoutine(
            exerciseId = "warmup-rolls",
            title = "Seated shoulder rolls",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.0f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Relaxed start", "Sit upright with hands resting on your thighs.", BreathPhase.INHALE,
                    seatedSidePose(shoulderYOffset = 0.0f),
                ),
                CoachKeyframe(
                    0.3f, "Lift gently", "Draw shoulders softly upward toward your ears.", BreathPhase.INHALE,
                    seatedSidePose(shoulderYOffset = -0.045f, elbowL = p(0.45f, 0.45f), elbowR = p(0.44f, 0.46f)),
                ),
                CoachKeyframe(
                    0.65f, "Roll back", "Open across the chest and sweep shoulders back.", BreathPhase.EXHALE,
                    seatedSidePose(trunkLeanX = 0.015f, shoulderYOffset = -0.015f, elbowL = p(0.41f, 0.48f), elbowR = p(0.40f, 0.49f), chestExpansion = 0.018f),
                ),
                CoachKeyframe(
                    0.9f, "Settle down", "Exhale and let shoulders melt away from your ears.", BreathPhase.EXHALE,
                    seatedSidePose(shoulderYOffset = 0.018f),
                ),
            ),
            formChecklist = listOf(
                "Keep your neck long and jaw relaxed.",
                "Move in smooth, pain-free circles.",
                "Let hands rest easily on your lap.",
            ),
            accessibilityDescription = "Animated coach seated on a chair performing slow, gentle shoulder rolls up, back, and down.",
        ),

        // --- Lower body strength ---
        chairStandRoutine("chair-stand", "Chair stand", CoachEquipment.NONE,
            "Animated coach standing up smoothly from a firm chair and lowering back with control."),

        chairStandRoutine("dumbbell-stand", "Dumbbell chair stand", CoachEquipment.DUMBBELL_PAIR,
            "Animated coach holding dumbbells at each side while rising smoothly from a firm chair and lowering with control."),

        chairStandRoutine("goblet-stand", "Kettlebell chair stand", CoachEquipment.KETTLEBELL,
            "Animated coach holding a kettlebell close to the chest while standing up from a firm chair and sitting back slowly."),

        CoachRoutine(
            exerciseId = "glute-bridge",
            title = "Floor glute bridge",
            view = CoachView.SIDE,
            prop = CoachProp.MAT,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.2f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Starting position", "Lie on your back with knees bent and feet flat.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.20f, 0.77f), neck = p(0.26f, 0.79f),
                        shoulderL = p(0.30f, 0.80f), shoulderR = p(0.30f, 0.81f),
                        elbowL = p(0.40f, 0.83f), elbowR = p(0.40f, 0.84f),
                        handL = p(0.51f, 0.84f), handR = p(0.51f, 0.85f),
                        pelvis = p(0.48f, 0.81f),
                        kneeL = p(0.62f, 0.61f), kneeR = p(0.61f, 0.62f),
                        ankleL = p(0.70f, 0.83f), ankleR = p(0.69f, 0.83f),
                        footL = p(0.76f, 0.84f), footR = p(0.75f, 0.84f),
                    ),
                ),
                CoachKeyframe(
                    0.45f, "Lift hips", "Exhale, press through your heels, and lift hips gently.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.20f, 0.77f), neck = p(0.26f, 0.79f),
                        shoulderL = p(0.30f, 0.80f), shoulderR = p(0.30f, 0.81f),
                        elbowL = p(0.40f, 0.83f), elbowR = p(0.40f, 0.84f),
                        handL = p(0.51f, 0.84f), handR = p(0.51f, 0.85f),
                        pelvis = p(0.49f, 0.66f),
                        kneeL = p(0.63f, 0.56f), kneeR = p(0.62f, 0.57f),
                        ankleL = p(0.70f, 0.83f), ankleR = p(0.69f, 0.83f),
                        footL = p(0.76f, 0.84f), footR = p(0.75f, 0.84f),
                    ),
                ),
                CoachKeyframe(
                    0.65f, "Hold steadily", "Form a smooth line from shoulders to knees without arching.", BreathPhase.STEADY,
                    CoachPose(
                        head = p(0.20f, 0.77f), neck = p(0.26f, 0.79f),
                        shoulderL = p(0.30f, 0.80f), shoulderR = p(0.30f, 0.81f),
                        elbowL = p(0.40f, 0.83f), elbowR = p(0.40f, 0.84f),
                        handL = p(0.51f, 0.84f), handR = p(0.51f, 0.85f),
                        pelvis = p(0.49f, 0.66f),
                        kneeL = p(0.63f, 0.56f), kneeR = p(0.62f, 0.57f),
                        ankleL = p(0.70f, 0.83f), ankleR = p(0.69f, 0.83f),
                        footL = p(0.76f, 0.84f), footR = p(0.75f, 0.84f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Lower slowly", "Inhale and lower your hips softly back to the mat.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.20f, 0.77f), neck = p(0.26f, 0.79f),
                        shoulderL = p(0.30f, 0.80f), shoulderR = p(0.30f, 0.81f),
                        elbowL = p(0.40f, 0.83f), elbowR = p(0.40f, 0.84f),
                        handL = p(0.51f, 0.84f), handR = p(0.51f, 0.85f),
                        pelvis = p(0.48f, 0.81f),
                        kneeL = p(0.62f, 0.61f), kneeR = p(0.61f, 0.62f),
                        ankleL = p(0.70f, 0.83f), ankleR = p(0.69f, 0.83f),
                        footL = p(0.76f, 0.84f), footR = p(0.75f, 0.84f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep your ribs soft. Avoid over-arching your lower back.",
                "Press gently through both heels and big toes.",
                "Exhale on the lift; lower smoothly for 3 seconds.",
            ),
            accessibilityDescription = "Animated coach lying on a mat performing a floor glute bridge, lifting hips to a straight shoulder-to-knee line and lowering slowly.",
        ),

        CoachRoutine(
            exerciseId = "seated-knee",
            title = "Seated knee extension",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.4f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Seated tall", "Sit upright holding the chair edges lightly.", BreathPhase.INHALE,
                    seatedSidePose(handL = p(0.46f, 0.61f), handR = p(0.45f, 0.62f)),
                ),
                CoachKeyframe(
                    0.28f, "Extend left leg", "Exhale and straighten one knee through a comfortable range.", BreathPhase.EXHALE,
                    seatedSidePose(
                        handL = p(0.46f, 0.61f), handR = p(0.45f, 0.62f),
                        kneeL = p(0.60f, 0.60f), ankleL = p(0.79f, 0.61f), footL = p(0.81f, 0.56f),
                    ),
                ),
                CoachKeyframe(
                    0.52f, "Lower gently", "Inhale and return the foot softly toward the floor.", BreathPhase.INHALE,
                    seatedSidePose(handL = p(0.46f, 0.61f), handR = p(0.45f, 0.62f)),
                ),
                CoachKeyframe(
                    0.78f, "Extend right leg", "Switch sides with smooth control and upright posture.", BreathPhase.EXHALE,
                    seatedSidePose(
                        handL = p(0.46f, 0.61f), handR = p(0.45f, 0.62f),
                        kneeR = p(0.60f, 0.60f), ankleR = p(0.79f, 0.61f), footR = p(0.81f, 0.56f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep your back upright against the chair.",
                "Pause briefly at the top without locking harshly.",
                "Stop below any knee pinching or discomfort.",
            ),
            accessibilityDescription = "Animated coach seated on a firm chair, slowly extending one leg straight out, lowering it, then switching to the other leg.",
        ),

        CoachRoutine(
            exerciseId = "seated-heel",
            title = "Seated heel raise",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 3.2f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Feet flat", "Sit upright with feet flat under your knees.", BreathPhase.INHALE,
                    seatedSidePose(),
                ),
                CoachKeyframe(
                    0.45f, "Lift both heels", "Exhale and lift your heels smoothly onto the balls of your feet.", BreathPhase.EXHALE,
                    seatedSidePose(
                        kneeL = p(0.58f, 0.59f), kneeR = p(0.56f, 0.59f),
                        ankleL = p(0.59f, 0.77f), ankleR = p(0.57f, 0.77f),
                        footL = p(0.65f, 0.85f), footR = p(0.63f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Lower slowly", "Inhale and lower heels gently to the floor.", BreathPhase.INHALE,
                    seatedSidePose(),
                ),
            ),
            formChecklist = listOf(
                "Keep weight steady over your hips.",
                "Rise through the balls of both feet.",
                "Lower slowly with full control.",
            ),
            accessibilityDescription = "Animated coach seated on a chair lifting both heels off the floor and lowering slowly.",
        ),

        // --- Push strength ---
        CoachRoutine(
            exerciseId = "wall-press",
            title = "Wall push-up",
            view = CoachView.SIDE,
            prop = CoachProp.WALL,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 3.8f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Arms extended", "Hands on the wall at chest height; body in a gentle line.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.56f, 0.27f), neck = p(0.54f, 0.34f),
                        shoulderL = p(0.54f, 0.39f), shoulderR = p(0.53f, 0.40f),
                        elbowL = p(0.66f, 0.40f), elbowR = p(0.65f, 0.41f),
                        handL = p(0.76f, 0.39f), handR = p(0.76f, 0.40f),
                        pelvis = p(0.47f, 0.56f),
                        kneeL = p(0.41f, 0.70f), kneeR = p(0.40f, 0.71f),
                        ankleL = p(0.35f, 0.845f), ankleR = p(0.34f, 0.845f),
                        footL = p(0.415f, 0.85f), footR = p(0.405f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.48f, "Lower toward wall", "Bend elbows slightly down and bring chest closer gently.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.64f, 0.29f), neck = p(0.62f, 0.36f),
                        shoulderL = p(0.61f, 0.41f), shoulderR = p(0.60f, 0.42f),
                        elbowL = p(0.67f, 0.48f), elbowR = p(0.66f, 0.49f),
                        handL = p(0.76f, 0.39f), handR = p(0.76f, 0.40f),
                        pelvis = p(0.51f, 0.57f),
                        kneeL = p(0.43f, 0.70f), kneeR = p(0.42f, 0.71f),
                        ankleL = p(0.35f, 0.845f), ankleR = p(0.34f, 0.845f),
                        footL = p(0.415f, 0.85f), footR = p(0.405f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Press away", "Exhale and gently push back to starting alignment.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.56f, 0.27f), neck = p(0.54f, 0.34f),
                        shoulderL = p(0.54f, 0.39f), shoulderR = p(0.53f, 0.40f),
                        elbowL = p(0.66f, 0.40f), elbowR = p(0.65f, 0.41f),
                        handL = p(0.76f, 0.39f), handR = p(0.76f, 0.40f),
                        pelvis = p(0.47f, 0.56f),
                        kneeL = p(0.41f, 0.70f), kneeR = p(0.40f, 0.71f),
                        ankleL = p(0.35f, 0.845f), ankleR = p(0.34f, 0.845f),
                        footL = p(0.415f, 0.85f), footR = p(0.405f, 0.85f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep shoulders relaxed away from your ears.",
                "Maintain a straight line from ears to ankles.",
                "Step closer to the wall for an easier angle.",
            ),
            accessibilityDescription = "Animated coach facing a wall performing a wall push-up, bending elbows to lean toward the wall and exhaling to press back.",
        ),

        counterPushupRoutine(),

        benchPressRoutine(barbell = false),

        CoachRoutine(
            exerciseId = "dumbbell-floor",
            title = "Dumbbell floor press",
            view = CoachView.SIDE,
            prop = CoachProp.MAT,
            equipment = CoachEquipment.DUMBBELL_SINGLE,
            cycleSeconds = 4.2f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Upper arm on floor", "Lie with knees bent; rest upper arm gently on the mat.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.20f, 0.77f), neck = p(0.26f, 0.79f),
                        shoulderL = p(0.30f, 0.80f), shoulderR = p(0.30f, 0.81f),
                        elbowL = p(0.33f, 0.82f), elbowR = p(0.41f, 0.83f),
                        handL = p(0.34f, 0.69f), handR = p(0.48f, 0.83f),
                        pelvis = p(0.49f, 0.81f),
                        kneeL = p(0.62f, 0.61f), kneeR = p(0.61f, 0.62f),
                        ankleL = p(0.70f, 0.83f), ankleR = p(0.69f, 0.83f),
                        footL = p(0.76f, 0.84f), footR = p(0.75f, 0.84f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Press straight up", "Exhale and press the dumbbell steadily above your shoulder.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.20f, 0.77f), neck = p(0.26f, 0.79f),
                        shoulderL = p(0.30f, 0.80f), shoulderR = p(0.30f, 0.81f),
                        elbowL = p(0.32f, 0.66f), elbowR = p(0.41f, 0.83f),
                        handL = p(0.32f, 0.51f), handR = p(0.48f, 0.83f),
                        pelvis = p(0.49f, 0.81f),
                        kneeL = p(0.62f, 0.61f), kneeR = p(0.61f, 0.62f),
                        ankleL = p(0.70f, 0.83f), ankleR = p(0.69f, 0.83f),
                        footL = p(0.76f, 0.84f), footR = p(0.75f, 0.84f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Gentle touch", "Lower softly until the back of your arm meets the mat.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.20f, 0.77f), neck = p(0.26f, 0.79f),
                        shoulderL = p(0.30f, 0.80f), shoulderR = p(0.30f, 0.81f),
                        elbowL = p(0.33f, 0.82f), elbowR = p(0.41f, 0.83f),
                        handL = p(0.34f, 0.69f), handR = p(0.48f, 0.83f),
                        pelvis = p(0.49f, 0.81f),
                        kneeL = p(0.62f, 0.61f), kneeR = p(0.61f, 0.62f),
                        ankleL = p(0.70f, 0.83f), ankleR = p(0.69f, 0.83f),
                        footL = p(0.76f, 0.84f), footR = p(0.75f, 0.84f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep your free hand resting calmly on the floor.",
                "Pause lightly when your upper arm touches down.",
                "Repeat the same target on the other side.",
            ),
            accessibilityDescription = "Animated coach lying on a mat with knees bent pressing one dumbbell upward and lowering gently to the floor.",
        ),

        // --- Pull strength ---
        CoachRoutine(
            exerciseId = "band-pull",
            title = "Band pull-apart",
            view = CoachView.FRONT,
            prop = CoachProp.NONE,
            equipment = CoachEquipment.RESISTANCE_BAND,
            cycleSeconds = 3.8f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Hands together", "Hold the band below shoulder height with soft elbows.", BreathPhase.INHALE,
                    standingFrontPose(
                        elbowL = p(0.42f, 0.36f), elbowR = p(0.58f, 0.36f),
                        handL = p(0.44f, 0.35f), handR = p(0.56f, 0.35f),
                    ),
                ),
                CoachKeyframe(
                    0.48f, "Pull band wide", "Exhale and separate hands smoothly, squeezing shoulder blades.", BreathPhase.EXHALE,
                    standingFrontPose(
                        elbowL = p(0.31f, 0.34f), elbowR = p(0.69f, 0.34f),
                        handL = p(0.22f, 0.34f), handR = p(0.78f, 0.34f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Controlled return", "Inhale and ease the tension back slowly.", BreathPhase.INHALE,
                    standingFrontPose(
                        elbowL = p(0.42f, 0.36f), elbowR = p(0.58f, 0.36f),
                        handL = p(0.44f, 0.35f), handR = p(0.56f, 0.35f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Inspect the band for tears before every session.",
                "Keep shoulders relaxed down away from ears.",
                "Release the band tension slowly. Avoid snapping back.",
            ),
            accessibilityDescription = "Animated coach standing facing forward holding a resistance band, pulling both hands wide apart at chest height and returning slowly.",
        ),

        CoachRoutine(
            exerciseId = "band-row",
            title = "Seated band row",
            view = CoachView.SIDE,
            prop = CoachProp.MAT,
            equipment = CoachEquipment.RESISTANCE_BAND,
            cycleSeconds = 4.0f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Tall start", "Sit upright with band looped securely around your feet.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.29f, 0.38f), neck = p(0.29f, 0.45f),
                        shoulderL = p(0.30f, 0.49f), shoulderR = p(0.29f, 0.50f),
                        elbowL = p(0.42f, 0.59f), elbowR = p(0.41f, 0.60f),
                        handL = p(0.54f, 0.66f), handR = p(0.53f, 0.67f),
                        pelvis = p(0.31f, 0.77f),
                        kneeL = p(0.51f, 0.74f), kneeR = p(0.50f, 0.75f),
                        ankleL = p(0.71f, 0.80f), ankleR = p(0.70f, 0.81f),
                        footL = p(0.73f, 0.71f), footR = p(0.72f, 0.72f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Draw elbows back", "Exhale and pull elbows smoothly past your ribs.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.29f, 0.38f), neck = p(0.29f, 0.45f),
                        shoulderL = p(0.30f, 0.49f), shoulderR = p(0.29f, 0.50f),
                        elbowL = p(0.22f, 0.61f), elbowR = p(0.21f, 0.62f),
                        handL = p(0.34f, 0.66f), handR = p(0.33f, 0.67f),
                        pelvis = p(0.31f, 0.77f),
                        kneeL = p(0.51f, 0.74f), kneeR = p(0.50f, 0.75f),
                        ankleL = p(0.71f, 0.80f), ankleR = p(0.70f, 0.81f),
                        footL = p(0.73f, 0.71f), footR = p(0.72f, 0.72f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Return steadily", "Inhale and straighten your arms with control.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.29f, 0.38f), neck = p(0.29f, 0.45f),
                        shoulderL = p(0.30f, 0.49f), shoulderR = p(0.29f, 0.50f),
                        elbowL = p(0.42f, 0.59f), elbowR = p(0.41f, 0.60f),
                        handL = p(0.54f, 0.66f), handR = p(0.53f, 0.67f),
                        pelvis = p(0.31f, 0.77f),
                        kneeL = p(0.51f, 0.74f), kneeR = p(0.50f, 0.75f),
                        ankleL = p(0.71f, 0.80f), ankleR = p(0.70f, 0.81f),
                        footL = p(0.73f, 0.71f), footR = p(0.72f, 0.72f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep the band flat across the middle of both feet.",
                "Sit tall without leaning back during the pull.",
                "Keep wrists straight and elbows close to your sides.",
            ),
            accessibilityDescription = "Animated coach seated on a mat rowing a resistance band looped around the feet by pulling elbows back along the ribs.",
        ),

        CoachRoutine(
            exerciseId = "dumbbell-row",
            title = "Bench-supported dumbbell row",
            view = CoachView.SIDE,
            prop = CoachProp.BENCH,
            equipment = CoachEquipment.DUMBBELL_SINGLE,
            cycleSeconds = 4.0f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Supported reach", "Free hand resting on the bench; back stays long and still.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.65f, 0.39f), neck = p(0.59f, 0.42f),
                        shoulderL = p(0.55f, 0.44f), shoulderR = p(0.54f, 0.45f),
                        elbowL = p(0.53f, 0.58f), elbowR = p(0.60f, 0.54f),
                        handL = p(0.52f, 0.72f), handR = p(0.62f, 0.62f),
                        pelvis = p(0.35f, 0.46f),
                        kneeL = p(0.36f, 0.66f), kneeR = p(0.39f, 0.62f),
                        ankleL = p(0.34f, 0.83f), ankleR = p(0.28f, 0.63f),
                        footL = p(0.41f, 0.85f), footR = p(0.25f, 0.65f),
                    ),
                ),
                CoachKeyframe(
                    0.48f, "Pull elbow to side", "Exhale and draw your elbow smoothly toward your hip.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.65f, 0.39f), neck = p(0.59f, 0.42f),
                        shoulderL = p(0.55f, 0.44f), shoulderR = p(0.54f, 0.45f),
                        elbowL = p(0.45f, 0.40f), elbowR = p(0.60f, 0.54f),
                        handL = p(0.48f, 0.52f), handR = p(0.62f, 0.62f),
                        pelvis = p(0.35f, 0.46f),
                        kneeL = p(0.36f, 0.66f), kneeR = p(0.39f, 0.62f),
                        ankleL = p(0.34f, 0.83f), ankleR = p(0.28f, 0.63f),
                        footL = p(0.41f, 0.85f), footR = p(0.25f, 0.65f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Lower smoothly", "Inhale and lower the weight cleanly below your shoulder.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.65f, 0.39f), neck = p(0.59f, 0.42f),
                        shoulderL = p(0.55f, 0.44f), shoulderR = p(0.54f, 0.45f),
                        elbowL = p(0.53f, 0.58f), elbowR = p(0.60f, 0.54f),
                        handL = p(0.52f, 0.72f), handR = p(0.62f, 0.62f),
                        pelvis = p(0.35f, 0.46f),
                        kneeL = p(0.36f, 0.66f), kneeR = p(0.39f, 0.62f),
                        ankleL = p(0.34f, 0.83f), ankleR = p(0.28f, 0.63f),
                        footL = p(0.41f, 0.85f), footR = p(0.25f, 0.65f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Avoid twisting your trunk as you pull.",
                "Let the shoulder blade glide smoothly toward your spine.",
                "Repeat the same target on the other side.",
            ),
            accessibilityDescription = "Animated coach supporting one knee and hand on a bench while rowing a dumbbell up toward the hip.",
        ),

        CoachRoutine(
            exerciseId = "barbell-curl",
            title = "Standing barbell curl",
            view = CoachView.SIDE,
            prop = CoachProp.NONE,
            equipment = CoachEquipment.BARBELL,
            cycleSeconds = 4.0f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Arms long", "Stand tall holding the bar gently in front of thighs.", BreathPhase.INHALE,
                    standingSidePose(
                        elbowL = p(0.48f, 0.42f), elbowR = p(0.47f, 0.43f),
                        handL = p(0.51f, 0.55f), handR = p(0.50f, 0.56f),
                    ),
                ),
                CoachKeyframe(
                    0.48f, "Curl upward", "Exhale and curl smoothly without swinging your torso.", BreathPhase.EXHALE,
                    standingSidePose(
                        elbowL = p(0.49f, 0.43f), elbowR = p(0.48f, 0.44f),
                        handL = p(0.55f, 0.31f), handR = p(0.54f, 0.32f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Lower with control", "Inhale and lower the bar smoothly back to start.", BreathPhase.INHALE,
                    standingSidePose(
                        elbowL = p(0.48f, 0.42f), elbowR = p(0.47f, 0.43f),
                        handL = p(0.51f, 0.55f), handR = p(0.50f, 0.56f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep elbows close beside your ribs.",
                "Avoid leaning back to swing the bar up.",
                "Keep knees soft and breath steady.",
            ),
            accessibilityDescription = "Animated coach standing tall performing a controlled barbell curl.",
        ),

        CoachRoutine(
            exerciseId = "scapular-set",
            title = "Seated shoulder-blade squeeze",
            view = CoachView.FRONT,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 3.8f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Relaxed neutral", "Sit upright with arms resting comfortably by your sides.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.25f), neck = p(0.50f, 0.32f),
                        shoulderL = p(0.41f, 0.37f), shoulderR = p(0.59f, 0.37f),
                        elbowL = p(0.39f, 0.51f), elbowR = p(0.61f, 0.51f),
                        handL = p(0.42f, 0.62f), handR = p(0.58f, 0.62f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.48f, "Gently open chest", "Exhale and draw shoulder blades softly back and together.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.50f, 0.24f), neck = p(0.50f, 0.31f),
                        shoulderL = p(0.445f, 0.365f), shoulderR = p(0.555f, 0.365f),
                        elbowL = p(0.35f, 0.49f), elbowR = p(0.65f, 0.49f),
                        handL = p(0.38f, 0.61f), handR = p(0.62f, 0.61f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                        chestExpansion = 0.030f,
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Soft release", "Inhale and let the shoulders soften gently.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.25f), neck = p(0.50f, 0.32f),
                        shoulderL = p(0.41f, 0.37f), shoulderR = p(0.59f, 0.37f),
                        elbowL = p(0.39f, 0.51f), elbowR = p(0.61f, 0.51f),
                        handL = p(0.42f, 0.62f), handR = p(0.58f, 0.62f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Avoid shrugging your shoulders toward your ears.",
                "Keep your chin tucked softly and neck easy.",
                "Use a gentle 2-second hold at the open position.",
            ),
            accessibilityDescription = "Animated coach seated facing forward, drawing shoulder blades gently back to open the chest and relaxing.",
        ),

        // --- Balance ---
        CoachRoutine(
            exerciseId = "tandem",
            title = "Supported staggered stance",
            view = CoachView.SIDE,
            prop = CoachProp.COUNTER,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 5.0f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Find support", "Rest one hand lightly on the counter; stagger your feet.", BreathPhase.STEADY,
                    standingSidePose(
                        pelvisX = 0.45f,
                        elbowL = p(0.55f, 0.44f), handL = p(0.69f, 0.54f),
                        elbowR = p(0.42f, 0.43f), handR = p(0.40f, 0.53f),
                        kneeL = p(0.52f, 0.68f), ankleL = p(0.53f, 0.83f), footL = p(0.60f, 0.85f),
                        kneeR = p(0.41f, 0.68f), ankleR = p(0.39f, 0.83f), footR = p(0.46f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Steady balance", "Keep eyes open on a fixed spot and breathe calmly.", BreathPhase.STEADY,
                    standingSidePose(
                        pelvisX = 0.47f, trunkLeanX = 0.015f,
                        elbowL = p(0.57f, 0.43f), handL = p(0.69f, 0.54f),
                        elbowR = p(0.44f, 0.41f), handR = p(0.39f, 0.51f),
                        kneeL = p(0.53f, 0.68f), ankleL = p(0.54f, 0.83f), footL = p(0.61f, 0.85f),
                        kneeR = p(0.41f, 0.68f), ankleR = p(0.39f, 0.83f), footR = p(0.46f, 0.85f),
                        chestExpansion = 0.012f,
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Soft reset", "Relax down and switch which foot sits forward next set.", BreathPhase.STEADY,
                    standingSidePose(
                        pelvisX = 0.45f,
                        elbowL = p(0.55f, 0.44f), handL = p(0.69f, 0.54f),
                        elbowR = p(0.42f, 0.43f), handR = p(0.40f, 0.53f),
                        kneeL = p(0.52f, 0.68f), ankleL = p(0.53f, 0.83f), footL = p(0.60f, 0.85f),
                        kneeR = p(0.41f, 0.68f), ankleR = p(0.39f, 0.83f), footR = p(0.46f, 0.85f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep a hand resting near the counter at all times.",
                "Widen your feet slightly if balance feels wobbly.",
                "Switch which foot leads for the next set.",
            ),
            accessibilityDescription = "Animated coach standing beside a counter with one hand supported and feet in a staggered stance holding steady balance.",
        ),

        CoachRoutine(
            exerciseId = "seated-balance",
            title = "Seated weight shift",
            view = CoachView.FRONT,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.6f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Center tall", "Sit upright with both feet supported.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.25f), neck = p(0.50f, 0.32f),
                        shoulderL = p(0.42f, 0.37f), shoulderR = p(0.58f, 0.37f),
                        elbowL = p(0.40f, 0.50f), elbowR = p(0.60f, 0.50f),
                        handL = p(0.43f, 0.61f), handR = p(0.57f, 0.61f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.25f, "Shift right", "Ease weight gently onto your right side with a tall spine.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.55f, 0.25f), neck = p(0.54f, 0.32f),
                        shoulderL = p(0.46f, 0.37f), shoulderR = p(0.62f, 0.37f),
                        elbowL = p(0.44f, 0.50f), elbowR = p(0.64f, 0.50f),
                        handL = p(0.45f, 0.61f), handR = p(0.59f, 0.61f),
                        pelvis = p(0.52f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Return center", "Come calmly back through the middle.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.25f), neck = p(0.50f, 0.32f),
                        shoulderL = p(0.42f, 0.37f), shoulderR = p(0.58f, 0.37f),
                        elbowL = p(0.40f, 0.50f), elbowR = p(0.60f, 0.50f),
                        handL = p(0.43f, 0.61f), handR = p(0.57f, 0.61f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.75f, "Shift left", "Ease weight gently onto your left side while breathing easily.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.45f, 0.25f), neck = p(0.46f, 0.32f),
                        shoulderL = p(0.38f, 0.37f), shoulderR = p(0.54f, 0.37f),
                        elbowL = p(0.36f, 0.50f), elbowR = p(0.56f, 0.50f),
                        handL = p(0.41f, 0.61f), handR = p(0.55f, 0.61f),
                        pelvis = p(0.48f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep both feet grounded on the floor.",
                "Use small, smooth side-to-side shifts.",
                "Keep your chest lifted rather than slumping.",
            ),
            accessibilityDescription = "Animated coach seated facing forward shifting torso weight gently right, back to center, then left.",
        ),

        // --- Mobility & Cool-down ---
        CoachRoutine(
            exerciseId = "ankle-mobility",
            title = "Seated ankle pumps",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 3.0f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Flex toes up", "Pull toes gently toward your shin.", BreathPhase.INHALE,
                    seatedSidePose(
                        kneeL = p(0.60f, 0.62f), ankleL = p(0.75f, 0.74f), footL = p(0.77f, 0.67f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Point gently", "Slowly point toes forward through an easy range.", BreathPhase.EXHALE,
                    seatedSidePose(
                        kneeL = p(0.60f, 0.62f), ankleL = p(0.75f, 0.74f), footL = p(0.83f, 0.77f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Move strictly through the ankle. Keep your knee steady.",
                "Keep breathing relaxed and rhythmic.",
                "Complete both feet evenly.",
            ),
            accessibilityDescription = "Animated coach seated on a chair pointing and flexing one foot through rhythmic ankle pumps.",
        ),

        CoachRoutine(
            exerciseId = "hand-mobility",
            title = "Seated hand openings",
            view = CoachView.FRONT,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 3.2f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Soft close", "Rest forearms on lap with fingers softly curled.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.25f), neck = p(0.50f, 0.32f),
                        shoulderL = p(0.42f, 0.37f), shoulderR = p(0.58f, 0.37f),
                        elbowL = p(0.39f, 0.52f), elbowR = p(0.61f, 0.52f),
                        handL = p(0.45f, 0.59f), handR = p(0.55f, 0.59f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Open wide", "Gently spread fingers open and lengthen hands.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.50f, 0.25f), neck = p(0.50f, 0.32f),
                        shoulderL = p(0.42f, 0.37f), shoulderR = p(0.58f, 0.37f),
                        elbowL = p(0.39f, 0.52f), elbowR = p(0.61f, 0.52f),
                        handL = p(0.42f, 0.51f), handR = p(0.58f, 0.51f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                        chestExpansion = 0.008f,
                    ),
                ),
            ),
            formChecklist = listOf(
                "Avoid gripping hard. Keep the motion comfortable.",
                "Let shoulders stay relaxed away from your ears.",
                "Pause briefly with fingers gently open.",
            ),
            accessibilityDescription = "Animated coach seated with forearms resting, gently opening and softening both hands.",
        ),

        CoachRoutine(
            exerciseId = "cooldown-stretch",
            title = "Gentle calf & chest stretch",
            view = CoachView.SIDE,
            prop = CoachProp.WALL,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 5.4f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Step back gently", "Hands light on the wall; step one heel back to the floor.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.56f, 0.27f), neck = p(0.54f, 0.34f),
                        shoulderL = p(0.54f, 0.39f), shoulderR = p(0.53f, 0.40f),
                        elbowL = p(0.65f, 0.39f), elbowR = p(0.64f, 0.40f),
                        handL = p(0.76f, 0.38f), handR = p(0.76f, 0.39f),
                        pelvis = p(0.52f, 0.56f),
                        kneeL = p(0.61f, 0.69f), ankleL = p(0.60f, 0.83f), footL = p(0.67f, 0.85f),
                        kneeR = p(0.41f, 0.69f), ankleR = p(0.32f, 0.83f), footR = p(0.39f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.48f, "Open chest & hold", "Ease front knee softly forward and breathe deeply.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.61f, 0.28f), neck = p(0.59f, 0.35f),
                        shoulderL = p(0.58f, 0.40f), shoulderR = p(0.57f, 0.41f),
                        elbowL = p(0.67f, 0.43f), elbowR = p(0.66f, 0.44f),
                        handL = p(0.76f, 0.38f), handR = p(0.76f, 0.39f),
                        pelvis = p(0.56f, 0.57f),
                        kneeL = p(0.65f, 0.69f), ankleL = p(0.61f, 0.83f), footL = p(0.68f, 0.85f),
                        kneeR = p(0.43f, 0.69f), ankleR = p(0.32f, 0.83f), footR = p(0.39f, 0.85f),
                        chestExpansion = 0.016f,
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Ease out", "Relax back gently, then switch sides halfway.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.56f, 0.27f), neck = p(0.54f, 0.34f),
                        shoulderL = p(0.54f, 0.39f), shoulderR = p(0.53f, 0.40f),
                        elbowL = p(0.65f, 0.39f), elbowR = p(0.64f, 0.40f),
                        handL = p(0.76f, 0.38f), handR = p(0.76f, 0.39f),
                        pelvis = p(0.52f, 0.56f),
                        kneeL = p(0.61f, 0.69f), ankleL = p(0.60f, 0.83f), footL = p(0.67f, 0.85f),
                        kneeR = p(0.41f, 0.69f), ankleR = p(0.32f, 0.83f), footR = p(0.39f, 0.85f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep the back heel lightly grounded with a soft stretch.",
                "Never bounce. Hold calmly and breathe.",
                "Switch legs halfway through the timer.",
            ),
            accessibilityDescription = "Animated coach lightly supported at a wall in a staggered stance performing a gentle calf and chest stretch.",
        ),

        CoachRoutine(
            exerciseId = "breath",
            title = "Easy seated breathing",
            view = CoachView.FRONT,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 6.0f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Rest & soften", "Sit supported with hands resting gently on your lap.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.25f), neck = p(0.50f, 0.32f),
                        shoulderL = p(0.42f, 0.38f), shoulderR = p(0.58f, 0.38f),
                        elbowL = p(0.40f, 0.51f), elbowR = p(0.60f, 0.51f),
                        handL = p(0.44f, 0.61f), handR = p(0.56f, 0.61f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                        chestExpansion = 0.0f,
                    ),
                ),
                CoachKeyframe(
                    0.45f, "Slow inhale", "Let ribs and belly expand smoothly without lifting shoulders.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.24f), neck = p(0.50f, 0.31f),
                        shoulderL = p(0.41f, 0.36f), shoulderR = p(0.59f, 0.36f),
                        elbowL = p(0.39f, 0.50f), elbowR = p(0.61f, 0.50f),
                        handL = p(0.44f, 0.60f), handR = p(0.56f, 0.60f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                        chestExpansion = 0.055f,
                    ),
                ),
                CoachKeyframe(
                    0.85f, "Long exhale", "Release slowly and let your shoulders soften downward.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.50f, 0.255f), neck = p(0.50f, 0.325f),
                        shoulderL = p(0.42f, 0.39f), shoulderR = p(0.58f, 0.39f),
                        elbowL = p(0.40f, 0.52f), elbowR = p(0.60f, 0.52f),
                        handL = p(0.44f, 0.615f), handR = p(0.56f, 0.615f),
                        pelvis = p(0.50f, 0.61f),
                        kneeL = p(0.43f, 0.63f), kneeR = p(0.57f, 0.63f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                        chestExpansion = 0.0f,
                    ),
                ),
            ),
            formChecklist = listOf(
                "Let your natural rhythm guide the inhale and exhale.",
                "Unclench your jaw and relax your shoulders.",
                "Rest as long as you need after moving.",
            ),
            accessibilityDescription = "Animated coach seated peacefully demonstrating slow restorative breathing with gentle ribcage expansion and shoulder softening.",
        ),

        // --- Cardio / walking ---
        CoachRoutine(
            exerciseId = "bike",
            title = "Easy stationary cycling",
            view = CoachView.SIDE,
            prop = CoachProp.STATIONARY_BIKE,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 2.0f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(0.0f, "Steady pedal", "Keep a comfortable cadence where you can speak easily.", BreathPhase.STEADY, sampleBikePose(0f)),
                CoachKeyframe(0.5f, "Smooth push", "Press gently through the mid-foot all the way around.", BreathPhase.STEADY, sampleBikePose(180f)),
            ),
            formChecklist = listOf(
                "Adjust seat so knees keep a soft bend at the bottom.",
                "Keep shoulders relaxed and grip light on handles.",
                "Use a conversational, steady effort.",
            ),
            accessibilityDescription = "Animated coach riding a stationary bike with smooth circular pedaling motion.",
        ),

        CoachRoutine(
            exerciseId = "walk",
            title = "Easy walking",
            view = CoachView.SIDE,
            prop = CoachProp.NONE,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 2.4f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Left step forward", "Heel lands softly as right arm swings easily forward.", BreathPhase.STEADY,
                    standingSidePose(
                        pelvisY = 0.51f,
                        elbowL = p(0.41f, 0.41f), handL = p(0.37f, 0.49f),
                        elbowR = p(0.53f, 0.40f), handR = p(0.58f, 0.47f),
                        kneeL = p(0.55f, 0.67f), ankleL = p(0.59f, 0.82f), footL = p(0.65f, 0.81f),
                        kneeR = p(0.42f, 0.67f), ankleR = p(0.36f, 0.82f), footR = p(0.42f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.25f, "Mid-stride", "Glide tall through center with relaxed shoulders.", BreathPhase.STEADY,
                    standingSidePose(
                        pelvisY = 0.49f,
                        elbowL = p(0.47f, 0.42f), handL = p(0.49f, 0.52f),
                        elbowR = p(0.47f, 0.42f), handR = p(0.49f, 0.52f),
                        kneeL = p(0.49f, 0.67f), ankleL = p(0.48f, 0.83f), footL = p(0.55f, 0.85f),
                        kneeR = p(0.50f, 0.65f), ankleR = p(0.45f, 0.80f), footR = p(0.50f, 0.83f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Right step forward", "Roll heel-to-toe comfortably with left arm forward.", BreathPhase.STEADY,
                    standingSidePose(
                        pelvisY = 0.51f,
                        elbowL = p(0.53f, 0.40f), handL = p(0.58f, 0.47f),
                        elbowR = p(0.41f, 0.41f), handR = p(0.37f, 0.49f),
                        kneeR = p(0.55f, 0.67f), ankleR = p(0.59f, 0.82f), footR = p(0.65f, 0.81f),
                        kneeL = p(0.42f, 0.67f), ankleL = p(0.36f, 0.82f), footL = p(0.42f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.75f, "Ease forward", "Maintain a conversational pace you can sustain.", BreathPhase.STEADY,
                    standingSidePose(
                        pelvisY = 0.49f,
                        elbowL = p(0.47f, 0.42f), handL = p(0.49f, 0.52f),
                        elbowR = p(0.47f, 0.42f), handR = p(0.49f, 0.52f),
                        kneeR = p(0.49f, 0.67f), ankleR = p(0.48f, 0.83f), footR = p(0.55f, 0.85f),
                        kneeL = p(0.50f, 0.65f), ankleL = p(0.45f, 0.80f), footL = p(0.50f, 0.83f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Walk on a clear, level path at home or outdoors when preferred.",
                "Keep a gentle pace where you can talk in full sentences.",
                "Slow down smoothly in the final 15 seconds.",
            ),
            accessibilityDescription = "Animated coach demonstrating easy walking with natural heel-to-toe steps and opposite arm swing.",
        ),

        CoachRoutine(
            exerciseId = "seated-march",
            title = "Easy seated marching",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 2.6f,
            cyclic = true,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Left step up", "Lift left foot lightly off the floor with easy arm swing.", BreathPhase.STEADY,
                    seatedSidePose(
                        elbowL = p(0.40f, 0.46f), handL = p(0.36f, 0.53f),
                        elbowR = p(0.49f, 0.46f), handR = p(0.56f, 0.43f),
                        kneeL = p(0.57f, 0.53f), ankleL = p(0.59f, 0.74f), footL = p(0.65f, 0.76f),
                    ),
                ),
                CoachKeyframe(
                    0.25f, "Feet down", "Lower gently with an upright trunk.", BreathPhase.STEADY,
                    seatedSidePose(),
                ),
                CoachKeyframe(
                    0.5f, "Right step up", "Lift right knee gently and switch arms smoothly.", BreathPhase.STEADY,
                    seatedSidePose(
                        elbowL = p(0.49f, 0.46f), handL = p(0.56f, 0.43f),
                        elbowR = p(0.40f, 0.46f), handR = p(0.36f, 0.53f),
                        kneeR = p(0.57f, 0.53f), ankleR = p(0.59f, 0.74f), footR = p(0.65f, 0.76f),
                    ),
                ),
                CoachKeyframe(
                    0.75f, "Steady rhythm", "Keep your breath calm and conversational.", BreathPhase.STEADY,
                    seatedSidePose(),
                ),
            ),
            formChecklist = listOf(
                "Sit on a sturdy, non-sliding chair.",
                "Use small, comfortable alternating steps.",
                "Let shoulders swing loosely without tensing.",
            ),
            accessibilityDescription = "Animated coach seated on a firm chair performing gentle alternating seated marching.",
        ),

        // --- Historical gym definitions (so Activity/history views remain covered) ---
        CoachRoutine(
            exerciseId = "leg-press",
            title = "Seated leg press",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.0f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Knees bent", "Back against pad with feet steady.", BreathPhase.INHALE,
                    seatedSidePose(kneeL = p(0.57f, 0.56f), kneeR = p(0.56f, 0.57f), ankleL = p(0.67f, 0.67f), ankleR = p(0.66f, 0.68f), footL = p(0.69f, 0.60f), footR = p(0.68f, 0.61f)),
                ),
                CoachKeyframe(
                    0.5f, "Press out", "Exhale and straighten gently without locking knees.", BreathPhase.EXHALE,
                    seatedSidePose(kneeL = p(0.63f, 0.62f), kneeR = p(0.62f, 0.63f), ankleL = p(0.79f, 0.64f), ankleR = p(0.78f, 0.65f), footL = p(0.81f, 0.57f), footR = p(0.80f, 0.58f)),
                ),
                CoachKeyframe(
                    1.0f, "Return slowly", "Inhale and bend knees with control.", BreathPhase.INHALE,
                    seatedSidePose(kneeL = p(0.57f, 0.56f), kneeR = p(0.56f, 0.57f), ankleL = p(0.67f, 0.67f), ankleR = p(0.66f, 0.68f), footL = p(0.69f, 0.60f), footR = p(0.68f, 0.61f)),
                ),
            ),
            formChecklist = listOf("Keep your pelvis still against the pad.", "Exhale as you press away.", "Historical movement archived from prior sessions."),
            accessibilityDescription = "Animated coach demonstrating a seated leg press movement.",
        ),

        CoachRoutine(
            exerciseId = "machine-press",
            title = "Machine chest press",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.0f,
            keyframes = listOf(
                CoachKeyframe(0.0f, "Hands near chest", "Back supported against pad.", BreathPhase.INHALE, seatedSidePose(elbowL = p(0.41f, 0.45f), elbowR = p(0.40f, 0.46f), handL = p(0.50f, 0.43f), handR = p(0.49f, 0.44f))),
                CoachKeyframe(0.5f, "Press forward", "Exhale and extend arms smoothly.", BreathPhase.EXHALE, seatedSidePose(elbowL = p(0.54f, 0.43f), elbowR = p(0.53f, 0.44f), handL = p(0.66f, 0.42f), handR = p(0.65f, 0.43f))),
                CoachKeyframe(1.0f, "Return slowly", "Inhale and guide back with control.", BreathPhase.INHALE, seatedSidePose(elbowL = p(0.41f, 0.45f), elbowR = p(0.40f, 0.46f), handL = p(0.50f, 0.43f), handR = p(0.49f, 0.44f))),
            ),
            formChecklist = listOf("Keep shoulders relaxed down.", "Exhale smoothly on the press.", "Historical movement archived from prior sessions."),
            accessibilityDescription = "Animated coach demonstrating a seated machine chest press movement.",
        ),

        CoachRoutine(
            exerciseId = "machine-row",
            title = "Machine seated row",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.0f,
            keyframes = listOf(
                CoachKeyframe(0.0f, "Reach forward", "Sit tall with a steady trunk.", BreathPhase.INHALE, seatedSidePose(elbowL = p(0.54f, 0.44f), elbowR = p(0.53f, 0.45f), handL = p(0.67f, 0.44f), handR = p(0.66f, 0.45f))),
                CoachKeyframe(0.5f, "Draw elbows back", "Exhale and pull elbows past ribs.", BreathPhase.EXHALE, seatedSidePose(elbowL = p(0.36f, 0.47f), elbowR = p(0.35f, 0.48f), handL = p(0.48f, 0.47f), handR = p(0.47f, 0.48f))),
                CoachKeyframe(1.0f, "Release slowly", "Inhale and return smoothly.", BreathPhase.INHALE, seatedSidePose(elbowL = p(0.54f, 0.44f), elbowR = p(0.53f, 0.45f), handL = p(0.67f, 0.44f), handR = p(0.66f, 0.45f))),
            ),
            formChecklist = listOf("Keep your torso tall and steady.", "Lead with your elbows.", "Historical movement archived from prior sessions."),
            accessibilityDescription = "Animated coach demonstrating a seated machine row movement.",
        ),

        // --- 6 additional curated home movements ---
        CoachRoutine(
            exerciseId = "reverse-lunge",
            title = "Supported reverse lunge",
            view = CoachView.SIDE,
            prop = CoachProp.COUNTER,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.6f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Tall start", "Rest fingertips lightly on a sturdy counter.", BreathPhase.INHALE,
                    standingSidePose(pelvisX = 0.46f, pelvisY = 0.49f, elbowL = p(0.56f, 0.49f), handL = p(0.69f, 0.54f), elbowR = p(0.54f, 0.50f), handR = p(0.67f, 0.54f)),
                ),
                CoachKeyframe(
                    0.48f, "Step back & lower", "Inhale, step one foot back and lower within comfort.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.46f, 0.28f), neck = p(0.45f, 0.35f),
                        shoulderL = p(0.45f, 0.40f), shoulderR = p(0.44f, 0.41f),
                        elbowL = p(0.56f, 0.50f), elbowR = p(0.54f, 0.51f),
                        handL = p(0.69f, 0.54f), handR = p(0.67f, 0.54f),
                        pelvis = p(0.44f, 0.60f),
                        kneeL = p(0.56f, 0.62f), kneeR = p(0.32f, 0.77f),
                        ankleL = p(0.56f, 0.83f), ankleR = p(0.22f, 0.82f),
                        footL = p(0.62f, 0.85f), footR = p(0.26f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Press tall", "Exhale and drive through your front heel to stand.", BreathPhase.EXHALE,
                    standingSidePose(pelvisX = 0.46f, pelvisY = 0.49f, elbowL = p(0.56f, 0.49f), handL = p(0.69f, 0.54f), elbowR = p(0.54f, 0.50f), handR = p(0.67f, 0.54f)),
                ),
            ),
            formChecklist = listOf(
                "Keep your front knee stacked comfortably over the foot.",
                "Use light counter support for steady balance.",
                "Step back only as far as feels comfortable.",
            ),
            accessibilityDescription = "Animated coach stepping one foot back into a gentle counter-supported reverse lunge and exhaling back up.",
        ),

        CoachRoutine(
            exerciseId = "dumbbell-rdl",
            title = "Dumbbell hip hinge",
            view = CoachView.SIDE,
            prop = CoachProp.NONE,
            equipment = CoachEquipment.DUMBBELL_PAIR,
            cycleSeconds = 4.6f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Tall posture", "Hold dumbbells beside thighs with a long spine.", BreathPhase.INHALE,
                    standingSidePose(pelvisX = 0.48f, pelvisY = 0.50f, elbowL = p(0.49f, 0.44f), handL = p(0.52f, 0.56f), elbowR = p(0.47f, 0.45f), handR = p(0.50f, 0.57f)),
                ),
                CoachKeyframe(
                    0.5f, "Hinge hips back", "Push hips behind you while keeping weights close to legs.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.64f, 0.34f), neck = p(0.59f, 0.38f),
                        shoulderL = p(0.55f, 0.42f), shoulderR = p(0.54f, 0.43f),
                        elbowL = p(0.55f, 0.54f), elbowR = p(0.54f, 0.55f),
                        handL = p(0.55f, 0.66f), handR = p(0.54f, 0.67f),
                        pelvis = p(0.36f, 0.51f),
                        kneeL = p(0.46f, 0.68f), kneeR = p(0.44f, 0.68f),
                        ankleL = p(0.46f, 0.83f), ankleR = p(0.44f, 0.83f),
                        footL = p(0.53f, 0.85f), footR = p(0.51f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Return upright", "Exhale, squeeze glutes gently, and stand tall.", BreathPhase.EXHALE,
                    standingSidePose(pelvisX = 0.48f, pelvisY = 0.50f, elbowL = p(0.49f, 0.44f), handL = p(0.52f, 0.56f), elbowR = p(0.47f, 0.45f), handR = p(0.50f, 0.57f)),
                ),
            ),
            formChecklist = listOf(
                "Keep your back flat and neck aligned with your spine.",
                "Let the knees stay softly bent as hips move back.",
                "Avoid rounding forward or straining your lower back.",
            ),
            accessibilityDescription = "Animated coach standing with dumbbells performing a controlled hip hinge while maintaining a flat back.",
        ),

        CoachRoutine(
            exerciseId = "overhead-press",
            title = "Seated dumbbell shoulder press",
            view = CoachView.FRONT,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.DUMBBELL_SINGLE,
            cycleSeconds = 4.2f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Rack at shoulder", "Sit tall with one dumbbell resting at shoulder height.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.22f), neck = p(0.50f, 0.29f),
                        shoulderL = p(0.42f, 0.34f), shoulderR = p(0.58f, 0.34f),
                        elbowL = p(0.32f, 0.40f), elbowR = p(0.62f, 0.48f),
                        handL = p(0.33f, 0.29f), handR = p(0.60f, 0.58f),
                        pelvis = p(0.50f, 0.58f),
                        kneeL = p(0.42f, 0.64f), kneeR = p(0.58f, 0.64f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Press overhead", "Exhale and press straight upward without arching ribs.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.50f, 0.22f), neck = p(0.50f, 0.29f),
                        shoulderL = p(0.42f, 0.34f), shoulderR = p(0.58f, 0.34f),
                        elbowL = p(0.39f, 0.22f), elbowR = p(0.62f, 0.48f),
                        handL = p(0.41f, 0.11f), handR = p(0.60f, 0.58f),
                        pelvis = p(0.50f, 0.58f),
                        kneeL = p(0.42f, 0.64f), kneeR = p(0.58f, 0.64f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Lower smoothly", "Inhale and return gently to shoulder height.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.50f, 0.22f), neck = p(0.50f, 0.29f),
                        shoulderL = p(0.42f, 0.34f), shoulderR = p(0.58f, 0.34f),
                        elbowL = p(0.32f, 0.40f), elbowR = p(0.62f, 0.48f),
                        handL = p(0.33f, 0.29f), handR = p(0.60f, 0.58f),
                        pelvis = p(0.50f, 0.58f),
                        kneeL = p(0.42f, 0.64f), kneeR = p(0.58f, 0.64f),
                        ankleL = p(0.42f, 0.83f), ankleR = p(0.58f, 0.83f),
                        footL = p(0.40f, 0.85f), footR = p(0.60f, 0.85f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep ribs stacked softly over your pelvis.",
                "Stop at a pain-free overhead height.",
                "Switch sides for the same target reps.",
            ),
            accessibilityDescription = "Animated coach seated on a firm chair pressing a single dumbbell overhead and lowering slowly.",
        ),

        CoachRoutine(
            exerciseId = "band-press",
            title = "Standing band chest press",
            view = CoachView.SIDE,
            prop = CoachProp.NONE,
            equipment = CoachEquipment.RESISTANCE_BAND,
            cycleSeconds = 3.8f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Band at chest", "Staggered stance, elbows softly tucked at mid-chest.", BreathPhase.INHALE,
                    standingSidePose(
                        pelvisX = 0.46f, pelvisY = 0.50f,
                        elbowL = p(0.38f, 0.38f), handL = p(0.49f, 0.36f),
                        elbowR = p(0.37f, 0.39f), handR = p(0.48f, 0.37f),
                        kneeL = p(0.54f, 0.68f), ankleL = p(0.56f, 0.83f), footL = p(0.62f, 0.85f),
                        kneeR = p(0.41f, 0.68f), ankleR = p(0.36f, 0.83f), footR = p(0.42f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Press straight forward", "Exhale and press hands forward smoothly.", BreathPhase.EXHALE,
                    standingSidePose(
                        pelvisX = 0.46f, pelvisY = 0.50f,
                        elbowL = p(0.57f, 0.36f), handL = p(0.71f, 0.35f),
                        elbowR = p(0.56f, 0.37f), handR = p(0.70f, 0.36f),
                        kneeL = p(0.54f, 0.68f), ankleL = p(0.56f, 0.83f), footL = p(0.62f, 0.85f),
                        kneeR = p(0.41f, 0.68f), ankleR = p(0.36f, 0.83f), footR = p(0.42f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Controlled return", "Inhale and ease your elbows back with tension.", BreathPhase.INHALE,
                    standingSidePose(
                        pelvisX = 0.46f, pelvisY = 0.50f,
                        elbowL = p(0.38f, 0.38f), handL = p(0.49f, 0.36f),
                        elbowR = p(0.37f, 0.39f), handR = p(0.48f, 0.37f),
                        kneeL = p(0.54f, 0.68f), ankleL = p(0.56f, 0.83f), footL = p(0.62f, 0.85f),
                        kneeR = p(0.41f, 0.68f), ankleR = p(0.36f, 0.83f), footR = p(0.42f, 0.85f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Inspect your band for nicks before pressing.",
                "Keep shoulders relaxed down and away from ears.",
                "Press smoothly without locking the elbows harshly.",
            ),
            accessibilityDescription = "Animated coach standing in a staggered stance pressing a resistance band forward at chest height.",
        ),

        CoachRoutine(
            exerciseId = "one-arm-standing-row",
            title = "Chair-supported dumbbell row",
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = CoachEquipment.DUMBBELL_SINGLE,
            cycleSeconds = 4.0f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Long supported spine", "Free hand resting firmly on the chair seat.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.62f, 0.38f), neck = p(0.56f, 0.41f),
                        shoulderL = p(0.52f, 0.44f), shoulderR = p(0.51f, 0.45f),
                        elbowL = p(0.52f, 0.58f), elbowR = p(0.50f, 0.54f),
                        handL = p(0.52f, 0.72f), handR = p(0.45f, 0.64f),
                        pelvis = p(0.34f, 0.48f),
                        kneeL = p(0.37f, 0.66f), kneeR = p(0.28f, 0.67f),
                        ankleL = p(0.37f, 0.83f), ankleR = p(0.24f, 0.83f),
                        footL = p(0.43f, 0.85f), footR = p(0.30f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    0.5f, "Pull elbow back", "Exhale and draw dumbbell toward your hip pocket.", BreathPhase.EXHALE,
                    CoachPose(
                        head = p(0.62f, 0.38f), neck = p(0.56f, 0.41f),
                        shoulderL = p(0.52f, 0.44f), shoulderR = p(0.51f, 0.45f),
                        elbowL = p(0.38f, 0.41f), elbowR = p(0.50f, 0.54f),
                        handL = p(0.45f, 0.52f), handR = p(0.45f, 0.64f),
                        pelvis = p(0.34f, 0.48f),
                        kneeL = p(0.37f, 0.66f), kneeR = p(0.28f, 0.67f),
                        ankleL = p(0.37f, 0.83f), ankleR = p(0.24f, 0.83f),
                        footL = p(0.43f, 0.85f), footR = p(0.30f, 0.85f),
                    ),
                ),
                CoachKeyframe(
                    1.0f, "Lower with control", "Inhale and straighten your arm slowly.", BreathPhase.INHALE,
                    CoachPose(
                        head = p(0.62f, 0.38f), neck = p(0.56f, 0.41f),
                        shoulderL = p(0.52f, 0.44f), shoulderR = p(0.51f, 0.45f),
                        elbowL = p(0.52f, 0.58f), elbowR = p(0.50f, 0.54f),
                        handL = p(0.52f, 0.72f), handR = p(0.45f, 0.64f),
                        pelvis = p(0.34f, 0.48f),
                        kneeL = p(0.37f, 0.66f), kneeR = p(0.28f, 0.67f),
                        ankleL = p(0.37f, 0.83f), ankleR = p(0.24f, 0.83f),
                        footL = p(0.43f, 0.85f), footR = p(0.30f, 0.85f),
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep your trunk level. Avoid twisting as you pull.",
                "Squeeze the shoulder blade gently back at the top.",
                "Repeat evenly on the opposite arm.",
            ),
            accessibilityDescription = "Animated coach resting one hand on a chair while rowing a dumbbell toward the hip with the opposite arm.",
        ),

        CoachRoutine(
            exerciseId = "single-leg-reach",
            title = "Supported single-leg balance",
            view = CoachView.FRONT,
            prop = CoachProp.COUNTER,
            equipment = CoachEquipment.NONE,
            cycleSeconds = 4.6f,
            keyframes = listOf(
                CoachKeyframe(
                    0.0f, "Balanced stance", "Light hand on counter; hips level and tall.", BreathPhase.INHALE,
                    standingFrontPose(elbowL = p(0.36f, 0.44f), handL = p(0.29f, 0.52f)),
                ),
                CoachKeyframe(
                    0.45f, "Lift right foot", "Exhale and gently lift one knee while standing tall.", BreathPhase.STEADY,
                    standingFrontPose(
                        elbowL = p(0.36f, 0.44f), handL = p(0.29f, 0.52f),
                        kneeRY = 0.58f, footRY = 0.74f,
                        hipShiftX = -0.02f,
                    ),
                ),
                CoachKeyframe(
                    0.95f, "Return & switch", "Set foot down quietly and repeat on the other side.", BreathPhase.EXHALE,
                    standingFrontPose(
                        elbowL = p(0.36f, 0.44f), handL = p(0.29f, 0.52f),
                        kneeLY = 0.58f, footLY = 0.74f,
                        hipShiftX = 0.02f,
                    ),
                ),
            ),
            formChecklist = listOf(
                "Keep eyes focused softly ahead at eye level.",
                "Hold the counter as lightly or firmly as needed.",
                "Keep your standing knee softly unlocked.",
            ),
            accessibilityDescription = "Animated coach standing beside a support surface practicing gentle alternating single-leg balance lifts.",
        ),
    )

    private val routines: List<CoachRoutine> = baseRoutines + progressiveRoutines() + activeDrillRoutines() + targetedRoutines()

    private val referenceRoutines = referenceCoachRoutines() + extendedBodyweightRoutines() + referenceEquipmentRoutines() + referenceHangingRoutines() + referencePushupRoutines() + referenceCardioRoutines() + curatedCompletionRoutines()
    private val byId = (routines + referenceRoutines).associateBy { it.exerciseId }
    private val bends = byId.values.associate { routine ->
        routine.exerciseId to BodyModel.bends(routine.keyframes.map { it.pose }, routine.view)
    }

    fun find(exerciseId: String): CoachRoutine? = byId[exerciseId]
    fun allRoutines(): List<CoachRoutine> = routines

    fun targetZoneFor(routine: CoachRoutine): TargetZone {
        val id = routine.exerciseId.lowercase()
        val title = routine.title.lowercase()
        return when {
            id in setOf("chair-stand", "dumbbell-stand", "goblet-stand", "glute-bridge", "leg-press", "reverse-lunge", "dumbbell-rdl", "seated-knee") -> TargetZone.GLUTES_LEGS
            id in setOf("seated-heel", "ankle-mobility", "cooldown-stretch", "standing-calf-raise", "standing-ankle-rock") -> TargetZone.CALVES_ANKLES
            id in setOf("overhead-press", "warmup-rolls", "arm-circles") -> TargetZone.SHOULDERS
            id in setOf("wall-press", "incline-push", "dumbbell-bench", "dumbbell-floor", "machine-press", "band-press") -> TargetZone.CHEST_ARMS
            id in setOf("band-pull", "band-row", "dumbbell-row", "machine-row", "one-arm-standing-row", "scapular-set", "barbell-curl") -> TargetZone.UPPER_BACK
            id in setOf("breath", "tandem", "seated-balance", "single-leg-reach") -> TargetZone.CORE_PELVIS
            id in setOf("warmup-march", "walk", "bike", "seated-march") -> TargetZone.FULL_BODY
            "glute" in title || "squat" in title || "lunge" in title || "deadlift" in title -> TargetZone.GLUTES_LEGS
            "calf" in title || "heel" in title || "ankle" in title -> TargetZone.CALVES_ANKLES
            "shoulder" in title || "overhead" in title || "lateral raise" in title -> TargetZone.SHOULDERS
            "row" in title || "pull" in title || "curl" in title -> TargetZone.UPPER_BACK
            "press" in title || "push" in title || "chest" in title -> TargetZone.CHEST_ARMS
            "breath" in title || "balance" in title || "core" in title || "ab" in title -> TargetZone.CORE_PELVIS
            else -> TargetZone.FULL_BODY
        }
    }

    /** Reference entries get a demo only when the exercise is an exact name match. */
    fun findExact(exerciseId: String, name: String): CoachRoutine? =
        find(exerciseId) ?: when (exerciseId) {
            "Bicycling_Stationary" -> find("bike")
            "Butt_Lift_Bridge" -> find("glute-bridge")
            "Arm_Circles" -> find("arm-circles")
            else -> routines.firstOrNull { it.title.equals(name, ignoreCase = true) }
        }

    /** The pose at [rawPhase], rebuilt on the fixed-length [BodyModel] so limbs never change size. */
    fun sample(routine: CoachRoutine, rawPhase: Float): CoachSample {
        val raw = sampleAuthored(routine, rawPhase)
        return raw.copy(pose = BodyModel.fit(raw.pose, routine.view, bends.getValue(routine.exerciseId)))
    }

    internal fun sampleAuthored(routine: CoachRoutine, rawPhase: Float): CoachSample {
        val phase = rawPhase.coerceIn(0f, 1f)
        if (routine.prop == CoachProp.STATIONARY_BIKE) {
            val angleDeg = (phase * 360f) % 360f
            val stepIdx = if (phase < 0.5f) 0 else 1
            val kf = routine.keyframes[stepIdx]
            return CoachSample(sampleBikePose(angleDeg), stepIdx, routine.keyframes.size, kf.label, kf.cue, kf.breath)
        }
        val kfs = routine.keyframes
        val count = kfs.size
        if (count == 1) {
            return CoachSample(kfs[0].pose, 0, 1, kfs[0].label, kfs[0].cue, kfs[0].breath)
        }
        // A routine that ends before progress 1.0 eases back to its first pose, so the loop never jumps.
        if (routine.cyclic || kfs.last().progress < 0.99f) {
            var seg = 0
            for (i in 0 until count) {
                val start = kfs[i].progress
                val next = if (i + 1 < count) kfs[i + 1].progress else 1f
                if (phase >= start && phase <= next) {
                    seg = i
                    break
                }
            }
            val a = kfs[seg]
            val b = kfs[(seg + 1) % count]
            val segStart = a.progress
            val segEnd = if (seg + 1 < count) b.progress else 1f
            val span = (segEnd - segStart).coerceAtLeast(0.001f)
            val localT = if (routine.continuousKeyframes) ((phase-segStart)/span).coerceIn(0f,1f) else easeInOutCos((phase - segStart) / span)
            return CoachSample(a.pose.lerp(b.pose, localT), seg, count, a.label, a.cue, a.breath)
        }
        var seg = 0
        for (i in 0 until count - 1) {
            if (phase >= kfs[i].progress && phase <= kfs[i + 1].progress) {
                seg = i
                break
            }
            seg = count - 2
        }
        val a = kfs[seg]
        val b = kfs[seg + 1]
        val span = (b.progress - a.progress).coerceAtLeast(0.001f)
        val localT = if (routine.continuousKeyframes) ((phase-a.progress)/span).coerceIn(0f,1f) else easeInOutCos((phase - a.progress) / span)
        val activeKf = if (localT < 0.65f) a else b
        val activeIdx = if (localT < 0.65f) seg else seg + 1
        return CoachSample(a.pose.lerp(b.pose, localT), activeIdx, count, activeKf.label, activeKf.cue, activeKf.breath)
    }

    internal fun sampleBikePose(angleDeg: Float): CoachPose {
        val radL = angleDeg * (PI / 180.0)
        val radR = (angleDeg + 180.0) * (PI / 180.0)
        val pedalL = Vec2(
            BIKE_CRANK_CENTER.x + (BIKE_CRANK_RADIUS * cos(radL)).toFloat(),
            BIKE_CRANK_CENTER.y + (BIKE_CRANK_RADIUS * sin(radL)).toFloat(),
        )
        val pedalR = Vec2(
            BIKE_CRANK_CENTER.x + (BIKE_CRANK_RADIUS * cos(radR)).toFloat(),
            BIKE_CRANK_CENTER.y + (BIKE_CRANK_RADIUS * sin(radR)).toFloat(),
        )
        val hip = p(0.43f, 0.52f)
        val kneeL = solveTwoBone(hip, pedalL, BodyModel.THIGH, BodyModel.SHIN, bendSign = 1f)
        val kneeR = solveTwoBone(hip, pedalR, BodyModel.THIGH, BodyModel.SHIN, bendSign = 1f)
        return CoachPose(
            head = p(0.57f, 0.23f),
            neck = p(0.55f, 0.30f),
            shoulderL = p(0.54f, 0.34f),
            shoulderR = p(0.53f, 0.35f),
            elbowL = p(0.60f, 0.40f),
            elbowR = p(0.59f, 0.41f),
            handL = p(0.66f, 0.40f),
            handR = p(0.65f, 0.41f),
            pelvis = hip,
            kneeL = kneeL,
            kneeR = kneeR,
            ankleL = pedalL,
            ankleR = pedalR,
            footL = p(pedalL.x + 0.045f, pedalL.y + 0.006f),
            footR = p(pedalR.x + 0.045f, pedalR.y + 0.006f),
            pedalAngleDeg = angleDeg,
        )
    }

    private fun chairStandRoutine(id: String, title: String, equipment: CoachEquipment, a11y: String): CoachRoutine {
        val handsSeated = when (equipment) {
            CoachEquipment.KETTLEBELL -> p(0.50f, 0.44f) to p(0.49f, 0.45f)
            CoachEquipment.DUMBBELL_PAIR -> p(0.45f, 0.62f) to p(0.43f, 0.63f)
            else -> p(0.54f, 0.56f) to p(0.53f, 0.57f)
        }
        val elbowsSeated = when (equipment) {
            CoachEquipment.KETTLEBELL -> p(0.46f, 0.48f) to p(0.45f, 0.49f)
            CoachEquipment.DUMBBELL_PAIR -> p(0.43f, 0.50f) to p(0.42f, 0.51f)
            else -> p(0.48f, 0.49f) to p(0.47f, 0.50f)
        }
        val handsStand = when (equipment) {
            CoachEquipment.KETTLEBELL -> p(0.53f, 0.36f) to p(0.52f, 0.37f)
            CoachEquipment.DUMBBELL_PAIR -> p(0.48f, 0.54f) to p(0.46f, 0.55f)
            else -> p(0.50f, 0.50f) to p(0.49f, 0.51f)
        }
        val elbowsStand = when (equipment) {
            CoachEquipment.KETTLEBELL -> p(0.50f, 0.40f) to p(0.49f, 0.41f)
            CoachEquipment.DUMBBELL_PAIR -> p(0.47f, 0.42f) to p(0.46f, 0.43f)
            else -> p(0.47f, 0.42f) to p(0.46f, 0.43f)
        }
        val handsHinge = when (equipment) {
            CoachEquipment.KETTLEBELL -> p(0.56f, 0.43f) to p(0.55f, 0.44f)
            CoachEquipment.DUMBBELL_PAIR -> p(0.52f, 0.58f) to p(0.50f, 0.59f)
            else -> p(0.60f, 0.48f) to p(0.59f, 0.49f)
        }
        val seated = seatedSidePose(
            handL = handsSeated.first, handR = handsSeated.second,
            elbowL = elbowsSeated.first, elbowR = elbowsSeated.second,
        )
        val hinge = CoachPose(
            head = p(0.54f, 0.28f), neck = p(0.52f, 0.35f),
            shoulderL = p(0.51f, 0.39f), shoulderR = p(0.50f, 0.40f),
            elbowL = p(0.55f, 0.46f), elbowR = p(0.54f, 0.47f),
            handL = handsHinge.first, handR = handsHinge.second,
            pelvis = p(0.45f, 0.58f),
            kneeL = p(0.58f, 0.64f), kneeR = p(0.56f, 0.64f),
            ankleL = p(0.58f, 0.83f), ankleR = p(0.56f, 0.83f),
            footL = p(0.64f, 0.85f), footR = p(0.62f, 0.85f),
        )
        val stand = standingSidePose(
            pelvisX = 0.54f, pelvisY = 0.49f,
            elbowL = elbowsStand.first.let { p(it.x + 0.06f, it.y - 0.01f) },
            elbowR = elbowsStand.second.let { p(it.x + 0.06f, it.y - 0.01f) },
            handL = handsStand.first.let { p(it.x + 0.06f, it.y - 0.01f) },
            handR = handsStand.second.let { p(it.x + 0.06f, it.y - 0.01f) },
            kneeL = p(0.57f, 0.67f), kneeR = p(0.55f, 0.67f),
            ankleL = p(0.58f, 0.83f), ankleR = p(0.56f, 0.83f),
            footL = p(0.64f, 0.85f), footR = p(0.62f, 0.85f),
        )
        return CoachRoutine(
            exerciseId = id,
            title = title,
            view = CoachView.SIDE,
            prop = CoachProp.CHAIR,
            equipment = equipment,
            cycleSeconds = 4.6f,
            keyframes = listOf(
                CoachKeyframe(0.0f, "Start seated", "Feet flat hip-width apart on a firm, non-sliding chair.", BreathPhase.INHALE, seated),
                CoachKeyframe(0.28f, "Lean & prepare", "Hinge gently forward from your hips, chest tall.", BreathPhase.INHALE, hinge),
                CoachKeyframe(0.58f, "Stand tall", "Exhale, press through both heels, and rise upright.", BreathPhase.EXHALE, stand),
                CoachKeyframe(1.0f, "Lower slowly", "Inhale and sit back gently with full control.", BreathPhase.INHALE, seated),
            ),
            formChecklist = listOf(
                "Use a firm chair that cannot slide or tip.",
                "Exhale as you stand; avoid holding your breath.",
                "Lower slowly instead of dropping onto the seat.",
            ),
            accessibilityDescription = a11y,
        )
    }
}


// ---- Progressive gym movements ------------------------------------------------------------------

private fun unitVec(from: Vec2, to: Vec2): Vec2 {
    val d = hypot(to.x - from.x, to.y - from.y).coerceAtLeast(1e-4f)
    return Vec2((to.x - from.x) / d, (to.y - from.y) / d)
}

/** A side-view pose from the few points that matter; the body model supplies every bone length. */
private fun sidePose(
    pelvis: Vec2, shoulder: Vec2, hand: Vec2, elbow: Vec2, knee: Vec2, ankle: Vec2,
    toeDir: Vec2 = p(1f, 0.25f), head: Vec2? = null, chest: Float = 0f,
): CoachPose {
    val dir = unitVec(pelvis, shoulder)
    val neck = p(shoulder.x + dir.x * 0.04f, shoulder.y + dir.y * 0.04f)
    val skull = head ?: p(neck.x + dir.x * 0.075f, neck.y + dir.y * 0.075f)
    val toe = p(ankle.x + toeDir.x * 0.085f, ankle.y + toeDir.y * 0.085f)
    return CoachPose(
        head = skull, neck = neck,
        shoulderL = shoulder, shoulderR = p(shoulder.x - 0.01f, shoulder.y + 0.004f),
        elbowL = elbow, elbowR = p(elbow.x - 0.01f, elbow.y),
        handL = hand, handR = p(hand.x - 0.01f, hand.y),
        pelvis = pelvis,
        kneeL = knee, kneeR = p(knee.x - 0.008f, knee.y),
        ankleL = ankle, ankleR = p(ankle.x - 0.01f, ankle.y),
        footL = toe, footR = p(toe.x - 0.01f, toe.y),
        chestExpansion = chest,
    )
}

private fun squatRoutine(id: String, title: String, equipment: CoachEquipment, a11y: String): CoachRoutine {
    val held = equipment == CoachEquipment.KETTLEBELL || equipment == CoachEquipment.DUMBBELL_SINGLE
    val up = sidePose(
        pelvis = p(0.45f, 0.50f), shoulder = p(0.46f, 0.285f),
        hand = if (held) p(0.55f, 0.34f) else p(0.70f, 0.30f),
        elbow = if (held) p(0.50f, 0.40f) else p(0.58f, 0.30f),
        knee = p(0.48f, 0.67f), ankle = p(0.47f, 0.835f),
    )
    val down = sidePose(
        pelvis = p(0.37f, 0.645f), shoulder = p(0.49f, 0.46f),
        hand = if (held) p(0.58f, 0.50f) else p(0.72f, 0.45f),
        elbow = if (held) p(0.53f, 0.57f) else p(0.60f, 0.46f),
        knee = p(0.56f, 0.66f), ankle = p(0.47f, 0.835f), chest = 0.012f,
    )
    return CoachRoutine(
        exerciseId = id, title = title, view = CoachView.SIDE, prop = CoachProp.NONE, equipment = equipment,
        cycleSeconds = 4.2f,
        keyframes = listOf(
            CoachKeyframe(0.0f, "Stand tall", "Feet shoulder-width apart, chest proud.", BreathPhase.INHALE, up),
            CoachKeyframe(0.45f, "Sit back and down", "Hips back, knees tracking over toes.", BreathPhase.INHALE, down),
            CoachKeyframe(0.55f, "Pause", "Keep your heels planted.", BreathPhase.STEADY, down),
            CoachKeyframe(1.0f, "Drive up", "Exhale and push the floor away.", BreathPhase.EXHALE, up),
        ),
        formChecklist = listOf("Keep your heels down.", "Chest tall, back flat.", "Knees track over your toes."),
        accessibilityDescription = a11y,
    )
}

private fun pushupRoutine(): CoachRoutine {
    val up = sidePose(
        pelvis = p(0.479f, 0.643f), shoulder = p(0.683f, 0.56f), hand = p(0.70f, 0.82f), elbow = p(0.69f, 0.69f),
        knee = p(0.325f, 0.706f), ankle = p(0.17f, 0.77f), toeDir = p(0.45f, 0.9f), head = p(0.79f, 0.525f),
    )
    val down = sidePose(
        pelvis = p(0.501f, 0.728f), shoulder = p(0.72f, 0.70f), hand = p(0.70f, 0.82f), elbow = p(0.60f, 0.77f),
        knee = p(0.335f, 0.749f), ankle = p(0.17f, 0.77f), toeDir = p(0.45f, 0.9f), head = p(0.825f, 0.67f),
    )
    return CoachRoutine(
        exerciseId = "pushup", title = "Push-up", view = CoachView.SIDE, prop = CoachProp.MAT,
        equipment = CoachEquipment.NONE, cycleSeconds = 3.8f,
        keyframes = listOf(
            CoachKeyframe(0.0f, "Strong line", "Head to heels in one straight line.", BreathPhase.INHALE, up),
            CoachKeyframe(0.5f, "Lower", "Elbows about 45 degrees from your ribs.", BreathPhase.INHALE, down),
            CoachKeyframe(1.0f, "Press", "Exhale and push the floor away.", BreathPhase.EXHALE, up),
        ),
        formChecklist = listOf("Body in one straight line.", "Elbows about 45 degrees.", "Lower to just above the floor."),
        accessibilityDescription = "Animated coach lowering into a floor push-up and pressing back up in one straight line.",
    )
}

private fun plankRoutine(): CoachRoutine {
    val a = sidePose(
        pelvis = p(0.482f, 0.725f), shoulder = p(0.70f, 0.695f), hand = p(0.835f, 0.82f), elbow = p(0.70f, 0.82f),
        knee = p(0.316f, 0.748f), ankle = p(0.15f, 0.77f), toeDir = p(0.45f, 0.9f), head = p(0.81f, 0.66f), chest = 0.004f,
    )
    val b = a.copy(pelvis = p(0.482f, 0.715f), chestExpansion = 0.03f)
    return CoachRoutine(
        exerciseId = "plank", title = "Forearm plank", view = CoachView.SIDE, prop = CoachProp.MAT,
        equipment = CoachEquipment.NONE, cycleSeconds = 4.0f,
        keyframes = listOf(
            CoachKeyframe(0.0f, "Brace", "Squeeze glutes and brace your abs.", BreathPhase.INHALE, a),
            CoachKeyframe(0.5f, "Hold steady", "Breathe slowly without sagging.", BreathPhase.EXHALE, b),
            CoachKeyframe(1.0f, "Hold", "Keep the line from head to heels.", BreathPhase.INHALE, a),
        ),
        formChecklist = listOf("Elbows under shoulders.", "Do not let hips sag.", "Breathe steadily."),
        accessibilityDescription = "Animated coach holding a straight forearm plank while breathing steadily.",
    )
}

private fun supermanRoutine(): CoachRoutine {
    val down = sidePose(
        pelvis = p(0.46f, 0.80f), shoulder = p(0.67f, 0.795f), hand = p(0.92f, 0.80f), elbow = p(0.80f, 0.80f),
        knee = p(0.30f, 0.805f), ankle = p(0.13f, 0.805f), toeDir = p(-1f, 0.1f), head = p(0.765f, 0.79f),
    )
    val up = sidePose(
        pelvis = p(0.46f, 0.79f), shoulder = p(0.67f, 0.745f), hand = p(0.92f, 0.67f), elbow = p(0.80f, 0.71f),
        knee = p(0.31f, 0.75f), ankle = p(0.15f, 0.70f), toeDir = p(-1f, -0.2f), head = p(0.765f, 0.70f), chest = 0.01f,
    )
    return CoachRoutine(
        exerciseId = "superman", title = "Prone superman raise", view = CoachView.SIDE, prop = CoachProp.MAT,
        equipment = CoachEquipment.NONE, cycleSeconds = 4.2f,
        keyframes = listOf(
            CoachKeyframe(0.0f, "Lie long", "Face down, arms reaching forward.", BreathPhase.INHALE, down),
            CoachKeyframe(0.4f, "Lift", "Exhale and lift arms, chest and legs a little.", BreathPhase.EXHALE, up),
            CoachKeyframe(0.6f, "Hold", "Squeeze your back and glutes.", BreathPhase.STEADY, up),
            CoachKeyframe(1.0f, "Lower", "Come down slowly.", BreathPhase.INHALE, down),
        ),
        formChecklist = listOf("Look at the floor.", "Lift only a little.", "Squeeze back and glutes."),
        accessibilityDescription = "Animated coach lying face down lifting arms, chest and legs slightly off the mat, then lowering.",
    )
}

private fun birdDogRoutine(): CoachRoutine {
    val base = sidePose(
        pelvis = p(0.46f, 0.665f), shoulder = p(0.675f, 0.60f), hand = p(0.68f, 0.83f), elbow = p(0.68f, 0.72f),
        knee = p(0.46f, 0.83f), ankle = p(0.295f, 0.83f), toeDir = p(-1f, 0.1f),
        head = p(0.76f, 0.58f),
    )
    val reach = base.copy(
        handL = p(0.93f, 0.585f), elbowL = p(0.80f, 0.59f),
        ankleR = p(0.13f, 0.665f), kneeR = p(0.295f, 0.665f), footR = p(0.05f, 0.67f),
    )
    return CoachRoutine(
        exerciseId = "bird-dog", title = "Bird dog", view = CoachView.SIDE, prop = CoachProp.MAT,
        equipment = CoachEquipment.NONE, cycleSeconds = 5.0f,
        keyframes = listOf(
            CoachKeyframe(0.0f, "Hands and knees", "Back flat, hands under shoulders.", BreathPhase.INHALE, base),
            CoachKeyframe(0.4f, "Reach long", "Arm and opposite leg level with your back.", BreathPhase.EXHALE, reach),
            CoachKeyframe(0.6f, "Pause", "Keep your hips square.", BreathPhase.STEADY, reach),
            CoachKeyframe(1.0f, "Return", "Slowly come back, then switch sides.", BreathPhase.INHALE, base),
        ),
        formChecklist = listOf("Keep your back flat.", "Hips stay square.", "Move slowly and switch sides."),
        accessibilityDescription = "Animated coach on hands and knees reaching one arm forward and the opposite leg back, then returning.",
    )
}

private fun progressiveRoutines(): List<CoachRoutine> = listOf(
    squatRoutine("bodyweight-squat", "Bodyweight squat", CoachEquipment.NONE,
        "Animated coach squatting down until the thighs are level, then standing tall."),
    squatRoutine("dumbbell-goblet-squat", "Dumbbell goblet squat", CoachEquipment.DUMBBELL_SINGLE,
        "Animated coach holding a dumbbell at the chest while squatting down and standing."),
    squatRoutine("kettlebell-goblet-squat", "Kettlebell goblet squat", CoachEquipment.KETTLEBELL,
        "Animated coach holding a kettlebell at the chest while squatting down and standing."),
    splitSquatRoutine(),
    singleLegBridgeRoutine(),
    hipThrustRoutine(),
    deadliftRoutine(),
    pushupRoutine(),
    standingPressRoutine(),
    benchPressRoutine(barbell = true),
    dumbbellCurlRoutine(),
    plankRoutine(),
    birdDogRoutine(),
    supermanRoutine(),
)

private fun rep(
    id: String,
    name: String,
    start: CoachPose,
    finish: CoachPose,
    setupCue: String,
    action: String,
    actionCue: String,
    prop: CoachProp = CoachProp.NONE,
    equipment: CoachEquipment = CoachEquipment.NONE,
    view: CoachView = CoachView.SIDE,
    exertion: BreathPhase = BreathPhase.EXHALE,
    cycle: Float = 4.4f,
) = CoachRoutine(
    exerciseId = id, title = name, view = view, prop = prop, equipment = equipment, cycleSeconds = cycle,
    keyframes = listOf(
        CoachKeyframe(0f, "Start", setupCue, BreathPhase.STEADY, start),
        CoachKeyframe(0.43f, action, actionCue, exertion, finish),
        CoachKeyframe(0.57f, "Pause", actionCue, BreathPhase.STEADY, finish),
        CoachKeyframe(1f, "Return with control", setupCue, BreathPhase.STEADY, start),
    ),
    formChecklist = listOf(setupCue, actionCue),
    accessibilityDescription = "$name. $setupCue $actionCue",
)

private fun splitSquatRoutine(): CoachRoutine {
    // Both feet stay in place. The back heel is raised throughout the rep.
    fun pose(x: Float, y: Float): CoachPose = sidePose(
        pelvis = p(x, y), shoulder = p(x + 0.045f, y - 0.22f),
        hand = p(x + 0.07f, y + 0.026f), elbow = p(x + 0.04f, y - 0.10f),
        knee = p(0.58f, y + 0.11f), ankle = p(0.60f, 0.83f),
    ).copy(kneeR = p(0.36f, y + 0.14f), ankleR = p(0.28f, 0.79f), footR = p(0.34f, 0.848f))
    return rep("split-squat", "Split squat", pose(0.46f, 0.536f), pose(0.45f, 0.656f),
        "Take a split stance with the front foot flat and the back heel lifted.",
        "Lower the back knee", "Lower between your feet, then exhale and stand through your front heel.",
        exertion = BreathPhase.INHALE)
}

private fun singleLegBridgeRoutine(): CoachRoutine {
    fun pose(pelvis: Vec2, liftedAnkle: Vec2, liftedKnee: Vec2): CoachPose = sidePose(
        pelvis = pelvis, shoulder = p(0.29f, 0.799f),
        hand = p(0.50f, 0.83f), elbow = p(0.40f, 0.82f),
        knee = p(0.60f, 0.62f), ankle = p(0.69f, 0.83f), head = p(0.18f, 0.775f),
    ).copy(ankleR = liftedAnkle, kneeR = liftedKnee,
        footR = p(liftedAnkle.x + 0.045f, liftedAnkle.y - 0.045f))
    return rep(
        "single-leg-bridge", "Single-leg glute bridge",
        pose(p(0.50f, 0.803f), p(0.79f, 0.664f), p(0.65f, 0.726f)),
        pose(p(0.487f, 0.70f), p(0.78f, 0.55f), p(0.64f, 0.61f)),
        "Keep one foot flat and extend your other leg.", "Lift the hips",
        "Push through the planted heel and keep your hips level. Switch sides after the set.",
        prop = CoachProp.MAT,
    )
}

private fun hipThrustRoutine(): CoachRoutine {
    fun pose(hip: Vec2): CoachPose = sidePose(
        pelvis = hip, shoulder = p(0.33f, 0.799f),
        hand = p(hip.x + 0.012f, hip.y - 0.039f), elbow = p(0.437f, 0.77f),
        knee = p(0.67f, 0.63f), ankle = p(0.71f, 0.83f), head = p(0.218f, 0.778f),
    )
    return rep("hip-thrust", "Dumbbell glute bridge",
        pose(p(0.55f, 0.814f)), pose(p(0.524f, 0.694f)),
        "Lie on the mat with your feet flat and hold the dumbbell across your hips.",
        "Drive the hips up", "Press through both heels. Finish with your ribs down and hips level.",
        prop = CoachProp.MAT, equipment = CoachEquipment.DUMBBELL_SINGLE)
}

private fun deadliftRoutine(): CoachRoutine {
    val low = sidePose(
        pelvis = p(0.39f, 0.656f), shoulder = p(0.56f, 0.515f),
        hand = p(0.555f, 0.773f), elbow = p(0.554f, 0.646f),
        knee = p(0.526f, 0.72f), ankle = p(0.50f, 0.83f), head = p(0.644f, 0.44f),
    )
    val high = sidePose(
        pelvis = p(0.47f, 0.502f), shoulder = p(0.48f, 0.283f),
        hand = p(0.555f, 0.529f), elbow = p(0.519f, 0.404f),
        knee = p(0.50f, 0.66f), ankle = p(0.50f, 0.83f),
    )
    return rep("barbell-deadlift", "Barbell deadlift", low, high,
        "Set the bar over midfoot. Bend at the hips and knees with a long spine.",
        "Stand up with the bar", "Keep the bar close as your hips and knees straighten together.",
        equipment = CoachEquipment.BARBELL)
}

private fun standingPressRoutine(): CoachRoutine {
    val rack = standingPose(
        handL = p(0.344f, 0.285f), elbowL = p(0.334f, 0.379f),
        handR = p(0.656f, 0.285f), elbowR = p(0.666f, 0.379f),
    )
    val overhead = rack.copy(
        handL = p(0.397f, 0.051f), elbowL = p(0.373f, 0.16f),
        handR = p(0.603f, 0.051f), elbowR = p(0.627f, 0.16f),
    )
    return rep("standing-press", "Standing dumbbell shoulder press", rack, overhead,
        "Stand tall with both dumbbells at your shoulders.", "Press both weights overhead",
        "Exhale as the weights rise. Keep your ribs over your hips.",
        equipment = CoachEquipment.DUMBBELL_PAIR, view = CoachView.FRONT)
}

private fun benchPressRoutine(barbell: Boolean): CoachRoutine {
    val start = sidePose(
        pelvis = p(0.55f, 0.618f), shoulder = p(0.33f, 0.618f),
        hand = p(if (barbell) 0.419f else 0.367f, 0.559f), elbow = p(0.436f, 0.695f),
        knee = p(0.71f, 0.657f), ankle = p(0.73f, 0.83f), head = p(0.214f, 0.602f),
    )
    val press = start.copy(
        handL = p(0.336f, 0.361f), handR = p(0.326f, 0.372f),
        elbowL = p(0.36f, 0.491f), elbowR = p(0.31f, 0.501f),
    )
    return rep(
        if (barbell) "barbell-bench" else "dumbbell-bench",
        if (barbell) "Barbell bench press" else "Dumbbell bench press", start, press,
        if (barbell) "Use safety arms or a spotter. Lower the bar to mid-chest."
        else "Keep feet flat and lower both dumbbells toward your chest.",
        "Press up", "Exhale as you press up over your shoulders.",
        prop = CoachProp.BENCH,
        equipment = if (barbell) CoachEquipment.BARBELL else CoachEquipment.DUMBBELL_PAIR,
    )
}

private fun dumbbellCurlRoutine(hammer: Boolean = false): CoachRoutine {
    val gripL = if (hammer) 90f else 0f
    val gripR = if (hammer) -90f else 0f
    val down = standingPose(
        handL = p(0.371f, 0.543f), elbowL = p(0.381f, 0.404f),
        handR = p(0.629f, 0.543f), elbowR = p(0.619f, 0.404f),
    ).copy(gripAngleL = gripL, gripAngleR = gripR)
    return rep(
        if (hammer) "hammer-curl" else "dumbbell-curl",
        if (hammer) "Dumbbell hammer curl" else "Dumbbell biceps curl", down,
        down.copy(handL = p(0.361f, 0.291f), handR = p(0.639f, 0.291f)),
        if (hammer) "Keep your palms facing each other and elbows at your sides."
        else "Start with a dumbbell in each hand and elbows at your sides.",
        "Curl both weights", "Lift without swinging. Take three seconds to lower.",
        equipment = CoachEquipment.DUMBBELL_PAIR, view = CoachView.FRONT, cycle = 5.6f,
    )
}

private fun standingPose(handL: Vec2, elbowL: Vec2, handR: Vec2, elbowR: Vec2) = CoachPose(
    head = p(0.50f, 0.168f), neck = p(0.50f, 0.243f),
    shoulderL = p(0.415f, 0.282f), shoulderR = p(0.585f, 0.282f),
    elbowL = elbowL, elbowR = elbowR, handL = handL, handR = handR,
    pelvis = p(0.50f, 0.502f), kneeL = p(0.439f, 0.668f), kneeR = p(0.561f, 0.668f),
    ankleL = p(0.432f, 0.83f), ankleR = p(0.568f, 0.83f),
    footL = p(0.408f, 0.853f), footR = p(0.592f, 0.853f),
)

private fun activeDrillRoutines(): List<CoachRoutine> {
    fun circlePose(x: Float, y: Float) = standingPose(
        p(x, y), p((x + 0.415f) / 2, (y + 0.282f) / 2),
        p(1f - x, y), p((1f - x + 0.585f) / 2, (y + 0.282f) / 2),
    )
    val circle = CoachRoutine(
        exerciseId = "arm-circles", title = "Standing arm circles", view = CoachView.FRONT,
        prop = CoachProp.NONE, equipment = CoachEquipment.NONE, cycleSeconds = 4f,
        keyframes = listOf(p(0.19f, 0.28f), p(0.22f, 0.20f), p(0.24f, 0.28f), p(0.22f, 0.36f)).mapIndexed { i, hand ->
            CoachKeyframe(i / 4f, "Circle the arms", "Keep the circles small and your shoulders relaxed.",
                BreathPhase.STEADY, circlePose(hand.x, hand.y))
        },
        formChecklist = listOf("Stand with knees soft.", "Change direction halfway through."),
        accessibilityDescription = "Standing arm circles with arms out to the sides.",
        cyclic = true,
    )
    val supported = sidePose(
        pelvis = p(0.48f, 0.524f), shoulder = p(0.51f, 0.306f),
        hand = p(0.686f, 0.536f), elbow = p(0.59f, 0.425f),
        knee = p(0.515f, 0.678f), ankle = p(0.50f, 0.84f),
    )
    val raised = supported.copy(
        pelvis = p(0.50f, 0.475f),
        shoulderL = p(0.52f, 0.256f), shoulderR = p(0.509f, 0.259f),
        neck = p(0.52f, 0.218f), head = p(0.53f, 0.144f),
        ankleL = p(0.527f, 0.79f), ankleR = p(0.513f, 0.79f),
        footL = p(0.579f, 0.855f), footR = p(0.565f, 0.855f),
        handL = p(0.671f, 0.471f), handR = p(0.656f, 0.474f),
    )
    val rocking = supported.copy(
        pelvis = p(0.482f, 0.562f), kneeL = p(0.586f, 0.703f), kneeR = p(0.571f, 0.705f),
        shoulderL = p(0.546f, 0.352f), shoulderR = p(0.535f, 0.355f),
        neck = p(0.548f, 0.313f), head = p(0.56f, 0.242f),
    )
    val prone = sidePose(
        pelvis = p(0.46f, 0.811f), shoulder = p(0.68f, 0.811f),
        hand = p(0.756f, 0.831f), elbow = p(0.618f, 0.83f),
        knee = p(0.295f, 0.817f), ankle = p(0.134f, 0.823f), toeDir = p(-1f, 0.2f),
        head = p(0.791f, 0.796f),
    )
    val w = prone.copy(
        elbowL = p(0.601f, 0.747f), handL = p(0.705f, 0.707f),
        elbowR = p(0.659f, 0.743f), handR = p(0.788f, 0.724f),
    )
    return listOf(
        circle,
        rep("standing-calf-raise", "Standing calf raise", supported, raised,
            "Touch a sturdy counter lightly with your feet hip-width apart.",
            "Lift both heels", "Rise onto the balls of your feet and lower slowly.", prop = CoachProp.COUNTER),
        rep("standing-ankle-rock", "Standing ankle rocks", supported, rocking,
            "Stand at a sturdy counter with both heels down.",
            "Rock forward", "Bend your knees gently over your toes without lifting your heels.", prop = CoachProp.COUNTER),
        rep("prone-w", "Prone W raise", prone, w,
            "Lie face down with your forehead supported and elbows bent.",
            "Lift your arms", "Lift both elbows and hands slightly while keeping your ribs and hips down.", prop = CoachProp.MAT),
    )
}

private fun counterPushupRoutine(): CoachRoutine {
    fun pose(angle: Double, elbow: Vec2): CoachPose {
        val heel = p(0.223f, 0.807f)
        fun along(distance: Float) = p(heel.x + distance * cos(angle).toFloat(), heel.y - distance * sin(angle).toFloat())
        val hip = along(BodyModel.LEG_REACH)
        val shoulder = along(BodyModel.LEG_REACH + BodyModel.TORSO)
        val knee = along(BodyModel.SHIN)
        val hand = p(0.681f, 0.535f)
        return sidePose(hip, shoulder, hand, elbow, knee, heel,
            toeDir = p(0.85f, 0.52f), head = along(BodyModel.LEG_REACH + BodyModel.TORSO + 0.115f),
        ).copy(kneeR = knee, ankleR = heel, footR = p(0.296f, 0.851f), footL = p(0.296f, 0.851f))
    }
    return rep("incline-push", "Counter push-up", pose(0.99, p(0.60f, 0.459f)), pose(0.77, p(0.589f, 0.552f)),
        "Keep your head, hips and heels in a long line. Grip the counter edge firmly.",
        "Lower your chest", "Bend only at the elbows and shoulders, then exhale as you press away.",
        prop = CoachProp.COUNTER, exertion = BreathPhase.INHALE)
}

private fun targetedRoutines(): List<CoachRoutine> {
    fun splitSquat(hipX: Float, hipY: Float, kneeY: Float): CoachPose {
        val knee = p(0.598f, kneeY)
        val foot = p(0.63f, 0.832f)
        return sidePose(p(hipX, hipY), p(hipX + 0.045f, hipY - 0.22f),
            p(hipX + 0.066f, hipY + 0.033f), p(hipX + 0.045f, hipY - 0.09f), knee, foot,
        ).copy(kneeR = p(0.357f, hipY + 0.117f), ankleR = p(0.295f, 0.653f), footR = p(0.25f, 0.718f))
    }
    val lateralStart = standingPose(p(0.363f, 0.534f), p(0.37f, 0.405f), p(0.637f, 0.534f), p(0.63f, 0.405f))
    val lateralEnd = standingPose(p(0.164f, 0.319f), p(0.293f, 0.296f), p(0.836f, 0.319f), p(0.707f, 0.296f))
    val tricepsStart = standingPose(p(0.51f, 0.237f), p(0.414f, 0.168f), p(0.492f, 0.237f), p(0.588f, 0.168f))
    val tricepsEnd = standingPose(p(0.51f, 0.045f), p(0.419f, 0.165f), p(0.492f, 0.045f), p(0.581f, 0.165f))
    val flyStart = sidePose(
        p(0.407f, 0.562f), p(0.59f, 0.439f), p(0.625f, 0.688f), p(0.609f, 0.563f),
        p(0.491f, 0.703f), p(0.45f, 0.831f),
    )
    val flyEnd = flyStart.copy(
        handL = p(0.4f, 0.326f), elbowL = p(0.476f, 0.385f),
        handR = p(0.785f, 0.396f), elbowR = p(0.695f, 0.415f),
    )
    val sideStart = sidePose(
        p(0.438f, 0.787f), p(0.646f, 0.718f), p(0.761f, 0.836f),
        p(0.633f, 0.828f), p(0.27f, 0.798f), p(0.118f, 0.798f),
        toeDir = p(0.1f, 0.8f), head = p(0.747f, 0.681f),
    ).copy(handR = p(0.444f, 0.711f), elbowR = p(0.511f, 0.647f))
    val sideUp = sideStart.copy(
        pelvis = p(0.435f, 0.751f), kneeL = p(0.273f, 0.775f), kneeR = p(0.263f, 0.778f),
        handR = p(0.441f, 0.683f), chestExpansion = 0.017f,
    )
    val bugStart = sidePose(
        p(0.537f, 0.802f), p(0.318f, 0.803f), p(0.31f, 0.545f),
        p(0.316f, 0.676f), p(0.543f, 0.638f), p(0.694f, 0.622f),
        toeDir = p(0.4f, -0.5f), head = p(0.201f, 0.786f),
    )
    val bugLeft = bugStart.copy(elbowL = p(0.235f, 0.711f), handL = p(0.104f, 0.758f),
        kneeR = p(0.673f, 0.743f), ankleR = p(0.847f, 0.805f), footR = p(0.896f, 0.736f))
    val bugRight = bugStart.copy(elbowR = p(0.235f, 0.711f), handR = p(0.104f, 0.758f),
        kneeL = p(0.673f, 0.743f), ankleL = p(0.847f, 0.805f), footL = p(0.896f, 0.736f))
    val deadBug = CoachRoutine(
        "dead-bug", "Dead bug", CoachView.SIDE, CoachProp.MAT, CoachEquipment.NONE, 6f,
        listOf(bugStart, bugLeft, bugStart, bugRight, bugStart).mapIndexed { i, pose ->
            CoachKeyframe(i / 4f, if (i % 2 == 0) "Reset" else "Reach opposite limbs",
                "Keep your ribs down while one arm and the opposite leg lower.", BreathPhase.STEADY, pose)
        },
        listOf("Keep the small of your back steady.", "Move opposite limbs slowly."),
        "Dead bug with alternating opposite arm and leg reaches on a mat.",
    )
    return listOf(
        rep("bulgarian-split-squat", "Dumbbell Bulgarian split squat",
            splitSquat(0.471f, 0.555f, 0.695f), splitSquat(0.495f, 0.691f, 0.72f),
            "Rest your rear foot on a low, stable bench.", "Lower the rear knee",
            "Keep the front heel planted and drive through the front leg.",
            prop = CoachProp.BENCH, equipment = CoachEquipment.DUMBBELL_PAIR, exertion = BreathPhase.INHALE),
        rep("dumbbell-lateral-raise", "Dumbbell lateral raise", lateralStart, lateralEnd,
            "Stand tall with the weights alongside your legs.", "Raise out to the sides",
            "Lead with soft elbows and stop near shoulder height.",
            equipment = CoachEquipment.DUMBBELL_PAIR, view = CoachView.FRONT),
        rep("dumbbell-triceps-extension", "Overhead dumbbell triceps extension", tricepsStart, tricepsEnd,
            "Hold one dumbbell with both hands behind your head.", "Straighten your elbows",
            "Keep your upper arms still and your ribs over your hips.",
            equipment = CoachEquipment.DUMBBELL_SINGLE, view = CoachView.FRONT),
        rep("dumbbell-reverse-fly", "Dumbbell reverse fly", flyStart, flyEnd,
            "Hinge with a long spine and let the dumbbells hang.", "Open your arms",
            "Raise the weights out to the sides with soft elbows.", equipment = CoachEquipment.DUMBBELL_PAIR),
        dumbbellCurlRoutine(hammer = true),
        rep("side-plank", "Side plank", sideStart, sideUp,
            "Stack your feet with your elbow under your shoulder.", "Lift the hips",
            "Hold a long line without rolling your hips. Switch sides halfway.", prop = CoachProp.MAT),
        deadBug,
    )
}

/** Reference-only motions keep their own IDs and never enter the workout planner. */
private fun referenceCoachRoutines(): List<CoachRoutine> {
    val standing = standingPose(p(0.398f, 0.574f), p(0.40f, 0.432f), p(0.602f, 0.574f), p(0.60f, 0.432f))
    fun lift(point: Vec2) = point.copy(y = point.y - 0.045f)
    val shoulderRaise = rep(
        "Shoulder_Raise", "Shoulder Raise", standing,
        standing.copy(
            shoulderElevation = .045f,
            elbowL = lift(standing.elbowL), elbowR = lift(standing.elbowR),
            handL = lift(standing.handL), handR = lift(standing.handR),
        ),
        "Stand tall with your arms relaxed.", "Lift your shoulders", "Raise toward your ears, then lower slowly.",
        view = CoachView.FRONT,
    )
    val supported = sidePose(pelvis = p(0.43f, 0.50f), shoulder = p(0.46f, 0.28f),
        hand = p(0.68f, 0.49f), elbow = p(0.55f, 0.43f), knee = p(0.44f, 0.67f), ankle = p(0.43f, 0.83f))
    val ankle = p(0.52f, 0.80f)
    val ankleCue = "Keep your knee still and trace a small circle with your toes."
    val ankleCircles = CoachRoutine(
        "Ankle_Circles", "Ankle Circles", CoachView.SIDE, CoachProp.COUNTER, CoachEquipment.NONE, 4f,
        listOf(p(0.588f, 0.82f), p(0.562f, 0.77f), p(0.575f, 0.795f), p(0.549f, 0.86f), p(0.588f, 0.82f))
            .mapIndexed { index, toe ->
                CoachKeyframe(index / 4f, "Circle the toes", ankleCue, BreathPhase.STEADY,
                    supported.copy(kneeL = p(0.48f, 0.65f), ankleL = ankle, footL = toe))
            },
        listOf("Use a steady support and lift one foot just off the floor.", "Reverse the circle and switch feet."),
        "Supported ankle circles with one foot raised.", cyclic = true,
    )
    fun bicyclePose(leftExtended: Boolean): CoachPose {
        val extendedKnee = p(0.42f, 0.72f)
        val bentKnee = p(0.59f, 0.63f)
        val extendedFoot = p(0.27f, 0.73f)
        val bentFoot = p(0.43f, 0.63f)
        return CoachPose(
            head = p(0.79f, if (leftExtended) 0.68f else 0.71f), neck = p(0.74f, 0.73f),
            shoulderL = p(0.70f, 0.755f), shoulderR = p(0.69f, 0.725f),
            elbowL = p(if (leftExtended) 0.73f else 0.66f, 0.64f),
            elbowR = p(if (leftExtended) 0.65f else 0.73f, 0.63f),
            handL = p(0.80f, 0.69f), handR = p(0.79f, 0.68f), pelvis = p(0.55f, 0.815f),
            kneeL = if (leftExtended) extendedKnee else bentKnee,
            kneeR = if (leftExtended) bentKnee else extendedKnee,
            ankleL = if (leftExtended) extendedFoot else bentFoot,
            ankleR = if (leftExtended) bentFoot else extendedFoot,
            footL = (if (leftExtended) extendedFoot else bentFoot).let { p(it.x - 0.045f, it.y - 0.03f) },
            footR = (if (leftExtended) bentFoot else extendedFoot).let { p(it.x - 0.045f, it.y - 0.03f) },
        )
    }
    val bicycle = rep("Air_Bike", "Air Bike", bicyclePose(false), bicyclePose(true),
        "Lie on your back, with your hands beside your head.", "Switch sides",
        "Extend one leg and turn the opposite shoulder toward the bent knee.",
        prop = CoachProp.MAT, view = CoachView.THREE_QUARTER, cycle = 4.5f)
    return listOf(shoulderRaise, ankleCircles, bicycle)
}
