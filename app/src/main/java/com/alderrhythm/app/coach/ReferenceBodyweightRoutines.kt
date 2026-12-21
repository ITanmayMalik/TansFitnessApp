package com.alderrhythm.app.coach

/** Explicitly authored reference motions. No name-based approximation is selected here. */
internal fun extendedBodyweightRoutines(): List<CoachRoutine> =
    referenceFloorRoutines() + referenceStandingRoutines() + referenceMobilityRoutines() + referenceSupportRoutines() + referenceAdditionalMobilityRoutines()

private data class Phase(val at: Float, val cue: String, val pose: CoachPose)

private fun sequence(
    id: String,
    title: String,
    setup: String,
    phases: List<Phase>,
    seconds: Float = 5f,
    prop: CoachProp = CoachProp.NONE,
    view: CoachView = CoachView.SIDE,
) = CoachRoutine(
    exerciseId = id, title = title, view = view, prop = prop, equipment = CoachEquipment.NONE,
    cycleSeconds = seconds,
    keyframes = phases.map { CoachKeyframe(it.at, it.cue, it.cue, BreathPhase.STEADY, it.pose) },
    formChecklist = listOf(setup, phases[1].cue),
    accessibilityDescription = "$title. $setup " + phases[1].cue,
)

private fun rep(
    id: String,
    title: String,
    start: CoachPose,
    peak: CoachPose,
    setup: String,
    cue: String,
    prop: CoachProp = CoachProp.MAT,
    view: CoachView = CoachView.SIDE,
    seconds: Float = 5f,
    hold: Boolean = false,
): CoachRoutine {
    val enter = if (hold) .26f else .43f
    val leave = if (hold) .77f else .57f
    return sequence(id, title, setup, listOf(
        Phase(0f, setup, start), Phase(enter, cue, peak),
        Phase(leave, if (hold) "Hold and breathe" else cue, peak),
        Phase(1f, "Return with control", start),
    ), seconds, prop, view)
}

private fun v(x: Float, y: Float) = Vec2(x, y)
private fun Vec2.moved(x: Float = 0f, y: Float = 0f) = Vec2(this.x + x, this.y + y)
private fun toe(ankle: Vec2) = ankle.moved(.08f, .02f)

internal fun posture(
    hip: Vec2,
    shoulder: Vec2,
    elbowL: Vec2,
    handL: Vec2,
    kneeL: Vec2,
    ankleL: Vec2,
    elbowR: Vec2 = elbowL.moved(x = -.012f),
    handR: Vec2 = handL.moved(x = -.012f),
    kneeR: Vec2 = kneeL.moved(x = -.008f),
    ankleR: Vec2 = ankleL.moved(x = -.008f),
    front: Boolean = false,
): CoachPose {
    val shoulderL = if (front) shoulder.moved(x = -.085f) else shoulder.moved(x = .008f)
    val shoulderR = if (front) shoulder.moved(x = .085f) else shoulder.moved(x = -.008f)
    val neck = shoulder.moved(x = (shoulder.x - hip.x) * .135f, y = (shoulder.y - hip.y) * .135f)
    val head = neck.moved(x = (shoulder.x - hip.x) * .30f, y = (shoulder.y - hip.y) * .30f)
    return CoachPose(head, neck, shoulderL, shoulderR, elbowL, elbowR, handL, handR, hip,
        kneeL, kneeR, ankleL, ankleR,
        if (front) ankleL.moved(-.035f, .025f) else toe(ankleL),
        if (front) ankleR.moved(.035f, .025f) else toe(ankleR))
}

internal enum class FloorHands { SIDES, HEAD, OVERHEAD, CHEST, REACH }

internal fun supine(
    hip: Vec2 = v(.48f, .80f),
    upper: Vec2 = v(.26f, .80f),
    knee: Vec2 = v(.61f, .70f),
    ankle: Vec2 = v(.70f, .826f),
    arms: FloorHands = FloorHands.SIDES,
    hand: Vec2? = null,
): CoachPose {
    val (elbow, grip) = when (arms) {
        FloorHands.SIDES -> v(.38f, .823f) to v(.51f, .833f)
        FloorHands.HEAD -> upper.moved(-.015f, -.12f) to upper.moved(-.067f, -.03f)
        FloorHands.OVERHEAD -> upper.moved(-.10f, -.045f) to upper.moved(-.228f, -.08f)
        FloorHands.CHEST -> upper.moved(.10f, -.06f) to upper.moved(.04f, -.09f)
        FloorHands.REACH -> upper.moved(.10f, -.08f) to (hand ?: upper.moved(.188f, -.16f))
    }
    return posture(hip, upper, elbow, grip, knee, ankle)
}

private fun quadruped(
    hip: Vec2 = v(.39f, .64f),
    shoulder: Vec2 = v(.61f, .61f),
    knee: Vec2 = v(.40f, .807f),
    ankle: Vec2 = v(.25f, .836f),
    hands: Vec2 = v(.64f, .846f),
): CoachPose = posture(hip, shoulder, v(.62f, .74f), hands, knee, ankle).copy(
    head = shoulder.moved(.083f, -.042f), neck = shoulder.moved(.027f, -.013f),
    footL = ankle.moved(-.07f, .018f), footR = ankle.moved(-.08f, .014f),
)

private fun prone(
    hip: Vec2 = v(.48f, .63f),
    shoulder: Vec2 = v(.69f, .59f),
    hand: Vec2 = v(.70f, .846f),
    elbow: Vec2 = v(.69f, .722f),
    knee: Vec2 = v(.33f, .69f),
    ankle: Vec2 = v(.22f, .814f),
) = posture(hip, shoulder, elbow, hand, knee, ankle).copy(
    head = shoulder.moved(.09f, -.036f), neck = shoulder.moved(.024f, -.011f),
    footL = ankle.moved(-.037f, .075f), footR = ankle.moved(-.055f, .068f),
)

