package com.alderrhythm.app.coach

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * One adult body used for every pose. Lengths are in scene units, where the scene is a square and a
 * standing figure is about 0.71 tall: 7.5 heads, legs about half the height, arms reaching mid-thigh.
 *
 * The hand-keyed poses give the intent (where the pelvis, hands and feet go). [fit] keeps those targets
 * but rebuilds the limbs at the coach's fixed anatomical lengths. Seated front views may author a
 * shorter projected thigh to represent depth, rather than splaying a full-length thigh sideways.
 */
internal object BodyModel {
    const val TORSO = 0.22f        // shoulder line to pelvis
    const val NECK = 0.026f        // shoulder line to base of the skull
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

    internal data class Bends(val elbowL: Float, val elbowR: Float, val kneeL: Float, val kneeR: Float)

    private data class Roots(
        val shoulderL: Vec2,
        val shoulderR: Vec2,
        val hipL: Vec2,
        val hipR: Vec2,
    )

    /**
     * Pick the bend branch with the clearest authored joint for each limb. Keeping that branch for
     * the whole routine prevents the elbow or knee jumping to the opposite IK solution mid-rep.
     */
    fun bends(poses: List<CoachPose>, view: CoachView, tolerance: Float = .004f): Bends {
        val roots = poses.map { roots(it, view) }
        fun bend(default: Float, side: (CoachPose, Roots) -> Float): Float {
            val strongest = poses.indices.map { side(poses[it], roots[it]) }.maxByOrNull { abs(it) } ?: 0f
            return when {
                strongest > tolerance -> 1f
                strongest < -tolerance -> -1f
                else -> default
            }
        }
        return Bends(
            bend(-1f) { pose, root -> jointSide(root.shoulderL, pose.handL, pose.elbowL) },
            bend(if (view == CoachView.FRONT) 1f else -1f) { pose, root -> jointSide(root.shoulderR, pose.handR, pose.elbowR) },
            bend(if (view == CoachView.FRONT) -1f else 1f) { pose, root -> jointSide(root.hipL, pose.ankleL, pose.kneeL) },
            bend(1f) { pose, root -> jointSide(root.hipR, pose.ankleR, pose.kneeR) },
        )
    }

    private fun jointSide(root: Vec2, target: Vec2, joint: Vec2): Float {
        val axis = unit(target, root, Vec2(0f, 1f))
        return (joint.x - root.x) * axis.y - (joint.y - root.y) * axis.x
    }

    private fun roots(pose: CoachPose, view: CoachView): Roots {
        val pelvis = pose.pelvis
        val origMid = pose.shoulderL.lerp(pose.shoulderR, 0.5f)
        val spine = unit(origMid, pelvis, Vec2(0f, -1f))
        val mid = Vec2(pelvis.x + spine.x * TORSO, pelvis.y + spine.y * TORSO - pose.shoulderElevation)
        if (view == CoachView.FRONT) {
            val perp = Vec2(-spine.y, spine.x)
            return Roots(
                shoulderL = Vec2(mid.x - perp.x * SHOULDER_HALF, mid.y - perp.y * SHOULDER_HALF),
                shoulderR = Vec2(mid.x + perp.x * SHOULDER_HALF, mid.y + perp.y * SHOULDER_HALF),
                hipL = Vec2(pelvis.x - HIP_HALF, pelvis.y),
                hipR = Vec2(pelvis.x + HIP_HALF, pelvis.y),
            )
        }
        fun shoulder(landmark: Vec2): Vec2 {
            val offset = clampLen(landmark.x - origMid.x, landmark.y - origMid.y, 0.02f)
            return Vec2(mid.x + offset.x, mid.y + offset.y)
        }
        return Roots(shoulder(pose.shoulderL), shoulder(pose.shoulderR), pelvis, pelvis)
    }

    fun fit(pose: CoachPose, view: CoachView, bends: Bends): CoachPose {
        val (shoulderL, shoulderR, hipL, hipR) = roots(pose, view)
        val mid = shoulderL.lerp(shoulderR, 0.5f)
        val origMid = pose.shoulderL.lerp(pose.shoulderR, 0.5f)
        val spine = unit(origMid, pose.pelvis, Vec2(0f, -1f))
        val neckDir = unit(pose.neck, origMid, spine)
        val neck = Vec2(mid.x + neckDir.x * NECK, mid.y + pose.shoulderElevation + neckDir.y * NECK)
        val headDir = unit(pose.head, pose.neck, neckDir)
        val head = Vec2(neck.x + headDir.x * HEAD_CENTER, neck.y + headDir.y * HEAD_CENTER)

        // A forearm rotating into camera depth can cross the torso in projection. Its authored
        // branch changes where the projected forearm passes the elbow, rather than snapping across.
        val armBends = if (pose.projectedArms) BodyModel.bends(listOf(pose), view, 0f) else bends
        val (elbowL, handL) = limb(shoulderL, pose.handL, UPPER_ARM * pose.upperArmProjectionL.coerceIn(.1f,1f),
            FOREARM * pose.forearmProjectionL.coerceIn(.1f,1f), armBends.elbowL)
        val (elbowR, handR) = limb(shoulderR, pose.handR, UPPER_ARM * pose.upperArmProjectionR.coerceIn(.1f,1f), FOREARM * pose.forearmProjectionR.coerceIn(.1f,1f), armBends.elbowR)
        val (kneeL, ankleL) = limb(hipL, pose.ankleL, THIGH * pose.thighProjectionL.coerceIn(.1f, 1f), SHIN, bends.kneeL)
        val (kneeR, ankleR) = limb(hipR, pose.ankleR, THIGH * pose.thighProjectionR.coerceIn(.1f, 1f), SHIN, bends.kneeR)
        val front = view == CoachView.FRONT

        return pose.copy(
            head = head, neck = neck,
            shoulderL = shoulderL, shoulderR = shoulderR,
            elbowL = elbowL, elbowR = elbowR, handL = handL, handR = handR,
            kneeL = kneeL, kneeR = kneeR, ankleL = ankleL, ankleR = ankleR,
            footL = toe(ankleL, pose.ankleL, pose.footL, front), footR = toe(ankleR, pose.ankleR, pose.footR, front),
        )
    }

    /** Joint and end point of a two-bone limb with fixed bone lengths. */
    private fun limb(root: Vec2, target: Vec2, upper: Float, lower: Float, bend: Float): Pair<Vec2, Vec2> {
        val dx = target.x - root.x
        val dy = target.y - root.y
        val reach = upper + lower
        val raw = hypot(dx, dy)
        val dist = raw.coerceIn(0.01f, reach)
        val ux = if (raw > 1e-5f) dx / raw else 0f
        val uy = if (raw > 1e-5f) dy / raw else 1f
        val end = Vec2(root.x + ux * dist, root.y + uy * dist)
        val a = (upper * upper - lower * lower + dist * dist) / (2f * dist)
        val h = sqrt((upper * upper - a * a).coerceAtLeast(0f))
        val px = uy
        val py = -ux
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
