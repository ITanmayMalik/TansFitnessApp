package com.alderrhythm.app.coach

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * One adult body used for every pose. Lengths are in scene units, where the scene is a square and a
 * standing figure is about 0.71 tall: 7.5 heads, legs about half the height, arms reaching mid-thigh.
 *
 * The hand-keyed poses give the intent (where the pelvis, hands and feet go). [fit] keeps those targets
 * but rebuilds every bone at its fixed length, so limbs never stretch or shrink while the coach moves.
 */
internal object BodyModel {
    const val TORSO = 0.22f        // shoulder line to pelvis
    const val NECK = 0.040f        // shoulder line to base of the skull
    const val HEAD_CENTER = 0.075f // neck to centre of the head
    const val HEAD_RADIUS = 0.047f
    const val UPPER_ARM = 0.125f
    const val FOREARM = 0.135f     // elbow to the centre of the grip
    const val THIGH = 0.168f
    const val SHIN = 0.166f
    const val FOOT = 0.085f        // ankle to toe
    const val SHOULDER_HALF = 0.085f
    const val HIP_HALF = 0.048f

    const val ARM_REACH = UPPER_ARM + FOREARM
    const val LEG_REACH = THIGH + SHIN

    private const val SLACK = 0.002f

    fun fit(pose: CoachPose, view: CoachView): CoachPose {
        val pelvis = pose.pelvis
        val origMid = pose.shoulderL.lerp(pose.shoulderR, 0.5f)
        val spine = unit(origMid, pelvis, Vec2(0f, -1f)) // pelvis -> shoulders
        val mid = Vec2(pelvis.x + spine.x * TORSO, pelvis.y + spine.y * TORSO)

        val front = view == CoachView.FRONT
        val perp = Vec2(-spine.y, spine.x)
        val shoulderL: Vec2
        val shoulderR: Vec2
        if (front) {
            shoulderL = Vec2(mid.x - perp.x * SHOULDER_HALF, mid.y - perp.y * SHOULDER_HALF)
            shoulderR = Vec2(mid.x + perp.x * SHOULDER_HALF, mid.y + perp.y * SHOULDER_HALF)
        } else {
            shoulderL = Vec2(mid.x + clampLen(pose.shoulderL.x - origMid.x, pose.shoulderL.y - origMid.y, 0.02f).x,
                mid.y + clampLen(pose.shoulderL.x - origMid.x, pose.shoulderL.y - origMid.y, 0.02f).y)
            shoulderR = Vec2(mid.x + clampLen(pose.shoulderR.x - origMid.x, pose.shoulderR.y - origMid.y, 0.02f).x,
                mid.y + clampLen(pose.shoulderR.x - origMid.x, pose.shoulderR.y - origMid.y, 0.02f).y)
        }

        val neckDir = unit(pose.neck, origMid, spine)
        val neck = Vec2(mid.x + neckDir.x * NECK, mid.y + neckDir.y * NECK)
        val headDir = unit(pose.head, pose.neck, neckDir)
        val head = Vec2(neck.x + headDir.x * HEAD_CENTER, neck.y + headDir.y * HEAD_CENTER)

        val hipL: Vec2
        val hipR: Vec2
        if (front) {
            hipL = Vec2(pelvis.x - HIP_HALF, pelvis.y)
            hipR = Vec2(pelvis.x + HIP_HALF, pelvis.y)
        } else {
            hipL = pelvis
            hipR = pelvis
        }

        val armBend = if (front) floatArrayOf(-1f, 1f) else floatArrayOf(-1f, -1f)
        val (elbowL, handL) = limb(shoulderL, pose.handL, pose.elbowL, UPPER_ARM, FOREARM, armBend[0])
        val (elbowR, handR) = limb(shoulderR, pose.handR, pose.elbowR, UPPER_ARM, FOREARM, armBend[1])
        val (kneeL, ankleL) = limb(hipL, pose.ankleL, pose.kneeL, THIGH, SHIN, 1f)
        val (kneeR, ankleR) = limb(hipR, pose.ankleR, pose.kneeR, THIGH, SHIN, 1f)

        return pose.copy(
            head = head, neck = neck,
            shoulderL = shoulderL, shoulderR = shoulderR,
            elbowL = elbowL, elbowR = elbowR, handL = handL, handR = handR,
            pelvis = pelvis,
            kneeL = kneeL, kneeR = kneeR, ankleL = ankleL, ankleR = ankleR,
            footL = toe(ankleL, pose.ankleL, pose.footL, front), footR = toe(ankleR, pose.ankleR, pose.footR, front),
        )
    }

    /** Joint and end point of a two-bone limb with fixed bone lengths. */
    private fun limb(root: Vec2, target: Vec2, authoredJoint: Vec2, upper: Float, lower: Float, defaultBend: Float): Pair<Vec2, Vec2> {
        val dx = target.x - root.x
        val dy = target.y - root.y
        val reach = upper + lower - SLACK
        val raw = hypot(dx, dy)
        val dist = raw.coerceIn(0.01f, reach)
        val ux = if (raw > 1e-5f) dx / raw else 0f
        val uy = if (raw > 1e-5f) dy / raw else 1f
        val end = Vec2(root.x + ux * dist, root.y + uy * dist)
        val a = (upper * upper - lower * lower + dist * dist) / (2f * dist)
        val h = sqrt((upper * upper - a * a).coerceAtLeast(0f))
        val px = uy
        val py = -ux
        val side = (authoredJoint.x - root.x) * px + (authoredJoint.y - root.y) * py
        val bend = if (abs(side) > 0.004f) (if (side > 0f) 1f else -1f) else defaultBend
        val joint = Vec2(root.x + ux * a + px * h * bend, root.y + uy * a + py * h * bend)
        return joint to end
    }

    private fun toe(ankle: Vec2, authoredAnkle: Vec2, authoredToe: Vec2, front: Boolean): Vec2 {
        // Seen from the front a foot points at the viewer, so keep the authored (foreshortened) offset.
        if (front) return Vec2(ankle.x + authoredToe.x - authoredAnkle.x, ankle.y + authoredToe.y - authoredAnkle.y)
        val d = unit(authoredToe, authoredAnkle, Vec2(1f, 0f))
        return Vec2(ankle.x + d.x * FOOT, ankle.y + d.y * FOOT)
    }

    /** Unit vector from [from] to [to]; [fallback] when they coincide. */
    private fun unit(to: Vec2, from: Vec2, fallback: Vec2): Vec2 {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val len = hypot(dx, dy)
        return if (len < 1e-5f) fallback else Vec2(dx / len, dy / len)
    }

    private fun clampLen(x: Float, y: Float, max: Float): Vec2 {
        val len = hypot(x, y)
        return if (len <= max || len < 1e-6f) Vec2(x, y) else Vec2(x / len * max, y / len * max)
    }
}