private fun referenceFloorRoutines(): List<CoachRoutine> = buildList {
    val longLegs = supine(knee = v(.646f, .809f), ankle = v(.81f, .82f))
    val tabletop = supine(knee = v(.495f, .637f), ankle = v(.656f, .646f))
    val kneesIn = supine(knee = v(.415f, .646f), ankle = v(.559f, .667f))
    val hipCurl = supine(hip = v(.466f, .748f), upper = v(.253f, .805f),
        knee = v(.360f, .619f), ankle = v(.513f, .638f))
    add(rep("Crunches", "Crunches", supine(arms = FloorHands.HEAD),
        supine(upper = v(.278f, .722f), arms = FloorHands.HEAD),
        "Plant your feet and rest your fingertips lightly beside your head.",
        "Curl your shoulder blades off the floor; leave your lower back down."))
    add(rep("Crunch_-_Hands_Overhead", "Crunch - Hands Overhead",
        supine(upper = v(.32f, .80f), hip = v(.54f, .80f), arms = FloorHands.OVERHEAD),
        supine(upper = v(.343f, .706f), hip = v(.54f, .80f), arms = FloorHands.OVERHEAD),
        "Cross your palms and reach your arms past your head.",
        "Lift your shoulder blades with your arms still alongside your ears."))
        add(rep("Reverse_Crunch", "Reverse Crunch", tabletop, hipCurl,
        "Start with your thighs up and shins parallel with the floor.",
        "Roll your pelvis up to bring your knees closer to your chest."))
    add(rep("Bent-Knee_Hip_Raise", "Bent-Knee Hip Raise",
        supine(knee = v(.594f, .680f), ankle = v(.665f, .796f)),
        supine(hip = v(.477f, .757f), upper = v(.263f, .80f), knee = v(.437f, .596f),
            ankle = v(.563f, .694f)),
        "Bend your knees and hover your heels just above the floor.",
        "Keep the bend in your knees and curl your hips off the floor."))
    val verticalLegs = supine(knee = v(.475f, .637f), ankle = v(.467f, .471f))
    val tallHipCurl = supine(hip = v(.47f, .743f), upper = v(.260f, .804f),
        knee = v(.45f, .577f), ankle = v(.427f, .414f))
    val reachUp = supine(knee = v(.476f, .635f), ankle = v(.47f, .469f), arms = FloorHands.REACH)
    val reachToes = supine(upper = v(.30f, .679f), knee = v(.476f, .635f), ankle = v(.47f, .469f),
        arms = FloorHands.REACH, hand = v(.458f, .47f))
    val jackStart = supine(hip = v(.54f, .80f), upper = v(.32f, .8f), arms = FloorHands.OVERHEAD,
        knee = v(.706f, .809f), ankle = v(.87f, .817f))
    val jackEnd = supine(hip = v(.54f, .8f), upper = v(.398f, .63f), knee = v(.659f, .681f),
        ankle = v(.78f, .568f), arms = FloorHands.REACH, hand = v(.636f, .53f))
        val crossed = tabletop.copy(ankleL = v(.651f, .638f), ankleR = v(.638f, .659f),
        footL = v(.727f, .652f), footR = v(.706f, .678f))
    val tuckStart = supine(knee = crossed.kneeL, ankle = crossed.ankleL, arms = FloorHands.CHEST)
        .copy(ankleR = crossed.ankleR, footR = crossed.footR)
    val tuckPeak = supine(upper = v(.282f, .699f), knee = crossed.kneeL, ankle = crossed.ankleL, arms = FloorHands.CHEST)
        .copy(ankleR = crossed.ankleR, footR = crossed.footR)
    val legsUp = longLegs.copy(kneeL = v(.607f, .687f), ankleL = v(.722f, .567f),
        footL = v(.802f, .556f), kneeR = v(.641f, .776f), ankleR = v(.801f, .790f), footR = v(.881f, .798f))
    val legsSwitched = legsUp.copy(kneeL = legsUp.kneeR, ankleL = legsUp.ankleR, footL = legsUp.footR,
        kneeR = legsUp.kneeL, ankleR = legsUp.ankleL, footR = legsUp.footL)
    val hugged = kneesIn.copy(elbowL = v(.356f, .712f), elbowR = v(.345f, .718f),
        handL = v(.428f, .632f), handR = v(.412f, .641f))
    val singleHug = hugged.copy(kneeR = longLegs.kneeR, ankleR = longLegs.ankleR, footR = longLegs.footR)
    add(rep("One_Knee_To_Chest", "One Knee To Chest", longLegs, singleHug,
        "Keep one leg long on the floor.",
        "Support the other leg behind the knee and draw it toward your chest. Switch sides.", hold = true, seconds = 7f))
    val bridgeStart = supine(knee = v(.408f, .651f), ankle = v(.556f, .682f))
        .copy(kneeR = v(.614f, .698f), ankleR = v(.707f, .829f), footR = v(.787f, .848f))
    val bridgePeak = supine(hip = v(.452f, .670f), upper = v(.263f, .783f),
        knee = v(.426f, .511f), ankle = v(.552f, .61f))
        .copy(kneeR = v(.602f, .626f), ankleR = bridgeStart.ankleR, footR = bridgeStart.footR)

    val allFours = quadruped()
    val roundBack = quadruped(hip = v(.379f, .623f), shoulder = v(.589f, .564f)).copy(
        neck = v(.616f, .579f), head = v(.661f, .641f))
    add(rep("Cat_Stretch", "Cat Stretch", allFours, roundBack,
        "Start on your hands and knees.",
        "Round your spine and let your head drop between your arms.", hold = true, seconds = 7f))
    val hipsBack = quadruped(hip = v(.274f, .757f), shoulder = v(.477f, .787f),
        knee = v(.415f, .823f), hands = v(.69f, .845f)).copy(
        neck = v(.501f, .805f), head = v(.569f, .819f))
    val restBack = hipsBack.copy(elbowL = v(.41f, .846f), elbowR = v(.405f, .837f),
        handL = v(.282f, .847f), handR = v(.268f, .836f))
    add(sequence("Childs_Pose", "Child's Pose", "Start on your hands and knees.",
        listOf(Phase(0f, "Hands and knees", allFours), Phase(.30f, "Sit back toward your heels", hipsBack),
            Phase(.46f, "Rest your forehead and relax your arms", restBack),
            Phase(.78f, "Breathe into your back", restBack), Phase(1f, "Return to hands and knees", allFours)),
        8f, CoachProp.MAT))
    val kickback = allFours.copy(kneeL = v(.23f, .64f), ankleL = v(.237f, .481f), footL = v(.168f, .465f))
    add(rep("Glute_Kickback", "Glute Kickback", allFours, kickback,
        "Keep your hands beneath your shoulders and your knees beneath your hips.",
        "Lift one bent knee until your thigh is in line with your body."))
    val climberA = prone().copy(kneeL = v(.562f, .759f), ankleL = v(.421f, .804f), footL = v(.466f, .858f))
    val climberB = prone().copy(kneeR = v(.561f, .755f), ankleR = v(.416f, .801f), footR = v(.462f, .857f))
    add(sequence("Mountain_Climbers", "Mountain Climbers", "From a high plank, keep your hands fixed.",
        listOf(Phase(0f, "Drive one knee under your torso", climberA),
            Phase(.50f, "Switch legs", climberB), Phase(1f, "Switch back", climberA)), 3f, CoachProp.MAT))
}

