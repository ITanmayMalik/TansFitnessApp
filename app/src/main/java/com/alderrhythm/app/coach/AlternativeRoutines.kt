package com.alderrhythm.app.coach

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun at(x: Float, y: Float) = Vec2(x, y)

private fun demo(
    id: String, title: String, setup: String, cue: String, poses: List<CoachPose>,
    prop: CoachProp = CoachProp.NONE, view: CoachView = CoachView.SIDE, seconds: Float = 5f, support: CoachSupport? = null,
): CoachRoutine = equipRoutine(id, CoachEquipment.NONE, poses, setup, cue, view, support, seconds).copy(
    title = title, prop = if (support != null) CoachProp.BENCH else prop, accessibilityDescription = "$title. $setup $cue",
)

private fun CoachPose.otherSide() = copy(
    elbowL = elbowR, elbowR = elbowL, handL = handR, handR = handL,
    kneeL = kneeR, kneeR = kneeL, ankleL = ankleR, ankleR = ankleL, footL = footR, footR = footL,
)

/** Animated demos for the exercises that give every movement enough alternatives. */
internal fun alternativeRoutines(): List<CoachRoutine> {
    // Kneeling push-up: the body turns around the knees while the hands stay put.
    fun kneeling(hip: Vec2, shoulder: Vec2, elbow: Vec2) =
        posture(hip, shoulder, elbow, at(.715f, .846f), at(.36f, .815f), at(.20f, .79f))
            .copy(footL = at(.13f, .75f), footR = at(.125f, .755f))
    val wallStart = posture(at(.47f, .56f), at(.535f, .39f), at(.65f, .42f), at(.76f, .43f), at(.41f, .70f), at(.35f, .84f))
    val wallClose = posture(at(.51f, .57f), at(.605f, .41f), at(.64f, .53f), at(.76f, .43f), at(.445f, .71f), at(.35f, .84f))
    val tap = wallStart.copy(elbowL = at(.635f, .485f), handL = at(.555f, .41f))

    fun faceDown(elbowL: Vec2, handL: Vec2, elbowR: Vec2, handR: Vec2) =
        posture(at(.46f, .811f), at(.68f, .811f), elbowL, handL, at(.295f, .817f), at(.134f, .823f), elbowR, handR)
            .copy(footL = at(.06f, .84f), footR = at(.055f, .835f))

    fun front(
        x: Float = .5f, elbowL: Vec2 = at(x - .10f, .407f), handL: Vec2 = at(x - .106f, .544f),
        elbowR: Vec2 = at(x + .10f, .407f), handR: Vec2 = at(x + .106f, .544f),
        ankleL: Float = x - .056f, ankleR: Float = x + .056f, hipY: Float = .51f,
    ) = posture(at(x, hipY), at(x, hipY - .22f), elbowL, handL, at((x - .056f + ankleL) / 2, .667f), at(ankleL, .833f),
        elbowR, handR, at((x + .056f + ankleR) / 2, .667f), at(ankleR, .833f), front = true)

    fun side(elbow: Vec2 = at(.49f, .41f), hand: Vec2 = at(.51f, .54f)) =
        posture(at(.48f, .51f), at(.49f, .29f), elbow, hand, at(.485f, .67f), at(.48f, .833f))
    val counter = side(at(.58f, .42f), at(.686f, .536f))

    fun againstWall(hipY: Float, kneeX: Float, kneeY: Float) =
        posture(at(.70f, hipY), at(.70f, hipY - .22f), at(.68f, hipY - .10f), at(.64f, hipY + .02f),
            at(kneeX, kneeY), at(.54f, .833f)).copy(footL = at(.46f, .853f), footR = at(.455f, .853f))

    val sideLying = posture(at(.48f, .79f), at(.27f, .79f), at(.16f, .74f), at(.19f, .80f), at(.635f, .775f), at(.735f, .835f),
        elbowR = at(.36f, .72f), handR = at(.42f, .82f))
    val bent = supine()
    val tabletop = supine(knee = at(.495f, .637f), ankle = at(.656f, .646f))
    val oneToe = tabletop.copy(kneeL = at(.61f, .69f), ankleL = at(.70f, .826f), footL = at(.78f, .846f))
    val oneLong = bent.copy(kneeL = at(.646f, .809f), ankleL = at(.81f, .82f), footL = at(.86f, .76f))

    val kneePlank = posture(at(.49f, .76f), at(.70f, .695f), at(.70f, .82f), at(.835f, .82f), at(.33f, .81f), at(.165f, .81f))
        .copy(footL = at(.09f, .83f), footR = at(.085f, .825f), chestExpansion = .004f)
    fun kneeSide(hip: Vec2) = posture(hip, at(.646f, .705f), at(.633f, .828f), at(.761f, .836f), at(.32f, .81f), at(.17f, .82f),
        elbowR = at(.545f, .65f), handR = at(.48f, hip.y - .05f)).copy(footL = at(.10f, .83f), footR = at(.095f, .825f))

    fun step(ankleL: Vec2, ankleR: Vec2) = side().copy(
        ankleL = ankleL, ankleR = ankleR,
        kneeL = at((.48f + ankleL.x) / 2 + .02f, ankleL.y - .16f), kneeR = at((.48f + ankleR.x) / 2 + .02f, ankleR.y - .16f),
        footL = at(ankleL.x + .08f, ankleL.y + .02f), footR = at(ankleR.x + .08f, ankleR.y + .02f),
    )
    val leftAhead = step(at(.54f, .833f), at(.43f, .833f))
    val passing = step(at(.50f, .833f), at(.51f, .79f))

    val kneeUp = side().copy(kneeL = at(.635f, .50f), ankleL = at(.62f, .66f), footL = at(.70f, .68f))
    val backLeg = counter.copy(kneeL = at(.405f, .66f), ankleL = at(.31f, .795f), footL = at(.36f, .855f))

    fun swing(degrees: Float): CoachPose {
        val angle = degrees * PI / 180
        fun down(length: Float) = at(.48f + (length * sin(angle)).toFloat(), .51f + (length * cos(angle)).toFloat())
        val ankle = down(.334f)
        return side().copy(kneeL = down(.168f), ankleL = ankle, footL = at(ankle.x + .075f, ankle.y + .01f - degrees * .001f),
            elbowR = at(.39f, .39f), handR = at(.30f, .44f))
    }
    val heelAhead = side().copy(kneeL = at(.565f, .665f), ankleL = at(.665f, .815f), footL = at(.715f, .755f))
    fun rolled(dx: Float, dy: Float) = side().let {
        fun Vec2.by(k: Float) = at(x + dx * k, y + dy * k)
        it.copy(shoulderL = it.shoulderL.by(1f), shoulderR = it.shoulderR.by(1f), elbowL = it.elbowL.by(1.4f), elbowR = it.elbowR.by(1.4f),
            handL = it.handL.by(1.2f), handR = it.handR.by(1.2f))
    }
    val armsUpL = at(.40f, .165f)
    val armsUpR = at(.60f, .165f)
    fun jack(left: Float, right: Float) = front(elbowL = armsUpL, handL = at(.46f, .06f), elbowR = armsUpR, handR = at(.54f, .06f),
        ankleL = left, ankleR = right, hipY = .522f)
    fun halfJack(left: Float, right: Float) = front(elbowL = at(.29f, .29f), handL = at(.165f, .285f),
        elbowR = at(.71f, .29f), handR = at(.835f, .285f), ankleL = left, ankleR = right, hipY = .514f)

    return listOf(
        demo("knee-pushup", "Knee push-up", "Kneel with your hands under your shoulders.",
            "Lower your chest, then press away in one straight line from head to knees.",
            listOf(kneeling(at(.495f, .715f), at(.672f, .585f), at(.70f, .715f)),
                kneeling(at(.526f, .787f), at(.742f, .755f), at(.655f, .745f)),
                kneeling(at(.495f, .715f), at(.672f, .585f), at(.70f, .715f))), CoachProp.MAT),
        demo("close-wall-press", "Close-grip wall push-up", "Place your hands close together on the wall.",
            "Keep your elbows near your ribs as you bend them, then press away.", listOf(wallStart, wallClose, wallStart), CoachProp.WALL),
        demo("wall-shoulder-tap", "Wall shoulder taps", "Lean on the wall with straight arms.",
            "Tap the opposite shoulder without twisting, then switch hands.",
            listOf(wallStart, tap, wallStart, tap.otherSide(), wallStart), CoachProp.WALL),
        demo("prone-y", "Prone Y raise", "Lie face down with your arms overhead in a Y.", "Lift both arms slightly without shrugging.",
            listOf(faceDown(at(.80f, .82f), at(.92f, .83f), at(.79f, .815f), at(.905f, .825f)),
                faceDown(at(.79f, .75f), at(.905f, .69f), at(.78f, .745f), at(.89f, .685f)),
                faceDown(at(.80f, .82f), at(.92f, .83f), at(.79f, .815f), at(.905f, .825f))), CoachProp.MAT),
        demo("prone-t", "Prone T raise", "Lie face down with your arms out to the sides.", "Squeeze your shoulder blades and lift both arms slightly.",
            listOf(faceDown(at(.57f, .825f), at(.45f, .835f), at(.79f, .82f), at(.91f, .83f)),
                faceDown(at(.575f, .755f), at(.465f, .70f), at(.785f, .755f), at(.895f, .70f)),
                faceDown(at(.57f, .825f), at(.45f, .835f), at(.79f, .82f), at(.91f, .83f))), CoachProp.MAT),
        demo("wall-angel", "Wall angels", "Stand with your back on a wall and your arms bent.", "Slide your arms up as far as is comfortable, then down.",
            listOf(front(elbowL = at(.29f, .31f), handL = at(.275f, .18f), elbowR = at(.71f, .31f), handR = at(.725f, .18f)),
                front(elbowL = at(.335f, .185f), handL = at(.39f, .065f), elbowR = at(.665f, .185f), handR = at(.61f, .065f)),
                front(elbowL = at(.29f, .31f), handL = at(.275f, .18f), elbowR = at(.71f, .31f), handR = at(.725f, .18f))),
            view = CoachView.FRONT, seconds = 6f),
        demo("shoulder-blade-squeeze", "Shoulder blade squeeze", "Stand tall with relaxed arms.", "Draw your shoulder blades back and down, then let go slowly.",
            listOf(side(at(.52f, .41f), at(.60f, .50f)), side(at(.41f, .39f), at(.50f, .47f)).copy(chestExpansion = .03f),
                side(at(.52f, .41f), at(.60f, .50f)))),
        demo("wall-sit", "Wall sit", "Lean your back on a wall with your feet forward.", "Slide down, hold for two breaths, then slide up.",
            listOf(againstWall(.545f, .63f, .69f), againstWall(.645f, .54f, .667f), againstWall(.645f, .54f, .667f), againstWall(.545f, .63f, .69f)),
            seconds = 7f),
        demo("clamshell", "Clamshell", "Lie on your side with your knees bent and feet together.", "Lift your top knee without rolling your hips back.",
            listOf(sideLying, sideLying.copy(kneeL = at(.60f, .67f), ankleL = at(.725f, .775f)), sideLying), CoachProp.MAT),
        demo("toe-taps", "Lying toe taps", "Lie on your back with your knees over your hips.", "Lower one foot to tap the floor, then switch sides.",
            listOf(tabletop, oneToe, tabletop, oneToe.otherSide(), tabletop), CoachProp.MAT, seconds = 6f),
        demo("heel-slide", "Lying heel slides", "Lie on your back with your knees bent.", "Slide one heel away until your leg is long, then draw it back.",
            listOf(bent, oneLong, bent, oneLong.otherSide(), bent), CoachProp.MAT, seconds = 7f),
        demo("knee-plank", "Knee plank", "Rest on your forearms and knees.", "Hold a straight line from head to knees and breathe steadily.",
            listOf(kneePlank, kneePlank.copy(pelvis = at(.49f, .748f), chestExpansion = .03f), kneePlank), CoachProp.MAT),
        demo("knee-side-plank", "Knee side plank", "Lie on your side with your knees bent and your elbow under your shoulder.",
            "Lift your hips into a straight line and hold.",
            listOf(kneeSide(at(.47f, .795f)), kneeSide(at(.48f, .755f)), kneeSide(at(.48f, .755f)), kneeSide(at(.47f, .795f))), CoachProp.MAT, seconds = 6f),
        demo("heel-toe-walk", "Heel-to-toe walk", "Stand tall beside a counter.", "Place one heel right in front of the other toes with each step.",
            listOf(leftAhead, passing, leftAhead.otherSide(), passing.otherSide(), leftAhead), seconds = 6f),
        demo("standing-back-leg", "Standing back leg raise", "Hold a sturdy counter lightly.", "Lift one straight leg behind you while you stay tall.",
            listOf(counter, backLeg, counter), CoachProp.COUNTER),
        demo("standing-knee-lift", "Slow standing knee lift", "Stand tall beside a support.", "Lift one knee, pause for a breath, then switch sides.",
            listOf(side(), kneeUp, side(), kneeUp.otherSide(), side()), seconds = 7f),
        demo("step-touch", "Side step touch", "Stand with your feet together.", "Step to one side, bring your feet together, then step back.",
            listOf(front(x = .43f), front(x = .50f, ankleL = .374f, ankleR = .63f, hipY = .522f), front(x = .57f),
                front(x = .50f, ankleL = .37f, ankleR = .626f, hipY = .522f), front(x = .43f)), view = CoachView.FRONT, seconds = 3.2f),
        demo("low-impact-jack", "Low-impact jacks", "Stand tall with your feet under your hips.", "Step one foot out as your arms go up, then switch sides.",
            listOf(front(), halfJack(.387f, .556f), jack(.33f, .556f), halfJack(.387f, .556f), front(),
                halfJack(.444f, .613f), jack(.444f, .67f), halfJack(.444f, .613f), front()), view = CoachView.FRONT, seconds = 3.6f),
        demo("open-book", "Open book rotation", "Lie on your side with your arms together in front of you.",
            "Open your top arm toward the floor behind you, then return.",
            listOf(sideLying.copy(elbowL = at(.37f, .72f), handL = at(.44f, .80f)),
                sideLying.copy(elbowL = at(.28f, .66f), handL = at(.29f, .53f)),
                sideLying.copy(elbowL = at(.17f, .72f), handL = at(.06f, .775f)),
                sideLying.copy(elbowL = at(.28f, .66f), handL = at(.29f, .53f)),
                sideLying.copy(elbowL = at(.37f, .72f), handL = at(.44f, .80f))), CoachProp.MAT, seconds = 7f),
        demo("leg-swing", "Standing leg swings", "Hold a sturdy support lightly.", "Swing one leg gently forward and back while you stay tall.",
            listOf(swing(-28f), swing(36f), swing(-28f)), seconds = 3.4f, support = CoachSupport(at(.16f, .46f), at(.30f, .46f))),
        demo("toe-raise", "Standing toe raises", "Hold a sturdy counter lightly with your heels down.", "Lift your toes, pause, then lower them slowly.",
            listOf(counter, counter.copy(footL = at(.55f, .795f), footR = at(.542f, .797f)), counter), CoachProp.COUNTER, seconds = 4f),
        demo("heel-dig", "Alternating heel digs", "Stand tall with soft knees.", "Tap one heel in front of you, then switch sides.",
            listOf(side(), heelAhead, side(), heelAhead.otherSide(), side()), seconds = 3.2f),
        demo("shoulder-roll", "Standing shoulder rolls", "Stand tall with relaxed arms.", "Roll your shoulders up, back and down in slow circles.",
            listOf(rolled(.02f, 0f), rolled(0f, -.028f), rolled(-.03f, 0f), rolled(0f, .012f), rolled(.02f, 0f))),
        demo("pelvic-tilt", "Standing pelvic tilt", "Stand with soft knees and your back on a wall.", "Gently flatten your lower back, then let it go.",
            listOf(side(), side().copy(pelvis = at(.515f, .515f), kneeL = at(.52f, .675f), kneeR = at(.512f, .675f)), side())),
        demo("neck-turn", "Gentle neck turns", "Stand tall and look straight ahead.", "Turn your head slowly to one side, then the other.",
            listOf(front(), front().let { it.copy(head = at(it.head.x - .035f, it.head.y + .006f)) }, front(),
                front().let { it.copy(head = at(it.head.x + .035f, it.head.y + .006f)) }, front()), view = CoachView.FRONT, seconds = 7f),
    )
}
