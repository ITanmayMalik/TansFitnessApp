package com.alderrhythm.app.coach

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Individually authored missing movements from the 200-movement curated collection. */
internal fun curatedCompletionRoutines(): List<CoachRoutine> =
    curatedUpperBody() + curatedKettlebells() + curatedFloorAndBall() + curatedMobility()

private fun routine(
    id: String, poses: List<CoachPose>, setup: String, action: String,
    equipment: CoachEquipment = CoachEquipment.NONE, prop: CoachProp = CoachProp.MAT,
    view: CoachView = CoachView.SIDE, seconds: Float = 6f, support: CoachSupport? = null,
    continuous: Boolean = true,
): CoachRoutine = equipRoutine(id, equipment, poses, setup, action, view, support, seconds)
    .copy(prop = prop, continuousKeyframes = continuous)

private fun rep(
    id: String, start: CoachPose, peak: CoachPose, setup: String, action: String,
    equipment: CoachEquipment = CoachEquipment.NONE, prop: CoachProp = CoachProp.MAT,
    view: CoachView = CoachView.SIDE, seconds: Float = 6f, support: CoachSupport? = null,
    continuous: Boolean = true,
) = routine(id, listOf(start, peak, peak, start), setup, action, equipment, prop, view, seconds, support, continuous)

private fun smoothCycle(steps: Int, build: (Float) -> CoachPose): List<CoachPose> =
    (0..steps).map { i -> build(((1.0 - cos(2.0 * PI * i / steps)) / 2.0).toFloat()) }

private fun hands(pose: CoachPose, left: Vec2, right: Vec2 = left): CoachPose = pose.copy(
    handL = left, handR = right,
    elbowL = solveTwoBone(pose.shoulderL, left, BodyModel.UPPER_ARM, BodyModel.FOREARM, -1f),
    elbowR = solveTwoBone(pose.shoulderR, right, BodyModel.UPPER_ARM, BodyModel.FOREARM, 1f),
)