private fun upright(
    x: Float = .50f,
    hipY: Float = .51f,
    shoulderX: Float = x,
    ankleL: Vec2? = null,
    ankleR: Vec2? = null,
    kneeL: Vec2? = null,
    kneeR: Vec2? = null,
    handL: Vec2 = v(x - .106f, hipY + .034f),
    handR: Vec2 = v(x + .106f, hipY + .034f),
    elbowL: Vec2 = v(x - .100f, hipY - .103f),
    elbowR: Vec2 = v(x + .100f, hipY - .103f),
    front: Boolean = true,
): CoachPose {
    val aL = ankleL ?: if (front) v(.444f, .833f) else v(.50f, .833f)
    val aR = ankleR ?: if (front) v(.556f, .833f) else v(.49f, .833f)
    val kL = kneeL ?: aL.moved(x = if (front) 0f else .008f, y = -.166f)
    val kR = kneeR ?: aR.moved(x = if (front) 0f else .008f, y = -.166f)
    return posture(v(x, hipY), v(shoulderX, hipY - .22f), elbowL, handL, kL, aL,
        elbowR, handR, kR, aR, front)
}

private fun CoachPose.swapLimbs(): CoachPose = copy(
    elbowL = elbowR, elbowR = elbowL, handL = handR, handR = handL,
    kneeL = kneeR, kneeR = kneeL, ankleL = ankleR, ankleR = ankleL, footL = footR, footR = footL,
)

