package com.alderrhythm.app.coach

/** Shared seated, standing and supported poses for guided drills. */
internal object DrillPoses {
    private fun p(x: Float, y: Float) = Vec2(x, y)

    /** A side-view pose from the joints that matter; the body model supplies the bone lengths. */
    fun side(
        pelvis: Vec2, shoulder: Vec2, hand: Vec2, elbow: Vec2, knee: Vec2, ankle: Vec2,
        rightKnee: Vec2 = p(knee.x - .01f, knee.y), rightAnkle: Vec2 = p(ankle.x - .01f, ankle.y),
    ) = CoachPose(
        head = p(shoulder.x + (shoulder.x - pelvis.x) * .5f + .01f, shoulder.y + (shoulder.y - pelvis.y) * .5f),
        neck = p(shoulder.x + (shoulder.x - pelvis.x) * .18f, shoulder.y + (shoulder.y - pelvis.y) * .18f),
        shoulderL = shoulder, shoulderR = p(shoulder.x - .01f, shoulder.y + .004f),
        elbowL = elbow, elbowR = p(elbow.x - .01f, elbow.y),
        handL = hand, handR = p(hand.x - .01f, hand.y),
        pelvis = pelvis,
        kneeL = knee, kneeR = rightKnee,
        ankleL = ankle, ankleR = rightAnkle,
        footL = p(ankle.x + .08f, ankle.y + .018f), footR = p(rightAnkle.x + .08f, rightAnkle.y + .018f),
    )

    fun seat(hx: Float, hy: Float, ex: Float, ey: Float, dip: Float = 0f) =
        side(p(.43f, .61f), p(.43f, .39f), p(hx, hy), p(ex, ey + dip), p(.59f, .63f), p(.59f, .83f))
            .copy(shoulderElevation = -dip)

    fun stand(hx: Float, hy: Float, ex: Float, ey: Float, dip: Float = 0f, split: Boolean = false): CoachPose {
        val knee = if (split) p(.55f, .665f) else p(.485f, .67f)
        val ankle = if (split) p(.57f, .835f) else p(.475f, .835f)
        val pose = side(p(.47f, .51f), p(.48f, .295f), p(hx, hy), p(ex, ey), knee, ankle)
            .copy(shoulderElevation = -dip)
        return if (split) pose.copy(kneeR = p(.43f, .675f), ankleR = p(.37f, .83f), footR = p(.45f, .848f)) else pose
    }

    fun hinge(hx: Float, hy: Float, ex: Float, ey: Float) =
        side(p(.39f, .54f), p(.57f, .42f), p(hx, hy), p(ex, ey), p(.48f, .68f), p(.475f, .835f))

    fun curl(ax: Float, ay: Float) =
        side(p(.47f, .51f), p(.50f, .30f), p(.68f, .44f), p(.58f, .42f), p(.48f, .67f), p(ax, ay),
            rightKnee = p(.47f, .67f), rightAnkle = p(.46f, .835f))

    fun front(lhx: Float, lhy: Float, lex: Float, ley: Float, rhx: Float, rhy: Float, rex: Float, rey: Float) = CoachPose(
        head = p(.50f, .168f), neck = p(.50f, .243f),
        shoulderL = p(.415f, .282f), shoulderR = p(.585f, .282f),
        elbowL = p(lex, ley), elbowR = p(rex, rey), handL = p(lhx, lhy), handR = p(rhx, rhy),
        pelvis = p(.50f, .502f), kneeL = p(.439f, .668f), kneeR = p(.561f, .668f),
        ankleL = p(.432f, .83f), ankleR = p(.568f, .83f),
        footL = p(.408f, .853f), footR = p(.592f, .853f),
    )

    fun wideShift() = front(.46f,.45f,.36f,.51f,.54f,.45f,.63f,.51f).copy(
        head = p(.40f,.27f), neck = p(.40f,.34f), shoulderL = p(.32f,.38f), shoulderR = p(.48f,.38f),
        pelvis = p(.40f,.60f), kneeL = p(.31f,.69f), ankleL = p(.29f,.83f), footL = p(.26f,.85f),
        ankleR = p(.65f,.83f), footR = p(.68f,.85f),
    )
}