private fun curatedUpperBody(): List<CoachRoutine> = buildList {
    // Proper lying flat & 30-degree incline bench chest fly:
    // Athlete lies supported on the bench, knees bent, feet planted on floor.
    // Both arms arc perpendicular to the chest (above sternum down to chest/bench level) with a fixed soft elbow bend,
    // staying centered over the chest line (never swinging behind the head or down toward the hips).
    fun flyPose(incline: Float, open: Float): CoachPose {
        val hip = ep(.56f, .63f)
        val spine = 270f - incline
        val base = equipmentPose(
            hip = hip, spine = spine,
            kneeL = ep(.71f, .67f), ankleL = ep(.71f, .838f),
            kneeR = ep(.695f, .68f), ankleR = ep(.695f, .838f),
        )
        val rad = spine * PI / 180.0
        val sx = sin(rad).toFloat()
        val sy = cos(rad).toFloat()
        val nx = -sy
        val ny = sx
        val thetaDeg = 8f + 76f * open
        val theta = thetaDeg * PI / 180.0
        val foreTheta = (thetaDeg - 26f).coerceAtLeast(0f) * PI / 180.0
        val uN = cos(theta).toFloat() * BodyModel.UPPER_ARM
        val uZ = sin(theta).toFloat() * BodyModel.UPPER_ARM
        val fN = cos(foreTheta).toFloat() * BodyModel.FOREARM
        val fZ = sin(foreTheta).toFloat() * BodyModel.FOREARM
        fun projNear(vn: Float, vz: Float) = ep(nx * vn + 0.18f * vz, ny * vn + 0.24f * vz)
        fun projFar(vn: Float, vz: Float) = ep(nx * vn - 0.16f * vz, ny * vn - 0.08f * vz)
        val duL = projNear(uN, uZ)
        val dfL = projNear(fN, fZ)
        val duR = projFar(uN, uZ)
        val dfR = projFar(fN, fZ)
        val elbowL = base.shoulderL.offset(duL.x, duL.y)
        val elbowR = base.shoulderR.offset(duR.x, duR.y)
        val handL = elbowL.offset(dfL.x, dfL.y)
        val handR = elbowR.offset(dfR.x, dfR.y)
        val wristTurn = if (incline > 0f) 90f * (1f - open) else 90f
        return base.copy(
            elbowL = elbowL, handL = handL,
            elbowR = elbowR, handR = handR,
            chestExpansion = 0.022f * open,
            gripAngleL = wristTurn, gripAngleR = -wristTurn,
            upperArmProjectionL = (hypot(duL.x, duL.y) / BodyModel.UPPER_ARM).coerceIn(0.24f, 1f),
            forearmProjectionL = (hypot(dfL.x, dfL.y) / BodyModel.FOREARM).coerceIn(0.24f, 1f),
            upperArmProjectionR = (hypot(duR.x, duR.y) / BodyModel.UPPER_ARM).coerceIn(0.24f, 1f),
            forearmProjectionR = (hypot(dfR.x, dfR.y) / BodyModel.FOREARM).coerceIn(0.24f, 1f),
            projectedArms = true,
        )
    }
    listOf("Dumbbell_Flyes" to 0f, "Incline_Dumbbell_Flyes" to 30f).forEach { (id, incline) ->
        val sampleHip = ep(.56f, .63f)
        val sampleShoulder = polar(sampleHip, BodyModel.TORSO, 270f - incline)
        val support = CoachSupport(sampleShoulder.offset(-.10f, .035f), sampleHip.offset(.06f, .035f))
        val cue = if (incline > 0f) {
            "Open both arms wide in a smooth arc at upper-chest height with softly bent elbows, then hug back up."
        } else {
            "Open both arms wide in a smooth arc at chest height with softly bent elbows, then hug the dumbbells back over your chest."
        }
        add(routine(
            id, smoothCycle(32) { flyPose(incline, it) },
            "Lie supported on the bench with feet planted, dumbbells above your chest, and elbows softly bent.",
            cue, CoachEquipment.DUMBBELL_PAIR, CoachProp.BENCH, CoachView.THREE_QUARTER, 6f, support,
        ))
    }

    // Pullover with upper back perpendicular across the flat bench and a true circular overhead arc.
    val poHip = ep(.56f, .69f)
    val poSpine = 254f
    val poPoses = smoothCycle(24) { t ->
        val armAngle = 180f + 74f * t
        equipmentPose(
            hip = poHip, spine = poSpine,
            upperL = armAngle, foreL = armAngle - 6f,
            upperR = armAngle - 1f, foreR = armAngle - 7f,
            kneeL = ep(.695f, .68f), ankleL = ep(.71f, .84f),
            kneeR = ep(.68f, .69f), ankleR = ep(.695f, .84f),
        )
    }
    add(routine(
        "Straight-Arm_Dumbbell_Pullover", poPoses,
        "Rest your upper back across a flat bench with feet planted and hold one dumbbell above your chest.",
        "Keep a soft elbow bend while lowering in an arc behind your head, then pull back above your chest.",
        CoachEquipment.DUMBBELL_SINGLE, CoachProp.BENCH, support = CoachSupport(ep(.27f, .66f), ep(.43f, .66f)),
    ))

    // Side bend bending both right and left with the free hand on the waist.
    fun sideBendPose(spine: Float): CoachPose {
        val base = equipmentPose(
            hip = ep(.50f, .51f), spine = spine, front = true,
            upperL = 0f, foreL = 0f, upperR = 25f, foreR = -40f,
            kneeL = ep(.44f, .676f), ankleL = ep(.44f, .842f),
            kneeR = ep(.56f, .676f), ankleR = ep(.56f, .842f),
        )
        val hipHand = base.pelvis.offset(.065f, -.01f)
        return base.copy(
            handR = hipHand,
            elbowR = solveTwoBone(base.shoulderR, hipHand, BodyModel.UPPER_ARM, BodyModel.FOREARM, 1f),
        )
    }
    add(routine(
        "Dumbbell_Side_Bend",
        listOf(sideBendPose(180f), sideBendPose(152f), sideBendPose(180f), sideBendPose(208f), sideBendPose(180f)),
        "Hold a dumbbell in one hand with your free hand on your waist and hips level.",
        "Bend slowly to each side without turning or shifting your hips, then return upright.",
        CoachEquipment.DUMBBELL_SINGLE, CoachProp.NONE, CoachView.FRONT, 7f, continuous = false,
    ))

    // Dumbbell_Lying_Pronation: prone on flat bench, upper arm perpendicular to torso, elbow bent 90°.
    // Forearm rotates at the shoulder from straight down (vertical) to straight forward (horizontal).
    val proneHip = ep(.42f, .61f)
    val pronePoses = smoothCycle(32) { t ->
        val thetaDeg = 90f * t
        val theta = thetaDeg * PI / 180.0
        val base = equipmentPose(
            hip = proneHip, spine = 90f,
            kneeL = ep(.255f, .625f), ankleL = ep(.095f, .645f),
            kneeR = ep(.255f, .635f), ankleR = ep(.095f, .655f),
        )
        val elbowL = base.shoulderL.offset(0f, BodyModel.UPPER_ARM * 0.30f)
        val handL = elbowL.offset((BodyModel.FOREARM * sin(theta)).toFloat(), (BodyModel.FOREARM * cos(theta)).toFloat())
        base.copy(
            elbowL = elbowL, handL = handL,
            elbowR = ep(.68f, .645f), handR = ep(.73f, .635f),
            footL = ep(.08f, .728f), footR = ep(.08f, .735f),
            upperArmProjectionL = 0.30f, forearmProjectionL = 1.0f,
            gripAngleL = thetaDeg,
        )
    }
    add(routine(
        "Dumbbell_Lying_Pronation", pronePoses,
        "Lie face down on a bench with the working upper arm out to the side and elbow bent 90 degrees.",
        "Rotate at the shoulder to lift the forearm from vertical toward horizontal without changing the elbow angle.",
        CoachEquipment.DUMBBELL_SINGLE, CoachProp.BENCH, CoachView.SIDE, 6f,
        support = CoachSupport(ep(.22f, .65f), ep(.70f, .65f)),
    ))

    // Shared side-lying bench shoulder external rotation helper with exact 3D forearm projection.
    fun sideLyingRotation(bentKnees: Boolean, minPhiDeg: Float, maxPhiDeg: Float, steps: Int = 48): List<CoachPose> {
        val hip = if (bentKnees) ep(.47f, .63f) else ep(.46f, .63f)
        val kneeL = if (bentKnees) ep(.61f, .71f) else ep(.625f, .63f)
        val ankleL = if (bentKnees) ep(.71f, .835f) else ep(.790f, .63f)
        val kneeR = if (bentKnees) ep(.60f, .72f) else ep(.62f, .645f)
        val ankleR = if (bentKnees) ep(.70f, .845f) else ep(.785f, .645f)
        return smoothCycle(steps) { t ->
            val phiDeg = minPhiDeg + (maxPhiDeg - minPhiDeg) * t
            val phi = phiDeg * PI / 180.0
            val base = equipmentPose(
                hip = hip, spine = 270f,
                kneeL = kneeL, ankleL = ankleL,
                kneeR = kneeR, ankleR = ankleR,
            )
            val elbowL = base.shoulderL.offset(BodyModel.UPPER_ARM, 0f)
            val dx = (BodyModel.FOREARM * 0.45 * cos(phi)).toFloat()
            val dy = (BodyModel.FOREARM * (0.35 * cos(phi) - sin(phi))).toFloat()
            val projLen = (hypot(dx, dy) / BodyModel.FOREARM).coerceIn(0.15f, 1.0f)
            base.copy(
                elbowL = elbowL,
                handL = elbowL.offset(dx, dy),
                elbowR = ep(base.shoulderR.x - .025f, .655f),
                handR = ep(base.shoulderR.x - .07f, .64f),
                footL = if (bentKnees) ep(.775f, .845f) else ep(.85f, .62f),
                footR = if (bentKnees) ep(.765f, .852f) else ep(.845f, .635f),
                forearmProjectionL = projLen,
                projectedArms = true,
                gripAngleL = phiDeg,
            )
        }
    }

    // Dumbbell_Lying_Supination: side-lying straight legs, forearm lifts from horizontal to vertical.
    add(routine(
        "Dumbbell_Lying_Supination", sideLyingRotation(bentKnees = false, minPhiDeg = 0f, maxPhiDeg = 90f),
        "Lie sideways on a flat bench with the working upper arm beside your torso and elbow bent 90 degrees.",
        "Rotate the shoulder to raise the forearm from horizontal toward vertical while keeping the elbow tucked.",
        CoachEquipment.DUMBBELL_SINGLE, CoachProp.BENCH, CoachView.SIDE, 6f,
        support = CoachSupport(ep(.18f, .68f), ep(.78f, .68f)),
    ))

    // External_Rotation: distinct side-lying bent-knee stabilization setup and deeper internal-to-external arc.
    add(routine(
        "External_Rotation", sideLyingRotation(bentKnees = true, minPhiDeg = -25f, maxPhiDeg = 85f),
        "Lie sideways with knees bent for stability, upper arm along your ribs, and elbow bent 90 degrees.",
        "Sweep the forearm from slightly across your abdomen up toward vertical without moving your upper arm.",
        CoachEquipment.DUMBBELL_SINGLE, CoachProp.BENCH, CoachView.THREE_QUARTER, 6.5f,
        support = CoachSupport(ep(.18f, .68f), ep(.76f, .68f)),
    ))

    // Seated_Bent-Over_Rear_Delt_Raise in three-quarter view so torso hinges forward over thighs cleanly.
    fun rearDelt(open: Float): CoachPose {
        val hip = ep(.45f, .64f)
        val base = equipmentPose(
            hip = hip, spine = 118f,
            kneeL = ep(.61f, .67f), ankleL = ep(.62f, .84f),
            kneeR = ep(.59f, .68f), ankleR = ep(.60f, .84f),
        )
        val sh = base.shoulderL
        val hLStart = ep(.64f, .78f)
        val hRStart = ep(.61f, .78f)
        val hLEnd = ep(.45f, .49f)
        val hREnd = ep(.84f, .52f)
        val hL = hLStart.lerp(hLEnd, open)
        val hR = hRStart.lerp(hREnd, open)
        val proj = 1f - 0.14f * open
        return base.copy(
            handL = hL, handR = hR,
            elbowL = sh.lerp(hL, 0.5f).offset(0f, -.02f * open),
            elbowR = base.shoulderR.lerp(hR, 0.5f).offset(0f, -.02f * open),
            upperArmProjectionL = proj, forearmProjectionL = proj,
            upperArmProjectionR = proj, forearmProjectionR = proj,
            projectedArms = true,
            gripAngleL = 90f, gripAngleR = -90f,
        )
    }
    add(routine(
        "Seated_Bent-Over_Rear_Delt_Raise", smoothCycle(24) { rearDelt(it) },
        "Sit near the end of the bench and hinge forward with your chest above your thighs.",
        "Raise both arms straight out to the sides with a soft elbow bend, then lower slowly.",
        CoachEquipment.DUMBBELL_PAIR, CoachProp.BENCH, CoachView.THREE_QUARTER, 6f,
        support = CoachSupport(ep(.24f, .66f), ep(.50f, .66f)),
    ))
}