private fun referenceStandingRoutines(): List<CoachRoutine> = buildList {
    val stand = upright()
    val squat = upright(hipY = .635f,
        kneeL = v(.395f, .755f), kneeR = v(.605f, .755f),
        elbowL = v(.37f, .478f), elbowR = v(.63f, .478f),
        handL = v(.465f, .432f), handR = v(.535f, .432f))
    val squatSide = upright(front = false, x = .43f, hipY = .658f, shoulderX = .51f,
        ankleL = v(.49f, .827f), ankleR = v(.46f, .835f), kneeL = v(.56f, .75f), kneeR = v(.53f, .746f),
        elbowL = v(.57f, .524f), elbowR = v(.552f, .536f), handL = v(.668f, .544f), handR = v(.65f, .556f))
    val sideStand = upright(front = false, ankleL = v(.53f, .828f), ankleR = v(.477f, .835f),
        kneeL = v(.527f, .665f), kneeR = v(.476f, .672f),
        elbowL = v(.542f, .409f), elbowR = v(.472f, .41f), handL = v(.545f, .538f), handR = v(.469f, .536f))

    val jackOpen = upright(hipY = .537f, ankleL = v(.306f, .832f), ankleR = v(.694f, .832f),
        handL = v(.443f, .074f), handR = v(.557f, .074f),
        elbowL = v(.377f, .154f), elbowR = v(.623f, .154f))
    val jackInFlight = upright(hipY = .443f, ankleL = v(.379f, .741f), ankleR = v(.621f, .741f),
        handL = v(.184f, .211f), handR = v(.816f, .211f),
        elbowL = v(.294f, .225f), elbowR = v(.706f, .225f))
    add(sequence("Jumping_Jacks", "Jumping Jacks", "Start with your feet together and arms by your sides.",
        listOf(Phase(0f, "Feet together", stand), Phase(.24f, "Jump outward", jackInFlight),
            Phase(.50f, "Land wide with your hands overhead", jackOpen),
            Phase(.76f, "Jump inward and lower your arms", jackInFlight), Phase(1f, "Land together", stand)),
        2.3f, view = CoachView.FRONT))
    val starFlight = upright(hipY = .40f, ankleL = v(.267f, .611f), ankleR = v(.733f, .611f),
        kneeL = v(.355f, .531f), kneeR = v(.645f, .531f),
        handL = v(.223f, .109f), handR = v(.777f, .109f),
        elbowL = v(.308f, .149f), elbowR = v(.692f, .149f))
    val folded = sideStand.copy(elbowL = v(.58f, .368f), elbowR = v(.56f, .386f),
        handL = v(.49f, .314f), handR = v(.48f, .329f))
    val foldedSquat = squatSide.copy(elbowL = v(.585f, .511f), elbowR = v(.56f, .526f),
        handL = v(.511f, .460f), handR = v(.497f, .477f))
    fun CoachPose.shiftY(dy: Float) = copy(
        head = head.moved(y = dy), neck = neck.moved(y = dy),
        shoulderL = shoulderL.moved(y = dy), shoulderR = shoulderR.moved(y = dy),
        elbowL = elbowL.moved(y = dy), elbowR = elbowR.moved(y = dy),
        handL = handL.moved(y = dy), handR = handR.moved(y = dy), pelvis = pelvis.moved(y = dy),
        kneeL = kneeL.moved(y = dy), kneeR = kneeR.moved(y = dy),
        ankleL = ankleL.moved(y = dy), ankleR = ankleR.moved(y = dy),
        footL = footL.moved(y = dy), footR = footR.moved(y = dy),
    )
    val reach = upright(hipY = .37f, ankleL = v(.449f, .67f), ankleR = v(.551f, .67f),
        handL = v(.41f, .028f), handR = v(.59f, .028f), elbowL = v(.40f, .084f), elbowR = v(.60f, .084f))
    val handsForward = sideStand.copy(elbowL = v(.58f, .36f), elbowR = v(.566f, .37f),
        handL = v(.68f, .366f), handR = v(.656f, .38f))
    val tuck = handsForward.shiftY(-.12f).copy(
        kneeL = v(.607f, .475f), kneeR = v(.592f, .49f), ankleL = v(.514f, .579f), ankleR = v(.496f, .596f),
        footL = v(.588f, .595f), footR = v(.572f, .61f))
    val foldedHeels = sideStand.shiftY(-.13f).copy(
        kneeL = v(.52f, .545f), kneeR = v(.49f, .548f), ankleL = v(.375f, .464f), ankleR = v(.348f, .473f),
        footL = v(.355f, .54f), footR = v(.329f, .548f),
        elbowL = v(.532f, .294f), handL = v(.618f, .255f),
        elbowR = v(.454f, .303f), handR = v(.515f, .262f))

    val kneeUp = sideStand.copy(
        kneeL = v(.655f, .492f), ankleL = v(.633f, .648f), footL = v(.708f, .669f),
        elbowL = v(.414f, .414f), handL = v(.46f, .334f),
        elbowR = v(.542f, .397f), handR = v(.655f, .334f))
    val heelsBack = sideStand.copy(
        kneeL = v(.47f, .668f), ankleL = v(.354f, .554f), footL = v(.345f, .633f),
        elbowL = v(.425f, .409f), handL = v(.483f, .345f),
        elbowR = v(.554f, .400f), handR = v(.652f, .350f))
    add(sequence("High_Knees", "High Knees", "Run in place with your chest upright.",
        listOf(Phase(0f, "Drive one knee up", kneeUp), Phase(.25f, "Land under the hip", sideStand),
            Phase(.50f, "Drive the other knee up", kneeUp.swapLimbs()),
            Phase(.75f, "Land under the hip", sideStand), Phase(1f, "Repeat", kneeUp)), 2f))
    add(sequence("Butt_Kicks", "Butt Kicks", "Jog in place and let your arms swing naturally.",
        listOf(Phase(0f, "Curl one heel toward your glutes", heelsBack),
            Phase(.25f, "Lower your foot", sideStand), Phase(.50f, "Curl the other heel back", heelsBack.swapLimbs()),
            Phase(.75f, "Lower your foot", sideStand), Phase(1f, "Repeat", heelsBack)), 2.2f))
    val singleTakeoff = kneeUp.shiftY(-.09f)
    val singleKick = singleTakeoff.copy(kneeR = v(.484f, .536f), ankleR = v(.352f, .449f), footR = v(.336f, .528f))

    val plank = prone()
    val pushBottom = prone(hip = v(.497f, .722f), shoulder = v(.695f, .754f),
        hand = v(.70f, .846f), elbow = v(.604f, .740f), knee = v(.337f, .761f))
    val crouch = prone(hip = v(.495f, .628f), shoulder = v(.656f, .716f),
        hand = v(.70f, .846f), elbow = v(.68f, .784f), knee = v(.605f, .744f), ankle = v(.566f, .842f))
        .copy(footL = v(.644f, .853f), footR = v(.627f, .851f))
    val burpeeJump = upright(front = false, hipY = .409f, ankleL = v(.526f, .729f), ankleR = v(.482f, .736f),
        kneeL = v(.532f, .574f), kneeR = v(.482f, .570f),
        handL = v(.56f, .045f), handR = v(.49f, .054f),
        elbowL = v(.555f, .173f), elbowR = v(.484f, .182f))
    add(sequence("Burpees", "Burpees", "Start standing with room to move behind you.",
        listOf(Phase(0f, "Stand tall", sideStand), Phase(.16f, "Squat and place hands on the floor", crouch),
            Phase(.29f, "Jump your feet back to plank", plank), Phase(.43f, "Lower into a push-up", pushBottom),
            Phase(.55f, "Press back to plank", plank), Phase(.68f, "Return your feet to your hands", crouch),
            Phase(.83f, "Jump up and reach overhead", burpeeJump),
            Phase(.93f, "Land with soft knees", squatSide), Phase(1f, "Reset", sideStand)), 7.2f, CoachProp.MAT))

    val guard = upright(hipY = .552f, ankleL = v(.402f, .819f), ankleR = v(.613f, .833f),
        kneeL = v(.411f, .713f), kneeR = v(.588f, .711f),
        handL = v(.441f, .264f), handR = v(.594f, .247f), elbowL = v(.40f, .391f), elbowR = v(.615f, .381f))
    val jab = guard.copy(handL = v(.241f, .276f), elbowL = v(.329f, .315f))
    val cross = guard.copy(handR = v(.389f, .227f), elbowR = v(.522f, .282f),
        shoulderR = guard.shoulderR.moved(-.025f, -.018f))
    val slip = upright(x = .553f, hipY = .598f, shoulderX = .585f, ankleL = guard.ankleL, ankleR = guard.ankleR,
        kneeL = v(.451f, .744f), kneeR = v(.623f, .726f),
        handL = v(.513f, .324f), handR = v(.636f, .308f), elbowL = v(.493f, .435f), elbowR = v(.670f, .42f))
    add(sequence("Shadow_Boxing", "Shadow Boxing", "Start in a staggered stance with your hands guarding your face.",
        listOf(Phase(0f, "Guard", guard), Phase(.18f, "Jab with the lead hand", jab), Phase(.31f, "Return to guard", guard),
            Phase(.48f, "Turn your shoulders into a cross", cross), Phase(.64f, "Return to guard", guard),
            Phase(.82f, "Slip to the side", slip), Phase(1f, "Reset your stance", guard)), 4.2f, view = CoachView.FRONT))

    val armsUp = upright(handL = v(.493f, .057f), handR = v(.507f, .057f),
        elbowL = v(.404f, .165f), elbowR = v(.596f, .165f))
    val sideStart = upright(ankleL = v(.393f, .831f), ankleR = v(.607f, .831f),
        handL = v(.455f, .165f), handR = v(.578f, .513f),
        elbowL = v(.384f, .153f), elbowR = v(.648f, .406f))
    val sideReach = upright(shoulderX = .565f, ankleL = sideStart.ankleL, ankleR = sideStart.ankleR,
        handL = v(.551f, .181f), handR = sideStart.handR,
        elbowL = v(.472f, .158f), elbowR = v(.67f, .433f))
    add(rep("Standing_Lateral_Stretch", "Standing Lateral Stretch", sideStart, sideReach,
        "Stand slightly wider than your hips. Put one hand on your hip and the other behind your head.",
        "Incline toward the hand on your hip without shifting your weight. Switch sides.", CoachProp.NONE, CoachView.FRONT, 7f, true))
    val handsAtBack = sideStand.copy(handL = v(.462f, .459f), handR = v(.448f, .465f),
        elbowL = v(.385f, .380f), elbowR = v(.372f, .386f))
    val elbowBack = handsAtBack.copy(elbowL = v(.365f, .384f), elbowR = v(.352f, .390f),
        shoulderL = v(.518f, .289f), shoulderR = v(.507f, .293f))
    val sideNeck = stand.copy(neck = v(.516f, .265f), head = v(.557f, .202f),
        elbowR = v(.657f, .214f), handR = v(.545f, .167f))
    add(rep("Side_Neck_Stretch", "Side Neck Stretch", stand, sideNeck,
        "Keep your shoulders relaxed and face forward.",
        "Tilt one ear toward the same shoulder and hold gently.", CoachProp.NONE, CoachView.FRONT, 7f, true))
    val seated = posture(
        v(.47f, .805f), v(.47f, .585f), v(.573f, .517f), v(.444f, .500f),
        v(.631f, .814f), v(.555f, .832f),
        elbowR = v(.564f, .536f), handR = v(.435f, .513f),
        kneeR = v(.611f, .782f), ankleR = v(.530f, .837f),
    )
    val chinDown = seated.copy(neck = v(.493f, .565f), head = v(.557f, .591f),
        elbowL = v(.609f, .593f), elbowR = v(.603f, .609f), handL = v(.533f, .503f), handR = v(.523f, .508f))

    val kneelingAtHeels = posture(v(.363f, .770f), v(.457f, .574f),
        v(.349f, .645f), v(.293f, .765f), v(.486f, .828f), v(.298f, .799f))
        .copy(footL = v(.232f, .846f), footR = v(.221f, .845f))
    val camel = posture(v(.484f, .662f), v(.337f, .496f),
        v(.313f, .636f), v(.289f, .759f), v(.486f, .828f), v(.321f, .81f))
        .copy(neck = v(.316f, .48f), head = v(.253f, .454f),
            footL = v(.247f, .847f), footR = v(.234f, .848f))
}