private fun curatedKettlebells(): List<CoachRoutine> = buildList {
    val stand = equipmentPose(hip = ep(.48f, .53f), upperL = 0f, foreL = 0f)

    // One-arm swing: working arm drives in a crisp arc while free arm counterbalances naturally.
    val swingPoses = smoothCycle(16) { t ->
        val hip = ep(.40f + .08f * t, .57f - .04f * t)
        val spine = 128f + 52f * t
        equipmentPose(
            hip = hip, spine = spine,
            upperL = -28f + 120f * t, foreL = -28f + 120f * t,
            upperR = -55f + 40f * t, foreR = -40f + 60f * t,
            kneeL = ep(.51f - .02f * t, .69f - .01f * t), ankleL = ep(.46f + .02f * t, .845f),
            kneeR = ep(.49f - .02f * t, .70f - .01f * t), ankleR = ep(.45f + .02f * t, .845f),
        )
    }
    add(routine(
        "One-Arm_Kettlebell_Swings", swingPoses,
        "Hinge at your hips with the kettlebell between your legs and your free arm back for balance.",
        "Drive your hips tall to float the bell forward to chest height; hinge again as it falls.",
        CoachEquipment.KETTLEBELL, CoachProp.NONE, seconds = 3.5f,
    ))

    // Tight circular halo around head kept strictly inside fixed arm reach.
    val front = equipmentPose(
        hip = ep(.50f, .51f), front = true,
        kneeL = ep(.45f, .676f), ankleL = ep(.45f, .842f),
        kneeR = ep(.55f, .676f), ankleR = ep(.55f, .842f),
    )
    val haloPoses = (0..24).map { i ->
        val angle = (i.toDouble() / 24.0) * 2.0 * PI + PI / 2.0
        val center = ep(.50f + (0.14 * cos(angle)).toFloat(), .21f + (0.13 * sin(angle)).toFloat())
        hands(front, center.offset(-.014f, 0f), center.offset(.014f, 0f)).copy(gripAngleL = 90f, gripAngleR = -90f)
    }
    add(routine(
        "Kettlebell_Halo", haloPoses,
        "Stand tall and hold the kettlebell by the horns in front of your face and chest.",
        "Circle smoothly around your head with bent elbows while keeping your ribs still.",
        CoachEquipment.KETTLEBELL, CoachProp.NONE, CoachView.FRONT, 8f,
    ))

    // Windmill authored directly with rotated front-view shoulders and left arm vertical overhead.
    val windPoses = smoothCycle(16) { t ->
        val hip = ep(.50f - .06f * t, .54f + .04f * t)
        val spine = 180f - 48f * t
        val rad = spine * PI / 180.0
        val sx = sin(rad).toFloat()
        val sy = cos(rad).toFloat()
        val mid = hip.offset(sx * BodyModel.TORSO, sy * BodyModel.TORSO)
        val shL = mid.offset(sy * BodyModel.SHOULDER_HALF, -sx * BodyModel.SHOULDER_HALF)
        val shR = mid.offset(-sy * BodyModel.SHOULDER_HALF, sx * BodyModel.SHOULDER_HALF)
        val rAngle = (10f * (1f - t)) * PI / 180.0
        val rDx = sin(rAngle).toFloat()
        val rDy = cos(rAngle).toFloat()
        equipmentPose(
            hip = hip, spine = spine, front = true,
            kneeL = ep(.36f + .01f * t, .71f), ankleL = ep(.34f, .85f),
            kneeR = ep(.63f + .01f * t, .71f), ankleR = ep(.66f, .85f),
        ).copy(
            shoulderL = shL, shoulderR = shR,
            elbowL = shL.offset(0f, -BodyModel.UPPER_ARM),
            handL = shL.offset(0f, -(BodyModel.UPPER_ARM + BodyModel.FOREARM)),
            elbowR = shR.offset(rDx * BodyModel.UPPER_ARM, rDy * BodyModel.UPPER_ARM),
            handR = shR.offset(rDx * (BodyModel.UPPER_ARM + BodyModel.FOREARM), rDy * (BodyModel.UPPER_ARM + BodyModel.FOREARM)),
        )
    }
    add(routine(
        "Kettlebell_Windmill", windPoses,
        "Hold the kettlebell locked out overhead with your left arm and set a wide stance.",
        "Push your hips back to the left and slide the free right hand down the leg while keeping the bell vertical.",
        CoachEquipment.KETTLEBELL, CoachProp.NONE, CoachView.FRONT, 8f,
    ))

    // Two-kettlebell thruster with upright front-view torso.
    val rack = equipmentPose(
        hip = ep(.50f, .54f), spine = 180f, front = true,
        upperL = -15f, foreL = -165f, upperR = 15f, foreR = 165f,
        kneeL = ep(.41f, .69f), ankleL = ep(.40f, .85f),
        kneeR = ep(.59f, .69f), ankleR = ep(.60f, .85f),
    )
    val squat = equipmentPose(
        hip = ep(.50f, .69f), spine = 180f, front = true,
        upperL = -15f, foreL = -165f, upperR = 15f, foreR = 165f,
        kneeL = ep(.36f, .76f), ankleL = ep(.39f, .85f),
        kneeR = ep(.64f, .76f), ankleR = ep(.61f, .85f),
    ).copy(thighProjectionL = 0.85f, thighProjectionR = 0.85f)
    val press = equipmentPose(
        hip = ep(.50f, .54f), spine = 180f, front = true,
        upperL = -174f, foreL = -176f, upperR = 174f, foreR = 176f,
        kneeL = rack.kneeL, ankleL = rack.ankleL,
        kneeR = rack.kneeR, ankleR = rack.ankleR,
    )
    add(routine(
        "Kettlebell_Thruster", listOf(rack, squat, rack, press, rack),
        "Rack two kettlebells at your shoulders and set your feet shoulder-width apart.",
        "Squat down smoothly, drive up through the legs, and press both kettlebells overhead.",
        CoachEquipment.KETTLEBELL_PAIR, CoachProp.NONE, CoachView.FRONT, 7f, continuous = false,
    ))

    // Wide-stance sumo high pull with upright torso and elbows flaring above the hands.
    val sumoLowBase = equipmentPose(
        hip = ep(.50f, .68f), spine = 180f, front = true,
        kneeL = ep(.30f, .76f), ankleL = ep(.26f, .85f),
        kneeR = ep(.70f, .76f), ankleR = ep(.74f, .85f),
    ).copy(thighProjectionL = 0.90f, thighProjectionR = 0.90f)
    val sumoLow = hands(sumoLowBase, ep(.485f, .71f), ep(.515f, .71f))
    val sumoHighBase = equipmentPose(
        hip = ep(.50f, .515f), spine = 180f, front = true,
        kneeL = ep(.34f, .685f), ankleL = ep(.26f, .85f),
        kneeR = ep(.66f, .685f), ankleR = ep(.74f, .85f),
    )
    val sumoHigh = sumoHighBase.copy(
        elbowL = ep(.32f, .24f), handL = ep(.485f, .33f),
        elbowR = ep(.68f, .24f), handR = ep(.515f, .33f),
    )
    add(rep(
        "Kettlebell_Sumo_High_Pull", sumoLow, sumoHigh,
        "Take a wide sumo stance and grip the kettlebell between your feet with both hands.",
        "Drive through your legs and pull the bell to your upper chest with elbows higher than your hands.",
        CoachEquipment.KETTLEBELL, CoachProp.NONE, CoachView.FRONT, continuous = false,
    ))

    // Turkish get-up (lunge style) with grounded transitions and left arm locked overhead.
    fun raised(p: CoachPose): CoachPose = hands(p, p.shoulderL.offset(0f, -.25f), p.handR)
    val tguSupine = raised(
        posture(ep(.48f, .81f), ep(.26f, .81f), ep(.25f, .83f), ep(.25f, .56f), ep(.61f, .70f), ep(.70f, .835f),
            elbowR = ep(.25f, .835f), handR = ep(.38f, .84f), kneeR = ep(.65f, .82f), ankleR = ep(.81f, .835f)),
    )
    val tguElbow = raised(
        posture(ep(.48f, .79f), ep(.29f, .69f), ep(.29f, .56f), ep(.29f, .44f), ep(.61f, .68f), ep(.70f, .835f),
            elbowR = ep(.26f, .815f), handR = ep(.13f, .835f), kneeR = ep(.65f, .81f), ankleR = ep(.81f, .835f)),
    )
    val tguHand = raised(
        posture(ep(.48f, .78f), ep(.34f, .62f), ep(.34f, .49f), ep(.34f, .37f), ep(.61f, .68f), ep(.70f, .835f),
            elbowR = ep(.28f, .73f), handR = ep(.23f, .84f), kneeR = ep(.65f, .81f), ankleR = ep(.81f, .835f)),
    )
    val tguBridge = raised(
        posture(ep(.47f, .68f), ep(.27f, .60f), ep(.27f, .47f), ep(.27f, .35f), ep(.62f, .66f), ep(.69f, .835f),
            elbowR = ep(.24f, .72f), handR = ep(.21f, .84f), kneeR = ep(.56f, .78f), ankleR = ep(.43f, .835f)),
    )
    val tguKneel = raised(
        posture(ep(.50f, .67f), ep(.50f, .45f), ep(.50f, .32f), ep(.50f, .20f), ep(.66f, .67f), ep(.66f, .835f),
            elbowR = ep(.54f, .56f), handR = ep(.57f, .67f), kneeR = ep(.45f, .83f), ankleR = ep(.30f, .83f)),
    )
    val tguTall = raised(stand.copy(pelvis = ep(.50f, .52f), shoulderL = ep(.508f, .30f), shoulderR = ep(.492f, .30f),
        neck = ep(.50f, .274f), head = ep(.50f, .199f), elbowR = ep(.52f, .42f), handR = ep(.54f, .55f),
        kneeL = ep(.51f, .688f), ankleL = ep(.51f, .838f), kneeR = ep(.49f, .688f), ankleR = ep(.49f, .838f)))
    add(routine(
        "Kettlebell_Turkish_Get-Up_Lunge_style",
        listOf(tguSupine, tguElbow, tguHand, tguBridge, tguKneel, tguTall, tguKneel, tguBridge, tguHand, tguElbow, tguSupine),
        "Lie on your back with one knee bent and the kettlebell locked out above that shoulder.",
        "Roll to your elbow, post the hand, lift hips to sweep into a half-kneel, stand, then reverse.",
        CoachEquipment.KETTLEBELL, CoachProp.MAT, seconds = 18f, continuous = false,
    ))
}