private fun referenceMobilityRoutines(): List<CoachRoutine> = buildList {
    val neutral = upright()
    val handsClasped = upright(
        handL = v(.488f, .084f), handR = v(.512f, .084f),
        elbowL = v(.423f, .169f), elbowR = v(.577f, .169f),
    )
    val longReach = upright(
        hipY = .491f, handL = v(.49f, .028f), handR = v(.51f, .028f),
        elbowL = v(.454f, .149f), elbowR = v(.546f, .149f),
    )

    val armAcross = neutral.copy(elbowL = v(.542f, .298f), handL = v(.662f, .301f),
        elbowR = v(.639f, .419f), handR = v(.552f, .308f))
    add(rep("Shoulder_Stretch", "Shoulder Stretch", neutral, armAcross,
        "Stand tall with your shoulders level.",
        "Reach one arm across your chest and hold it straight.", CoachProp.NONE, CoachView.FRONT, 6.8f, true))
    val tricepsStart = upright(handL = v(.484f, .161f), handR = v(.61f, .438f),
        elbowL = v(.414f, .159f), elbowR = v(.647f, .367f))
    val triceps = tricepsStart.copy(handL = v(.479f, .249f), handR = v(.432f, .122f),
        elbowL = v(.426f, .116f), elbowR = v(.555f, .163f))
    add(rep("Triceps_Stretch", "Triceps Stretch", tricepsStart, triceps,
        "Lift one elbow and reach your hand behind your head.",
        "Use your free hand to gently draw the raised elbow inward.", CoachProp.NONE, CoachView.FRONT, 7f, true))

    val chestMeet = upright(elbowL = v(.441f, .279f), elbowR = v(.557f, .273f),
        handL = v(.490f, .264f), handR = v(.512f, .264f))
    val chestOpen = upright(elbowL = v(.299f, .288f), elbowR = v(.704f, .288f),
        handL = v(.167f, .285f), handR = v(.835f, .285f))

    val pelvis = v(.46f, .509f)
    val shoulder = v(.467f, .291f)
    val armDown = posture(pelvis, shoulder, v(.482f, .414f), v(.494f, .545f), v(.487f, .67f), v(.492f, .83f))
    val armForward = armDown.copy(elbowL = v(.597f, .288f), elbowR = v(.580f, .291f),
        handL = v(.727f, .246f), handR = v(.707f, .251f))
    val armHigh = armDown.copy(elbowL = v(.512f, .183f), elbowR = v(.495f, .183f),
        handL = v(.536f, .054f), handR = v(.516f, .054f))

    val forwardClasp = armDown.copy(elbowL = v(.579f, .332f), elbowR = v(.568f, .336f),
        handL = v(.708f, .334f), handR = v(.700f, .336f))
    val rounded = posture(v(.46f, .509f), v(.513f, .300f), v(.634f, .335f), v(.758f, .345f),
        armDown.kneeL, armDown.ankleL).copy(neck = v(.535f, .290f), head = v(.609f, .305f))
    add(rep("Upper_Back_Stretch", "Upper Back Stretch", forwardClasp, rounded,
        "Clasp your fingers and reach forward.",
        "Round your shoulders and reach farther through your hands.", CoachProp.NONE, seconds = 7f, hold = true))

    val spineFlat = supine(knee = v(.62f, .671f), ankle = v(.638f, .829f))
    val spineTilt = supine(hip = v(.479f, .768f), upper = v(.261f, .801f),
        knee = v(.616f, .674f), ankle = spineFlat.ankleL)
    val spineBridge = supine(hip = v(.449f, .673f), upper = v(.257f, .781f),
        knee = v(.602f, .650f), ankle = spineFlat.ankleL)

    val crossStart = supine(arms = FloorHands.HEAD)
    fun crossCrunch(nearKnee: Boolean): CoachPose {
        val twist = supine(upper = v(.314f, .679f), arms = FloorHands.HEAD)
        val drawIn = v(.502f, .640f)
        val nearAnkle = v(.639f, .708f)
        return if (nearKnee) twist.copy(
            kneeL = drawIn, ankleL = nearAnkle, footL = toe(nearAnkle), elbowR = v(.422f, .621f),
        ) else twist.copy(
            kneeR = drawIn, ankleR = nearAnkle, footR = toe(nearAnkle), elbowL = v(.424f, .62f),
        )
    }
    add(sequence("Cross-Body_Crunch", "Cross-Body Crunch",
        "Lie on your back with both feet planted and your fingertips beside your head.",
        listOf(Phase(0f, "Feet planted", crossStart), Phase(.24f, "Bring opposite elbow and knee together", crossCrunch(true)),
            Phase(.49f, "Lower to the mat", crossStart), Phase(.75f, "Bring the other elbow and knee together", crossCrunch(false)),
            Phase(1f, "Lower to the mat", crossStart)), 6.1f, CoachProp.MAT, CoachView.THREE_QUARTER))

    val figureFour = crossStart.copy(kneeL = v(.542f, .621f), ankleL = v(.610f, .697f), footL = v(.675f, .695f))
    val figureCrunch = crossCrunch(false).copy(kneeL = figureFour.kneeL, ankleL = figureFour.ankleL,
        footL = figureFour.footL, kneeR = figureFour.kneeR, ankleR = figureFour.ankleR, footR = figureFour.footR)

    val floorTouch = supine(knee = v(.628f, .687f), ankle = v(.708f, .823f))
    val heelNear = supine(upper = v(.284f, .738f), knee = floorTouch.kneeL, ankle = floorTouch.ankleL)
        .copy(elbowL = v(.402f, .770f), handL = v(.531f, .803f), elbowR = v(.391f, .831f), handR = v(.505f, .838f))
    val heelFar = heelNear.copy(elbowL = heelNear.elbowR, handL = heelNear.handR,
        elbowR = heelNear.elbowL, handR = heelNear.handL)
    add(sequence("Alternate_Heel_Touchers", "Alternate Heel Touchers", "Lie back with bent knees and arms at your sides.",
        listOf(Phase(0f, "Set both feet", floorTouch), Phase(.24f, "Reach toward one heel", heelNear),
            Phase(.49f, "Return to center", floorTouch), Phase(.74f, "Reach toward the other heel", heelFar),
            Phase(1f, "Return to center", floorTouch)), 5.5f, CoachProp.MAT, CoachView.THREE_QUARTER))

    val partialDown = supine(upper = v(.296f, .761f), arms = FloorHands.HEAD)
    val uprightTorso = supine(upper = v(.479f, .58f), arms = FloorHands.HEAD)

    val longSit = posture(v(.38f, .791f), v(.375f, .569f), v(.468f, .652f), v(.595f, .694f),
        v(.544f, .801f), v(.708f, .828f), kneeR = v(.488f, .791f), ankleR = v(.532f, .833f))
    val hingeSit = posture(v(.38f, .791f), v(.569f, .677f), v(.639f, .761f), v(.74f, .827f),
        longSit.kneeL, longSit.ankleL, kneeR = longSit.kneeR, ankleR = longSit.ankleR)

    val topL = v(.778f, .793f)
    val topR = v(.785f, .811f)
    val elbowDown = v(.351f, .818f)
    val bodyDown = posture(v(.481f, .791f), v(.299f, .67f), elbowDown, v(.451f, .839f),
        v(.62f, .798f), topL, elbowR = v(.389f, .665f), handR = v(.456f, .767f),
        kneeR = v(.627f, .813f), ankleR = topR)
    val bodyUp = posture(v(.509f, .727f), v(.302f, .631f), elbowDown, v(.451f, .839f),
        v(.645f, .761f), topL, elbowR = v(.401f, .666f), handR = v(.479f, .711f),
        kneeR = v(.652f, .776f), ankleR = topR)
}