private fun curatedFloorAndBall(): List<CoachRoutine> = buildList {
    // Hip thrust with vertical shins at tabletop lockout.
    val hipLow = posture(ep(.48f, .78f), ep(.29f, .665f), ep(.40f, .71f), ep(.48f, .78f), ep(.66f, .685f), ep(.67f, .835f))
    val hipHigh = posture(ep(.50f, .63f), ep(.28f, .63f), ep(.39f, .63f), ep(.50f, .63f), ep(.66f, .67f), ep(.67f, .835f))
    add(rep(
        "Barbell_Hip_Thrust", hipLow, hipHigh,
        "Rest your upper back on a bench with feet planted under your knees and the padded bar across your hips.",
        "Drive the hips up until torso and thighs form a level line, then lower with control.",
        CoachEquipment.BARBELL, CoachProp.BENCH, support = CoachSupport(ep(.17f, .66f), ep(.35f, .66f)),
    ))

    // Ab roller with knees pivoting on a fixed mat spot (0.30, 0.835), wheel on floor (0.86f), hands on axle (y=0.818f).
    val abKnee = ep(.30f, .835f)
    val abAnkle = ep(.134f, .84f)
    val abPoses = smoothCycle(24) { t ->
        val thighDeg = 4f + 60f * t
        val thighRad = thighDeg * PI / 180.0
        val hip = abKnee.offset((BodyModel.THIGH * sin(thighRad)).toFloat(), -(BodyModel.THIGH * cos(thighRad)).toFloat())
        val spine = 108f + 1.5f * t
        val sh = polar(hip, BodyModel.TORSO, spine)
        val handX = .56f + .315f * t
        val hL = ep(handX, .818f)
        val hR = ep(handX - .012f, .818f)
        posture(
            hip, sh, sh.lerp(hL, 0.48f), hL, abKnee, abAnkle,
            elbowR = sh.lerp(hR, 0.48f), handR = hR,
            kneeR = abKnee.offset(-.006f), ankleR = abAnkle.offset(-.006f),
        )
    }
    add(routine(
        "Ab_Roller", abPoses,
        "Kneel on the mat with both hands gripping the ab roller directly under your shoulders.",
        "Roll forward as far as you can keep your trunk braced, then pull the wheel back under control.",
        prop = CoachProp.AB_ROLLER,
    ))

    // Centered V-sit Russian twist with minimal torso tilt and clear side-to-side hand sweep.
    fun twistPose(spine: Float, handX: Float, handY: Float): CoachPose {
        val base = equipmentPose(
            hip = ep(.50f, .75f), spine = spine, front = true,
            kneeL = ep(.40f, .67f), ankleL = ep(.38f, .835f),
            kneeR = ep(.60f, .67f), ankleR = ep(.62f, .835f),
        ).copy(thighProjectionL = 0.68f, thighProjectionR = 0.68f)
        val hL = ep(handX - .014f, handY)
        val hR = ep(handX + .014f, handY)
        return base.copy(
            handL = hL, handR = hR,
            elbowL = base.shoulderL.lerp(hL, 0.5f).offset(0f, .035f),
            elbowR = base.shoulderR.lerp(hR, 0.5f).offset(0f, .035f),
        )
    }
    add(routine(
        "Russian_Twist",
        listOf(twistPose(184f, .38f, .67f), twistPose(180f, .50f, .66f), twistPose(176f, .62f, .67f), twistPose(180f, .50f, .66f), twistPose(184f, .38f, .67f)),
        "Sit with knees bent, lean back slightly into a V-shape, and clasp your hands in front of you.",
        "Turn your rib cage and hands smoothly from side to side while keeping your hips steady.",
        view = CoachView.FRONT, continuous = false,
    ))

    // Flutter kicks lying prone on a flat bench, gripping the front edge while straight legs kick off the back.
    val fkHip = ep(.47f, .61f)
    val fkShoulder = ep(.69f, .61f)
    val kickA = posture(fkHip, fkShoulder, ep(.76f, .64f), ep(.82f, .66f), ep(.305f, .585f), ep(.145f, .56f),
        kneeR = ep(.305f, .635f), ankleR = ep(.145f, .66f))
        .copy(footL = ep(.075f, .605f), footR = ep(.075f, .705f))
    val kickB = kickA.copy(kneeL = kickA.kneeR, ankleL = kickA.ankleR, footL = kickA.footR,
        kneeR = kickA.kneeL, ankleR = kickA.ankleL, footR = kickA.footL)
    add(routine(
        "Flutter_Kicks", listOf(kickA, kickB, kickA),
        "Lie face down on a flat bench with your hips at the edge and hands gripping the front.",
        "Keep both legs long and alternate controlled up-and-down flutter kicks off the bench.",
        prop = CoachProp.BENCH, seconds = 3f, support = CoachSupport(ep(.45f, .65f), ep(.82f, .65f)),
    ))

    // Seated leg tucks on bench edge with hands locked to the bench.
    val tuckLong = posture(ep(.44f, .66f), ep(.32f, .475f), ep(.325f, .58f), ep(.33f, .67f), ep(.60f, .70f), ep(.76f, .74f))
    val tuckIn = posture(ep(.44f, .66f), ep(.43f, .44f), ep(.36f, .56f), ep(.33f, .67f), ep(.54f, .54f), ep(.66f, .66f))
    add(rep(
        "Seated_Leg_Tucks", tuckLong, tuckIn,
        "Sit on the edge of a bench, hold the sides beside your hips, and extend your legs.",
        "Bring your knees and chest toward each other, then extend smoothly back to the start.",
        prop = CoachProp.BENCH, support = CoachSupport(ep(.24f, .69f), ep(.50f, .69f)), continuous = false,
    ))

    // Step-up with planted left foot fixed flat on the STEP prop (x in 0.51..0.75, y = 0.735).
    val stepFootL = ep(.59f, .714f)
    val stepToeL = ep(.675f, .718f)
    val stepStart = equipmentPose(
        hip = ep(.41f, .53f), spine = 175f,
        upperL = 12f, foreL = 65f, upperR = -20f, foreR = 20f,
        kneeL = ep(.54f, .60f), ankleL = stepFootL,
        kneeR = ep(.40f, .69f), ankleR = ep(.39f, .838f),
    ).copy(footL = stepToeL)
    val stepTop = equipmentPose(
        hip = ep(.58f, .388f), spine = 180f,
        upperL = 35f, foreL = 125f, upperR = -30f, foreR = 25f,
        kneeL = ep(.59f, .55f), ankleL = stepFootL,
        kneeR = ep(.74f, .38f), ankleR = ep(.75f, .54f),
    ).copy(footL = stepToeL)
    add(rep(
        "Step-up_with_Knee_Raise", stepStart, stepTop,
        "Place one foot flat and fully on top of the low step.",
        "Drive through that foot to stand tall on the step and raise the opposite knee, then step down.",
        prop = CoachProp.STEP, continuous = false,
    ))

    // Stability ball routines: ball radius = 0.095f, floor = 0.86f -> center y = 0.765f, top surface y = 0.670f.
    fun ball(p: CoachPose, centerX: Float) = p.copy(propPoint = ep(centerX, .765f))
    val curlLong = ball(supine(hip = ep(.44f, .74f), upper = ep(.22f, .81f), knee = ep(.60f, .705f), ankle = ep(.76f, .67f)), .76f)
    val curlIn = ball(supine(hip = ep(.43f, .71f), upper = ep(.22f, .81f), knee = ep(.54f, .58f), ankle = ep(.64f, .67f)), .64f)
    add(rep(
        "Ball_Leg_Curl", curlLong, curlIn,
        "Lie on your back with both heels resting on top of the ball and lift your hips.",
        "Bend both knees to roll the ball toward you while keeping hips lifted, then extend back out.",
        prop = CoachProp.STABILITY_BALL, continuous = false,
    ))

    val crunchArch = ball(supine(hip = ep(.54f, .68f), upper = ep(.32f, .655f), knee = ep(.695f, .69f), ankle = ep(.72f, .838f), arms = FloorHands.CHEST), .44f)
    val crunchUp = ball(supine(hip = ep(.54f, .68f), upper = ep(.38f, .525f), knee = ep(.695f, .69f), ankle = ep(.72f, .838f), arms = FloorHands.CHEST), .44f)
    add(rep(
        "Exercise_Ball_Crunch", crunchArch, crunchUp,
        "Support your lower and middle back on the ball with feet planted and arms crossed on your chest.",
        "Curl your shoulders and rib cage upward while keeping your lower back pressed against the ball.",
        prop = CoachProp.STABILITY_BALL, continuous = false,
    ))

    val pullInPlank = ball(posture(ep(.51f, .62f), ep(.72f, .59f), ep(.73f, .715f), ep(.74f, .838f), ep(.35f, .65f), ep(.19f, .67f)), .20f)
    val pullInTuck = ball(posture(ep(.51f, .56f), ep(.72f, .59f), ep(.73f, .715f), ep(.74f, .838f), ep(.54f, .66f), ep(.40f, .67f)), .42f)
    add(rep(
        "Exercise_Ball_Pull-In", pullInPlank, pullInTuck,
        "Begin in a straight-arm plank with your lower shins resting on top of the ball.",
        "Tuck both knees under your trunk to roll the ball forward, then straighten back to the plank.",
        prop = CoachProp.STABILITY_BALL, continuous = false,
    ))

    // Physioball hip bridge: upper back on top of stationary ball, feet flat on floor, arms crossed on chest.
    val pbLow = ball(supine(hip = ep(.525f, .74f), upper = ep(.32f, .655f), knee = ep(.685f, .685f), ankle = ep(.72f, .838f), arms = FloorHands.CHEST), .32f)
    val pbHigh = ball(supine(hip = ep(.54f, .655f), upper = ep(.32f, .655f), knee = ep(.705f, .67f), ankle = ep(.72f, .838f), arms = FloorHands.CHEST), .32f)
    add(rep(
        "Physioball_Hip_Bridge", pbLow, pbHigh,
        "Rest your upper back on the ball with both feet planted flat on the floor and arms crossed on your chest.",
        "Drive through both heels to lift your hips into a level bridge, then lower with control.",
        prop = CoachProp.STABILITY_BALL, continuous = false,
    ))

    // Solo medicine ball chest pass against wall (wall x = 0.78, ball radius = 0.052 -> contact x = 0.728).
    val passStand = equipmentPose(
        hip = ep(.34f, .51f),
        kneeL = ep(.35f, .675f), ankleL = ep(.34f, .84f),
        kneeR = ep(.33f, .675f), ankleR = ep(.32f, .84f),
    )
    fun passHands(left: Vec2, right: Vec2 = left.offset(.006f, 0f)): CoachPose = passStand.copy(
        handL = left, handR = right,
        elbowL = solveTwoBone(passStand.shoulderL, left, BodyModel.UPPER_ARM, BodyModel.FOREARM, 1f),
        elbowR = solveTwoBone(passStand.shoulderR, right, BodyModel.UPPER_ARM, BodyModel.FOREARM, 1f),
    )
    val passChest = passHands(ep(.44f, .33f)).copy(propPoint = ep(.46f, .33f))
    val passPush = passHands(ep(.58f, .31f)).copy(propPoint = ep(.62f, .31f))
    val passWallHit = passHands(ep(.59f, .31f)).copy(propPoint = ep(.728f, .32f))
    val passCatch = passHands(ep(.58f, .31f)).copy(propPoint = ep(.61f, .31f))
    add(routine(
        "Medicine_Ball_Chest_Pass", listOf(passChest, passPush, passWallHit, passCatch, passChest),
        "Stand facing a sturdy wall holding a medicine ball at chest height with both hands.",
        "Extend both arms to pass the ball straight to the wall, then catch the rebound and reset.",
        CoachEquipment.MEDICINE_BALL, CoachProp.WALL, seconds = 5f, continuous = false,
    ))

    // Overhead slam with clear overhead lift, release, floor impact (y = 0.808f), bounce catch, and reset.
    val slamReady = hands(equipmentPose(hip = ep(.46f, .54f)), ep(.58f, .44f), ep(.59f, .44f)).copy(propPoint = ep(.59f, .44f))
    val slamAbove = hands(equipmentPose(hip = ep(.47f, .53f)), ep(.495f, .08f), ep(.505f, .08f)).copy(propPoint = ep(.50f, .078f))
    val slamBase = equipmentPose(
        hip = ep(.42f, .65f), spine = 130f,
        kneeL = ep(.55f, .72f), ankleL = ep(.48f, .84f),
        kneeR = ep(.54f, .73f), ankleR = ep(.47f, .84f),
    )
    val slamRelease = hands(slamBase, ep(.65f, .67f), ep(.658f, .67f)).copy(propPoint = ep(.66f, .70f))
    val slamImpact = slamRelease.copy(propPoint = ep(.67f, .808f))
    val slamCatch = hands(
        equipmentPose(hip = ep(.44f, .60f), spine = 150f, kneeL = ep(.53f, .70f), ankleL = ep(.48f, .84f), kneeR = ep(.52f, .71f), ankleR = ep(.47f, .84f)),
        ep(.64f, .58f), ep(.648f, .58f),
    ).copy(propPoint = ep(.65f, .61f))
    add(routine(
        "Overhead_Slam", listOf(slamReady, slamAbove, slamRelease, slamImpact, slamCatch, slamReady),
        "Hold a medicine ball overhead with clear floor space directly in front of you.",
        "Hinge and drive the ball down into the floor, catch the bounce, and reset overhead.",
        CoachEquipment.MEDICINE_BALL, CoachProp.NONE, seconds = 5f, continuous = false,
    ))
}