private fun referenceSupportRoutines(): List<CoachRoutine> = buildList {
    val backAnkle = v(.425f, .837f)
    val frontAnkle = v(.651f, .835f)
    val stagger = upright(front = false, x = .536f, hipY = .567f, shoulderX = .536f,
        ankleL = frontAnkle, ankleR = backAnkle, kneeL = v(.629f, .742f), kneeR = v(.489f, .714f))
    val leanHands = posture(v(.564f, .547f), v(.671f, .355f), v(.701f, .465f), v(.776f, .378f),
        v(.666f, .687f), frontAnkle, elbowR = v(.689f, .458f), handR = v(.773f, .397f),
        kneeR = v(.500f, .697f), ankleR = backAnkle)
    add(rep("Calf_Stretch_Hands_Against_Wall", "Calf Stretch Hands Against Wall", stagger, leanHands,
        "Face the wall in a staggered stance.",
        "Place your palms against the wall and keep the back heel on the floor.",
        CoachProp.WALL, seconds = 7f, hold = true))
    val bothAnkles = v(.499f, .837f)
    val forearmStart = upright(front = false, x = .508f, ankleL = bothAnkles, ankleR = bothAnkles.moved(-.015f, 0f),
        kneeL = v(.508f, .677f), kneeR = v(.495f, .678f))
    val forearmLean = posture(v(.589f, .528f), v(.689f, .333f), v(.770f, .411f), v(.778f, .282f),
        v(.549f, .678f), bothAnkles, elbowR = v(.760f, .409f), handR = v(.770f, .284f),
        kneeR = v(.536f, .678f), ankleR = forearmStart.ankleR)

    val slightlyStaggered = upright(front = false, x = .475f, hipY = .520f,
        ankleL = v(.572f, .836f), ankleR = v(.418f, .838f), kneeL = v(.537f, .678f), kneeR = v(.457f, .680f))
    val bothBent = upright(front = false, x = .498f, hipY = .617f, shoulderX = .541f,
        ankleL = slightlyStaggered.ankleL, ankleR = slightlyStaggered.ankleR,
        kneeL = v(.633f, .718f), kneeR = v(.499f, .774f))
    val heelUp = slightlyStaggered.copy(ankleR = v(.43f, .783f), footR = v(.466f, .858f))
    val hipForward = upright(front = false, x = .534f, hipY = .600f,
        ankleL = slightlyStaggered.ankleL, ankleR = heelUp.ankleR, kneeL = v(.627f, .735f), kneeR = v(.485f, .750f))
        .copy(footR = heelUp.footR)

    val halfKneel = posture(v(.456f, .666f), v(.454f, .445f), v(.561f, .498f), v(.622f, .676f),
        v(.617f, .683f), v(.629f, .832f),
        elbowR = v(.545f, .512f), handR = v(.610f, .675f),
        kneeR = v(.444f, .831f), ankleR = v(.291f, .833f))
        .copy(footR = v(.215f, .852f))
    val kneelingLean = posture(v(.506f, .685f), v(.504f, .462f), v(.602f, .538f), v(.643f, .690f),
        v(.656f, .698f), halfKneel.ankleL,
        elbowR = v(.588f, .542f), handR = v(.632f, .684f),
        kneeR = halfKneel.kneeR, ankleR = halfKneel.ankleR).copy(footR = halfKneel.footR)
    add(rep("Kneeling_Hip_Flexor", "Kneeling Hip Flexor", halfKneel, kneelingLean,
        "Kneel on one knee and plant the opposite foot in front.",
        "Shift forward while staying upright and keep the rear knee in contact with the mat.",
        seconds = 7f, hold = true))

}