private fun curatedMobility(): List<CoachRoutine> = buildList {
    // Inchworm with feet planted at x = 0.26f, y = 0.838f as hands walk out to plank and back with straight arms.
    val iwStand = equipmentPose(
        hip = ep(.27f, .51f), spine = 180f,
        kneeL = ep(.27f, .675f), ankleL = ep(.26f, .838f),
        kneeR = ep(.265f, .675f), ankleR = ep(.255f, .838f),
    )
    val iwFold = posture(ep(.27f, .52f), ep(.36f, .70f), ep(.375f, .765f), ep(.38f, .84f), ep(.268f, .678f), ep(.26f, .838f))
    val iwMid = posture(ep(.39f, .57f), ep(.54f, .68f), ep(.562f, .755f), ep(.58f, .84f), ep(.328f, .704f), ep(.26f, .838f))
    val iwPlank = posture(ep(.51f, .67f), ep(.72f, .61f), ep(.742f, .722f), ep(.76f, .84f), ep(.388f, .755f), ep(.26f, .838f))
    add(routine(
        "Inchworm", listOf(iwStand, iwFold, iwMid, iwPlank, iwMid, iwFold, iwStand),
        "Stand tall with your feet planted and clear floor space in front of you.",
        "Fold to the floor, walk your hands forward into a plank, then walk back and stand.",
        seconds = 10f, continuous = false,
    ))

    // Standing hip circles: balancing on one leg with hand on wall, tracing a big circle with the raised knee.
    val hcBase = equipmentPose(
        hip = ep(.51f, .508f), spine = 180f, front = true,
        kneeR = ep(.56f, .674f), ankleR = ep(.56f, .84f),
    )
    val hcSupport = hands(hcBase, ep(.42f, .508f), ep(.78f, .42f))
    val hipCircles = (0..16).map { i ->
        val a = (i.toDouble() / 16.0) * 2.0 * PI
        val out = ((1.0 - cos(a)) / 2.0).toFloat()
        val kneeX = .45f - .14f * out
        val kneeY = .53f + (.09f * sin(a)).toFloat()
        val ankleX = kneeX + .01f
        val ankleY = kneeY + BodyModel.SHIN * 0.96f
        hcSupport.copy(
            kneeL = ep(kneeX, kneeY),
            ankleL = ep(ankleX, ankleY),
            footL = ep(ankleX - .02f, ankleY + .022f),
            thighProjectionL = 0.45f + 0.51f * out,
        )
    }
    add(routine(
        "Standing_Hip_Circles", hipCircles,
        "Stand on one leg with light support on the wall and raise the opposite knee to hip height.",
        "Open the hip smoothly to trace a controlled circle with the raised knee, then switch sides.",
        prop = CoachProp.WALL, view = CoachView.FRONT, seconds = 7f,
    ))

    // Wrist circles with arms extended straight out to the sides forming a T.
    val wcBase = equipmentPose(
        hip = ep(.50f, .51f), front = true,
        upperL = -90f, foreL = -90f, upperR = 90f, foreR = 90f,
        kneeL = ep(.45f, .676f), ankleL = ep(.45f, .842f),
        kneeR = ep(.55f, .676f), ankleR = ep(.55f, .842f),
    )
    val wcCenterL = wcBase.shoulderL.offset(-.2595f, 0f)
    val wcCenterR = wcBase.shoulderR.offset(.2595f, 0f)
    val wcElbowL = wcBase.shoulderL.offset(-BodyModel.UPPER_ARM, 0f)
    val wcElbowR = wcBase.shoulderR.offset(BodyModel.UPPER_ARM, 0f)
    val wristCircles = (0..16).map { i ->
        val deg = 360f * i / 16f
        val rad = deg * PI / 180.0
        val dy = (0.008 * sin(rad)).toFloat()
        val proj = 1f - 0.005f * (1f - cos(rad).toFloat())
        wcBase.copy(
            elbowL = wcElbowL, elbowR = wcElbowR,
            handL = wcCenterL.offset(0f, dy),
            handR = wcCenterR.offset(0f, -dy),
            forearmProjectionL = proj,
            forearmProjectionR = proj,
            gripAngleL = deg, gripAngleR = -deg,
        )
    }
    add(routine(
        "Wrist_Circles", wristCircles,
        "Stand tall and extend both arms straight out to your sides at shoulder height to form a T.",
        "Keep your elbows and arms still while rotating both wrists smoothly in circles.",
        prop = CoachProp.NONE, view = CoachView.FRONT, seconds = 5f,
    ))

    // Self-guided seated butterfly adductor/groin stretch (matches updated catalog instructions).
    val bfStart = equipmentPose(
        hip = ep(.50f, .74f), spine = 180f, front = true,
        kneeL = ep(.36f, .67f), ankleL = ep(.48f, .82f),
        kneeR = ep(.64f, .67f), ankleR = ep(.52f, .82f),
    ).copy(
        footL = ep(.495f, .835f), footR = ep(.505f, .835f),
        thighProjectionL = 0.64f, thighProjectionR = 0.64f,
    ).let { hands(it, ep(.46f, .79f), ep(.54f, .79f)) }
    val bfPeak = equipmentPose(
        hip = ep(.50f, .74f), spine = 180f, front = true,
        kneeL = ep(.30f, .79f), ankleL = ep(.48f, .82f),
        kneeR = ep(.70f, .79f), ankleR = ep(.52f, .82f),
    ).copy(
        footL = ep(.495f, .835f), footR = ep(.505f, .835f),
        thighProjectionL = 0.96f, thighProjectionR = 0.96f,
        chestExpansion = .014f,
    ).let { hands(it, ep(.46f, .79f), ep(.54f, .79f)) }
    add(rep(
        "Adductor_Groin", bfStart, bfPeak,
        "Sit upright on a mat with the soles of your feet together and hold your ankles lightly.",
        "Let both knees open gently toward the floor while breathing smoothly, then ease back up.",
        prop = CoachProp.MAT, view = CoachView.FRONT, seconds = 9f, continuous = false,
    ))

    // Chest and front of shoulder stretch using a lightweight broomstick/bodybar passed overhead and behind head.
    val poleBase = equipmentPose(
        hip = ep(.49f, .508f), spine = 180f,
        kneeL = ep(.50f, .674f), ankleL = ep(.50f, .84f),
        kneeR = ep(.48f, .674f), ankleR = ep(.48f, .84f),
    )
    val polePoses = smoothCycle(32) { t ->
        val angleDeg = 22f + 210f * t
        val hL = polar(poleBase.shoulderL, 0.24f, angleDeg).offset(-.024f, .01f)
        val hR = polar(poleBase.shoulderR, 0.24f, angleDeg).offset(.024f, -.01f)
        poleBase.copy(
            handL = hL, handR = hR,
            elbowL = poleBase.shoulderL.lerp(hL, 0.48f),
            elbowR = poleBase.shoulderR.lerp(hR, 0.48f),
            chestExpansion = .016f * t,
        )
    }
    add(routine(
        "Chest_And_Front_Of_Shoulder_Stretch", polePoses,
        "Stand tall holding a lightweight pole or broomstick with a wide grip in front of your thighs.",
        "Keep arms long as you lift the pole smoothly overhead and behind your head, then return.",
        CoachEquipment.POLE, CoachProp.NONE, CoachView.THREE_QUARTER, 9f,
    ))

    // Self-guided supine figure-four lying glute stretch (both hands stay clasped behind supporting thigh).
    val figStart = supine(knee = ep(.55f, .65f), ankle = ep(.71f, .69f))
        .copy(kneeR = ep(.65f, .73f), ankleR = ep(.55f, .65f), footR = ep(.50f, .62f))
        .let { hands(it, ep(.48f, .70f), ep(.47f, .70f)) }
    val figIn = figStart.copy(
        kneeL = ep(.45f, .65f), ankleL = ep(.60f, .66f),
        kneeR = ep(.55f, .72f), ankleR = ep(.45f, .65f), footR = ep(.40f, .62f),
    ).let { hands(it, ep(.44f, .67f), ep(.43f, .67f)) }
    add(rep(
        "Lying_Glute", figStart, figIn,
        "Lie on your back, cross one ankle over the opposite thigh, and clasp both hands behind that thigh.",
        "Draw the supporting thigh gently toward your chest while breathing steadily, then release.",
        seconds = 10f, continuous = false,
    ))

    // World's Greatest Stretch: 1) upright low lunge, 2) same-side elbow beside front foot, 3) straight-leg hamstring stretch with lifted toes.
    val wgsLunge = posture(
        ep(.52f, .67f), ep(.52f, .45f), ep(.54f, .57f), ep(.57f, .67f),
        ep(.688f, .67f), ep(.695f, .835f),
        elbowR = ep(.50f, .57f), handR = ep(.49f, .67f),
        kneeR = ep(.36f, .75f), ankleR = ep(.22f, .80f),
    ).copy(footL = ep(.78f, .85f), footR = ep(.25f, .85f))
    val wgsElbow = posture(
        ep(.47f, .70f), ep(.675f, .625f), ep(.683f, .75f), ep(.808f, .802f),
        ep(.66f, .69f), ep(.70f, .835f),
        elbowR = ep(.63f, .735f), handR = ep(.60f, .838f),
        kneeR = ep(.33f, .75f), ankleR = ep(.18f, .80f),
    ).copy(footL = ep(.785f, .85f), footR = ep(.21f, .85f))
    val wgsHamstring = posture(
        ep(.42f, .665f), ep(.615f, .60f), ep(.65f, .72f), ep(.68f, .838f),
        ep(.562f, .75f), ep(.705f, .835f),
        elbowR = ep(.625f, .72f), handR = ep(.64f, .838f),
        kneeR = ep(.31f, .76f), ankleR = ep(.19f, .835f),
    ).copy(footL = ep(.74f, .755f), footR = ep(.22f, .85f))
    add(routine(
        "Worlds_Greatest_Stretch",
        listOf(wgsLunge, wgsLunge, wgsElbow, wgsElbow, wgsHamstring, wgsHamstring, wgsLunge),
        "Begin in an upright low lunge with your front foot flat and back knee close to the mat.",
        "Lower the same-side elbow beside your front foot, then frame the foot and straighten your front leg with toes lifted.",
        seconds = 14f, continuous = false,
    ))
}