private fun referenceAdditionalMobilityRoutines():List<CoachRoutine> = buildList {
    val long=supine(knee=v(.646f,.809f),ankle=v(.81f,.82f))
    val ninety=long.copy(kneeL=v(.48f,.632f),ankleL=v(.646f,.632f),footL=v(.71f,.65f))
    val extended=ninety.copy(ankleL=v(.48f,.466f),footL=v(.46f,.39f))
    add(rep("90_90_Hamstring","90/90 Hamstring",ninety,extended,
        "Lie back with one leg flat and the working hip and knee bent to right angles.",
        "Keep the thigh still as you straighten the working knee, then bend it again.",seconds=6f))
    val raised=supine().copy(kneeL=v(.48f,.632f),ankleL=v(.48f,.466f),footL=v(.46f,.39f),
        handL=v(.46f,.63f),handR=v(.45f,.64f))
    val figureFour=supine().copy(kneeL=v(.50f,.65f),ankleL=v(.61f,.69f),footL=v(.66f,.64f),handL=v(.52f,.69f),handR=v(.51f,.70f))
    val pulled=figureFour.copy(kneeR=v(.48f,.64f),ankleR=v(.62f,.69f),footR=v(.68f,.72f),
        kneeL=v(.40f,.65f),ankleL=v(.48f,.64f),footL=v(.54f,.61f),handL=v(.47f,.66f),handR=v(.46f,.67f))
    val onAllFours=quadruped().copy(kneeR=v(.40f,.78f),ankleR=v(.52f,.69f),footR=v(.59f,.67f),
        handR=v(.52f,.69f),elbowR=v(.50f,.62f))
    val quadReach=onAllFours.copy(pelvis=v(.43f,.65f),ankleR=v(.56f,.66f),footR=v(.63f,.64f),handR=v(.56f,.66f))
    val palmsBack=quadruped().copy(gripAngleL=180f,gripAngleR=180f)
    add(rep("Kneeling_Forearm_Stretch","Kneeling Forearm Stretch",palmsBack,
        quadruped(hip=v(.35f,.65f),shoulder=v(.57f,.62f)).copy(gripAngleL=180f,gripAngleR=180f),
        "Kneel with your palms flat and fingers pointing back toward your knees.",
        "Keep your palms planted as you gently shift your hips back.",seconds=8f,hold=true))
    val rearBase=quadruped(hip=v(.43f,.64f),shoulder=v(.65f,.61f),hands=v(.68f,.846f),
        knee=v(.43f,.807f),ankle=v(.28f,.836f))
    val reachBack=rearBase.copy(kneeR=v(.262f,.64f),ankleR=v(.096f,.64f),footR=v(.021f,.66f))
    val sideQuad=posture(v(.48f,.78f),v(.26f,.78f),v(.16f,.72f),v(.18f,.76f),v(.64f,.70f),v(.72f,.83f),
        elbowR=v(.36f,.70f),handR=v(.41f,.69f),kneeR=v(.32f,.79f),ankleR=v(.41f,.69f))
    add(rep("On_Your_Side_Quad_Stretch","On Your Side Quad Stretch",sideQuad,
        sideQuad.copy(pelvis=v(.50f,.78f),ankleR=v(.44f,.66f),handR=v(.44f,.66f),footR=v(.51f,.64f)),
        "Lie on your side with the lower knee bent in front for balance.",
        "Hold your top foot behind you and gently press the top hip forward.",seconds=8f,hold=true))
    val locust=posture(v(.44f,.78f),v(.66f,.78f),v(.55f,.82f),v(.44f,.80f),v(.60f,.79f),v(.77f,.81f),
        elbowR=v(.52f,.71f),handR=v(.41f,.69f),kneeR=v(.28f,.79f),ankleR=v(.41f,.69f))
    val halfLift=posture(v(.44f,.77f),v(.64f,.69f),v(.54f,.76f),v(.44f,.80f),v(.60f,.79f),v(.77f,.81f),
        elbowR=v(.52f,.64f),handR=v(.41f,.62f),kneeR=v(.28f,.77f),ankleR=v(.41f,.62f))
    val flying=posture(v(.44f,.78f),v(.66f,.78f),v(.78f,.78f),v(.91f,.79f),v(.275f,.79f),v(.11f,.80f))
        .copy(footL=v(.035f,.82f),footR=v(.025f,.815f))
    val flyUp=posture(v(.44f,.78f),v(.65f,.715f),v(.77f,.675f),v(.88f,.63f),v(.28f,.735f),v(.12f,.69f))
        .copy(footL=v(.04f,.70f),footR=v(.03f,.695f))
    val standing=upright(front=false)
    val clasped=standing.copy(handL=v(.36f,.55f),handR=v(.35f,.55f),elbowL=v(.43f,.45f),elbowR=v(.42f,.45f))
    add(rep("Standing_Biceps_Stretch","Standing Biceps Stretch",clasped,
        clasped.copy(handL=v(.29f,.46f),handR=v(.28f,.46f),elbowL=v(.40f,.39f),elbowR=v(.39f,.39f),gripAngleL=180f,gripAngleR=180f),
        "Clasp your hands behind your back with your arms long.",
        "Turn your palms down and gently lift your hands without shrugging.",CoachProp.NONE,seconds=8f,hold=true))
    val shallow=upright(front=false,x=.46f,hipY=.59f,shoulderX=.49f,
        ankleL=standing.ankleL,ankleR=standing.ankleR,kneeL=v(.55f,.72f),kneeR=v(.54f,.72f))
    val fold=posture(v(.43f,.51f),v(.64f,.575f),v(.65f,.70f),v(.66f,.837f),v(.46f,.675f),v(.47f,.838f))
    val held=upright(front=false,handR=v(.30f,.44f),elbowR=v(.40f,.39f))
    fun swing(angle:Float):CoachPose {
        val hip=v(.5f,.51f);val ankle=polar(hip,.334f,angle)
        return held.copy(kneeL=polar(hip,.168f,angle),ankleL=ankle,footL=ankle.moved(.07f,.015f))
    }
    val support=CoachSupport(v(.16f,.46f),v(.30f,.46f))
    val sideStand=upright(handR=v(.75f,.44f),elbowR=v(.67f,.39f))
    fun sideSwing(angle:Float):CoachPose {
        val root=v(.5f-BodyModel.HIP_HALF,.51f);val ankle=polar(root,.334f,angle)
        return sideStand.copy(kneeL=polar(root,.168f,angle),ankleL=ankle,footL=ankle.moved(-.025f,.018f))
    }
    add(rep("Side_Leg_Raises","Side Leg Raises",sideSwing(15f),sideSwing(-57f),
        "Stand beside a support and keep your working leg straight.",
        "Swing the leg out to the side and back across the standing leg without leaning.",CoachProp.BENCH,CoachView.FRONT,seconds=5f)
        .copy(support=CoachSupport(v(.75f,.46f),v(.90f,.46f))))
    val ground=prone()
    val gather=prone(hip=v(.57f,.64f),shoulder=v(.69f,.63f),knee=v(.68f,.70f),ankle=v(.69f,.83f))
    val calfSit=posture(v(.40f,.80f),v(.41f,.58f),v(.52f,.65f),v(.62f,.71f),v(.56f,.80f),v(.72f,.80f),
        kneeR=v(.50f,.65f),ankleR=v(.64f,.76f)).copy(footL=v(.77f,.735f))
    val calfReach=posture(v(.40f,.80f),v(.56f,.65f),v(.66f,.72f),v(.77f,.74f),v(.56f,.80f),v(.72f,.80f),
        kneeR=v(.50f,.65f),ankleR=v(.64f,.76f)).copy(footL=v(.76f,.725f))
    val sideGroin=posture(v(.48f,.80f),v(.26f,.80f),v(.17f,.73f),v(.18f,.76f),v(.48f,.64f),v(.55f,.52f),
        elbowR=v(.36f,.71f),handR=v(.47f,.64f),kneeR=v(.62f,.70f),ankleR=v(.72f,.83f))
    val sideLong=posture(v(.48f,.80f),v(.26f,.80f),v(.15f,.77f),v(.05f,.78f),v(.64f,.81f),v(.81f,.82f),
        elbowR=v(.15f,.75f),handR=v(.06f,.77f),kneeR=v(.59f,.67f),ankleR=v(.73f,.73f))
    fun crossing(hand:Vec2,grabElbow:Boolean):CoachPose {
        val pose=upright();val elbow=solveTwoBone(pose.shoulderL,hand,BodyModel.UPPER_ARM,BodyModel.FOREARM,-1f)
        return pose.copy(handL=hand,elbowL=elbow,handR=if(grabElbow)elbow else hand,
            elbowR=v(.58f,.42f))
    }
    }
