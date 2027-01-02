package com.alderrhythm.app.coach

import com.alderrhythm.app.coach.DrillPoses.side
import com.alderrhythm.app.coach.DrillPoses.seat
import com.alderrhythm.app.coach.DrillPoses.stand
import com.alderrhythm.app.coach.DrillPoses.hinge
import com.alderrhythm.app.coach.DrillPoses.curl
import com.alderrhythm.app.coach.DrillPoses.front
import com.alderrhythm.app.coach.DrillPoses.wideShift

private const val SEATED = "Sit tall with your feet planted and check the weight pin."
private const val PADDED = "Lock the preacher pad and rest your upper arms on it."
private const val ROLLERS = "Line your knee up with the pivot and set a light weight first."
private const val STANDING = "Stand steady with soft knees and check that the clip is closed."
private const val KNEELING = "Kneel on a mat with your hips over your knees."

private fun p(x: Float, y: Float) = Vec2(x, y)

private val preacherPad = CoachSupport(p(.52f, .46f), p(.62f, .56f))

private fun squat(hx: Float, hy: Float, ex: Float, ey: Float) =
    side(p(.37f, .645f), p(.47f, .45f), p(hx, hy), p(ex, ey), p(.54f, .665f), p(.475f, .835f))

private fun raise() = side(p(.485f, .47f), p(.495f, .255f), p(.555f, .50f), p(.505f, .38f), p(.50f, .63f), p(.495f, .79f))
    .copy(footL = p(.56f, .853f), footR = p(.55f, .853f))

private fun kneel(sx: Float, sy: Float, hx: Float, hy: Float, ex: Float, ey: Float) =
    side(p(.43f, .66f), p(sx, sy), p(hx, hy), p(ex, ey), p(.47f, .825f), p(.31f, .835f))
        .copy(footL = p(.23f, .845f), footR = p(.22f, .845f))

private fun leg(ax: Float, ay: Float, kx: Float, ky: Float) =
    side(p(.43f, .61f), p(.42f, .39f), p(.46f, .60f), p(.41f, .51f), p(kx, ky), p(ax, ay))

/** Only the working leg moves; the other foot stays on the floor. */
private fun oneleg(pose: CoachPose) = pose.copy(kneeR = p(.58f, .63f), ankleR = p(.56f, .83f), footR = p(.64f, .848f))

/** Only the near arm works; the other rests by the side. */
private fun one(pose: CoachPose) = pose.copy(
    elbowR = p(pose.shoulderR.x, pose.shoulderR.y + .125f),
    handR = p(pose.shoulderR.x + .03f, pose.shoulderR.y + .255f),
)

private fun cable(
    id: String, title: String, pulley: Vec2, setup: String, start: CoachPose, finish: CoachPose,
    action: String, cue: String, view: CoachView = CoachView.SIDE, prop: CoachProp = CoachProp.NONE,
    support: CoachSupport? = null, anchor: CoachBandAnchor = CoachBandAnchor.POST_HANDS,
    pause: Boolean = false,
) = CoachRoutine(
    exerciseId = "home-gym-$id", title = title, view = view, prop = prop,
    equipment = CoachEquipment.RESISTANCE_BAND, cycleSeconds = if (pause) 6f else 4.4f,
    keyframes = listOf(
        CoachKeyframe(0f, "Start", setup, BreathPhase.INHALE, start),
        CoachKeyframe(if (pause) .25f else .43f, action, cue, BreathPhase.EXHALE, finish),
        CoachKeyframe(if (pause) .55f else .57f, "Pause", cue, BreathPhase.STEADY, finish),
        CoachKeyframe(1f, "Return with control", setup, BreathPhase.INHALE, start),
    ),
    formChecklist = listOf(setup, cue),
    accessibilityDescription = "$title. $setup $cue",
    support = support, bandAnchor = anchor, anchorPoint = pulley,
)

private const val FLOOR_ROW = "Sit tall on the floor, knees soft and feet braced."

private fun floorRow(hx: Float, hy: Float, ex: Float, ey: Float) =
    side(p(.39f,.81f), p(.39f,.59f), p(hx,hy), p(ex,ey), p(.55f,.76f), p(.71f,.83f))
        .copy(footL = p(.75f,.76f), footR = p(.74f,.76f))

private fun alternatingCurl(): CoachRoutine {
    val start = curl(.47f,.835f)
    val left = curl(.33f,.62f)
    val right = start.copy(kneeR = left.kneeL, ankleR = left.ankleL, footR = left.footL)
    val cue = "Set the stack down and plant your foot before switching legs."
    return CoachRoutine(
        "home-gym-alternating-leg-curl", "Alternating standing leg curl", CoachView.SIDE,
        CoachProp.COUNTER, CoachEquipment.NONE, 8f,
        listOf(
            CoachKeyframe(0f, "Hold the frame", ROLLERS, BreathPhase.INHALE, start),
            CoachKeyframe(.22f, "Curl left", "Keep your thighs still.", BreathPhase.EXHALE, left),
            CoachKeyframe(.46f, "Lower", cue, BreathPhase.INHALE, start),
            CoachKeyframe(.54f, "Switch legs", cue, BreathPhase.INHALE, start),
            CoachKeyframe(.76f, "Curl right", "Keep your hips level.", BreathPhase.EXHALE, right),
            CoachKeyframe(1f, "Lower", cue, BreathPhase.INHALE, start),
        ),
        listOf(ROLLERS, cue), "Curl one heel toward your seat at a time. $cue",
    )
}

internal fun homeGymTargetZone(id: String): TargetZone = when (id) {
    "home-gym-rear-fly" -> TargetZone.SHOULDERS
    "home-gym-front-lunge", "home-gym-paused-leg-extension", "home-gym-alternating-leg-curl" -> TargetZone.GLUTES_LEGS
    "home-gym-paused-press" -> TargetZone.CHEST_ARMS
    "home-gym-butterfly-squeeze" -> TargetZone.CHEST_ARMS
    "home-gym-preacher-neutral-curl" -> TargetZone.CHEST_ARMS
    "home-gym-preacher-close-curl" -> TargetZone.CHEST_ARMS
    "home-gym-leg-squeeze" -> TargetZone.GLUTES_LEGS
    "home-gym-slow-leg-curl" -> TargetZone.GLUTES_LEGS
    "home-gym-high-curl" -> TargetZone.CHEST_ARMS
    "home-gym-reverse-wrist-curl" -> TargetZone.CHEST_ARMS
    "home-gym-front-squat" -> TargetZone.GLUTES_LEGS
    "home-gym-split-squat" -> TargetZone.GLUTES_LEGS
    "home-gym-side-lunge" -> TargetZone.GLUTES_LEGS
    "home-gym-side-bend" -> TargetZone.CORE_PELVIS
    "home-gym-seated-crunch" -> TargetZone.CORE_PELVIS
    "home-gym-high-chop" -> TargetZone.CORE_PELVIS
    "home-gym-leg-extension", "home-gym-single-leg-extension", "home-gym-leg-curl", "home-gym-cable-rdl", "home-gym-pull-through", "home-gym-cable-squat" -> TargetZone.GLUTES_LEGS
    "home-gym-cable-calf-raise" -> TargetZone.CALVES_ANKLES
    "home-gym-rope-crunch", "home-gym-pallof-press", "home-gym-wood-chop" -> TargetZone.CORE_PELVIS
    "home-gym-front-raise", "home-gym-lateral-raise", "home-gym-upright-row" -> TargetZone.SHOULDERS
    "home-gym-chest-press", "home-gym-single-arm-chest-press", "home-gym-butterfly", "home-gym-single-arm-butterfly", "home-gym-rope-pushdown", "home-gym-bar-pushdown", "home-gym-reverse-pushdown", "home-gym-overhead-extension", "home-gym-preacher-curl", "home-gym-preacher-hammer-curl", "home-gym-preacher-reverse-curl", "home-gym-single-arm-preacher-curl", "home-gym-cable-curl", "home-gym-cable-hammer-curl", "home-gym-cable-reverse-curl", "home-gym-wrist-curl" -> TargetZone.CHEST_ARMS
    else -> TargetZone.UPPER_BACK
}

/** Demos for the home gym stations. The cable is drawn from the pulley to the hands or ankle. */
internal fun homeGymRoutines(): List<CoachRoutine> = listOf(
    alternatingCurl(),
    cable("rear-fly", "Single-arm high cable reverse fly", p(.88f,.14f), STANDING,
        front(.55f,.36f,.44f,.41f,.63f,.53f,.63f,.41f),
        front(.17f,.34f,.29f,.34f,.63f,.53f,.63f,.41f),
        "Sweep out", "Keep a soft elbow and your torso still.", view = CoachView.FRONT),
    cable("front-lunge", "Cable forward lunge", p(.89f,.82f), STANDING,
        stand(.56f,.35f,.52f,.42f),
        side(p(.54f,.64f),p(.56f,.43f),p(.64f,.49f),p(.58f,.56f),
            p(.69f,.66f),p(.68f,.83f),p(.52f,.79f),p(.39f,.79f)).copy(footR = p(.46f,.85f)),
        "Step forward", "Keep the front heel down and push back to standing."),
    cable("paused-leg-extension", "Paused leg extension", p(.34f,.82f), ROLLERS,
        leg(.59f,.80f,.59f,.63f), leg(.74f,.66f,.59f,.62f),
        "Lift and pause", "Pause for two counts without locking your knees.",
        prop = CoachProp.CHAIR, anchor = CoachBandAnchor.POST_ANKLE, pause = true),
    cable("paused-press", "Paused machine chest press", p(.18f,.42f), SEATED,
        seat(.50f,.42f,.36f,.46f),
        seat(.67f,.41f,.55f,.43f),
        "Press and pause", "Keep your back on the pad and breathe through the pause.", prop = CoachProp.CHAIR, pause = true),
    cable("butterfly-squeeze", "Butterfly squeeze", p(.22f,.30f), SEATED,
        seat(.45f,.29f,.37f,.37f),
        seat(.64f,.32f,.54f,.41f),
        "Squeeze", "Hold the pads together for two counts with relaxed shoulders.", prop = CoachProp.CHAIR, pause = true),
    cable("preacher-neutral-curl", "V handle preacher curl", p(.86f,.82f), PADDED,
        seat(.67f,.54f,.55f,.47f),
        seat(.55f,.32f,.55f,.47f),
        "Curl inward", "Keep your palms facing each other.", support = preacherPad),
    cable("preacher-close-curl", "Close-grip slow preacher curl", p(.86f,.82f), PADDED,
        seat(.67f,.53f,.55f,.47f),
        seat(.57f,.30f,.55f,.47f),
        "Curl up", "Lower the bar over three counts.", support = preacherPad, pause = true),
    cable("leg-squeeze", "Short arc leg extension", p(.34f,.82f), ROLLERS,
        leg(.71f,.74f,.59f,.63f),
        leg(.75f,.65f,.59f,.63f),
        "Lift and pause", "Keep your hips seated and your knees soft.", prop = CoachProp.CHAIR, anchor = CoachBandAnchor.POST_ANKLE, pause = true),
    cable("slow-leg-curl", "Slow standing leg curl", p(.84f,.80f), ROLLERS,
        curl(.47f,.835f),
        curl(.32f,.64f),
        "Curl and pause", "Keep the thigh still and lower over three counts.", prop = CoachProp.COUNTER, anchor = CoachBandAnchor.POST_ANKLE, pause = true),
    cable("high-curl", "High cable biceps curl", p(.86f,.14f), STANDING,
        stand(.73f,.19f,.61f,.24f),
        stand(.57f,.16f,.61f,.24f),
        "Curl toward forehead", "Hold your elbows high and keep the bar clear of your face."),
    cable("reverse-wrist-curl", "Seated reverse wrist curl", p(.86f,.80f), SEATED,
        seat(.61f,.62f,.47f,.55f),
        seat(.60f,.56f,.47f,.55f),
        "Lift knuckles", "Rest your forearms on your thighs and move only your wrists.", prop = CoachProp.CHAIR),
    cable("front-squat", "Cable front squat", p(.86f,.82f), STANDING,
        stand(.54f,.32f,.56f,.43f),
        squat(.54f,.47f,.55f,.58f),
        "Sit down", "Keep the rope by your shoulders and heels down."),
    cable("split-squat", "Cable split squat", p(.86f,.82f), STANDING,
        stand(.57f,.34f,.52f,.42f, split = true),
        squat(.55f,.48f,.49f,.57f).copy(kneeR = p(.39f,.78f), ankleR = p(.28f,.80f), footR = p(.35f,.85f)),
        "Lower both knees", "Stay tall and press through your front foot."),
    cable("side-lunge", "Cable side lunge", p(.50f,.84f), STANDING,
        front(.46f,.34f,.37f,.41f,.54f,.34f,.63f,.41f),
        wideShift(),
        "Step out", "Sit back over the stepping foot and keep the other leg long.", view = CoachView.FRONT),
    cable("side-bend", "Cable side bend", p(.88f,.82f), STANDING,
        front(.37f,.53f,.36f,.41f,.64f,.53f,.63f,.41f),
        front(.42f,.50f,.41f,.37f,.72f,.58f,.71f,.45f).copy(head = p(.62f,.19f), neck = p(.59f,.25f), shoulderL = p(.48f,.27f), shoulderR = p(.64f,.33f)),
        "Tip sideways", "Slide the rope down your thigh and return upright.", view = CoachView.FRONT),
    cable("seated-crunch", "Seated cable crunch", p(.27f,.12f), SEATED,
        seat(.46f,.35f,.55f,.43f),
        side(p(.43f,.61f),p(.56f,.46f),p(.59f,.44f),p(.65f,.55f),p(.59f,.63f),p(.59f,.83f)),
        "Curl forward", "Keep your feet planted and your hips on the seat.", prop = CoachProp.CHAIR),
    cable("high-chop", "High to low cable chop", p(.88f,.14f), STANDING,
        front(.50f,.21f,.39f,.33f,.55f,.20f,.69f,.33f),
        front(.35f,.51f,.32f,.40f,.42f,.52f,.54f,.41f).copy(ankleR = p(.57f,.80f), footR = p(.51f,.85f)),
        "Pull across", "Turn your chest and hips together as you pivot.", view = CoachView.FRONT),
    cable("lat-pulldown", "Wide-grip lat pulldown", p(.80f, .14f), SEATED,
        seat(.53f,.15f,.50f,.27f), seat(.51f,.37f,.41f,.49f),
        "Pull down", "Bring the bar to your upper chest with your chest tall.", prop = CoachProp.CHAIR),
    cable("close-grip-pulldown", "Close-grip lat pulldown", p(.78f, .13f), SEATED,
        seat(.57f,.17f,.52f,.28f), seat(.52f,.43f,.44f,.51f),
        "Drive elbows down", "Keep your elbows close as the handle nears your chest.", prop = CoachProp.CHAIR),
    cable("underhand-pulldown", "Underhand lat pulldown", p(.82f, .17f), SEATED,
        seat(.55f,.18f,.47f,.27f), seat(.54f,.40f,.48f,.51f),
        "Pull to collarbones", "Keep your palms toward you and your wrists straight.", prop = CoachProp.CHAIR),
    cable("single-arm-pulldown", "Single-arm rope lat pulldown", p(.76f, .15f), SEATED,
        one(seat(.54f,.16f,.51f,.28f)), one(seat(.48f,.42f,.40f,.50f)),
        "Draw elbow down", "Stay upright and draw one elbow toward your hip.", prop = CoachProp.CHAIR),
    cable("scapular-pulldown", "Scapular pulldown", p(.80f, .12f), SEATED,
        seat(.51f,.14f,.47f,.26f), seat(.51f,.17f,.47f,.29f,dip = .02f),
        "Shoulders down", "Keep your arms straight and move only your shoulders.", prop = CoachProp.CHAIR),
    cable("straight-arm-pulldown", "Straight-arm cable pulldown", p(.86f, .14f), STANDING,
        stand(.69f,.20f,.58f,.24f), stand(.57f,.52f,.53f,.40f),
        "Sweep down", "Sweep the bar in a wide arc with your ribs down."),
    cable("face-pull", "Cable face pull", p(.88f, .22f), STANDING,
        stand(.72f,.25f,.60f,.27f), stand(.55f,.20f,.42f,.24f),
        "Pull to forehead", "Lead with high elbows and spread the rope ends."),
    cable("rope-pushdown", "Rope triceps pushdown", p(.72f, .13f), STANDING,
        stand(.60f,.39f,.50f,.42f), stand(.56f,.54f,.50f,.42f),
        "Push down", "Keep your elbows still and part the rope at the bottom."),
    cable("bar-pushdown", "Straight-bar triceps pushdown", p(.76f, .15f), STANDING,
        stand(.62f,.38f,.50f,.41f), stand(.58f,.53f,.51f,.42f),
        "Press down", "Keep your shoulders down and your elbows by your ribs."),
    cable("reverse-pushdown", "Reverse-grip triceps pushdown", p(.70f, .17f), STANDING,
        stand(.61f,.41f,.49f,.42f), stand(.55f,.55f,.49f,.42f),
        "Straighten arms", "Keep your palms up and move only your forearms."),
    cable("overhead-extension", "Overhead rope triceps extension", p(.14f, .16f), STANDING,
        stand(.41f,.20f,.54f,.18f), stand(.64f,.08f,.57f,.19f),
        "Extend arms", "Keep your upper arms still beside your ears."),
    cable("rope-crunch", "Kneeling rope crunch", p(.78f, .14f), KNEELING,
        kneel(.47f,.44f,.55f,.34f,.56f,.45f), kneel(.58f,.55f,.68f,.54f,.62f,.66f),
        "Curl down", "Curl your ribs toward your hips and keep your hips still.", prop = CoachProp.MAT),
    cable("chest-press", "Seated machine chest press", p(.18f, .42f), SEATED,
        seat(.50f,.42f,.36f,.46f), seat(.68f,.40f,.56f,.42f),
        "Press forward", "Press evenly and stop just before your elbows lock.", prop = CoachProp.CHAIR),
    cable("single-arm-chest-press", "Single-arm machine chest press", p(.20f, .44f), SEATED,
        one(seat(.49f,.43f,.36f,.47f)), one(seat(.68f,.42f,.56f,.44f)),
        "Press one arm", "Keep both shoulders against the back pad.", prop = CoachProp.CHAIR),
    cable("butterfly", "Seated butterfly", p(.22f, .30f), SEATED,
        seat(.46f,.29f,.37f,.37f), seat(.65f,.31f,.55f,.40f),
        "Bring pads together", "Squeeze the pads together without rounding your shoulders.", prop = CoachProp.CHAIR),
    cable("single-arm-butterfly", "Single-arm butterfly", p(.24f, .33f), SEATED,
        one(seat(.45f,.30f,.37f,.39f)), one(seat(.65f,.34f,.54f,.42f)),
        "Sweep one pad", "Keep your body still as one pad moves to the middle.", prop = CoachProp.CHAIR),
    cable("preacher-curl", "Cable preacher curl", p(.86f, .82f), PADDED,
        seat(.68f,.52f,.55f,.47f), seat(.56f,.31f,.55f,.47f),
        "Curl up", "Keep your upper arms resting on the pad.", support = preacherPad),
    cable("preacher-hammer-curl", "Cable preacher hammer curl", p(.84f, .78f), PADDED,
        seat(.67f,.55f,.55f,.48f), seat(.53f,.33f,.55f,.48f),
        "Curl the rope", "Keep your thumbs up and your wrists straight.", support = preacherPad),
    cable("preacher-reverse-curl", "Cable preacher reverse curl", p(.82f, .80f), PADDED,
        seat(.69f,.50f,.56f,.46f), seat(.60f,.31f,.56f,.46f),
        "Curl palms down", "Keep your wrists flat from bottom to top.", support = preacherPad),
    cable("single-arm-preacher-curl", "Single-arm cable preacher curl", p(.88f, .80f), PADDED,
        one(seat(.67f,.53f,.55f,.47f)), one(seat(.54f,.32f,.55f,.47f)),
        "Curl one arm", "Rest your free hand and move only the working arm.", support = preacherPad),
    cable("leg-extension", "Seated leg extension", p(.34f, .82f), ROLLERS,
        leg(.59f,.80f,.59f,.63f), leg(.74f,.66f,.59f,.62f),
        "Straighten knees", "Keep your hips on the seat and do not snap your knees.", prop = CoachProp.CHAIR, anchor = CoachBandAnchor.POST_ANKLE),
    cable("single-leg-extension", "Single-leg extension", p(.30f, .80f), ROLLERS,
        oneleg(leg(.58f,.80f,.59f,.63f)), oneleg(leg(.73f,.65f,.59f,.62f)),
        "Straighten one knee", "Move one leg and keep your hips level.", prop = CoachProp.CHAIR, anchor = CoachBandAnchor.POST_ANKLE),
    cable("leg-curl", "Standing leg curl", p(.84f, .80f), ROLLERS,
        curl(.47f,.835f), curl(.33f,.62f),
        "Bend the knee", "Keep your knees side by side and your lower back still.", prop = CoachProp.COUNTER, anchor = CoachBandAnchor.POST_ANKLE),
    cable("seated-row", "Seated close-grip cable row", p(.88f, .72f), FLOOR_ROW,
        floorRow(.64f,.63f,.52f,.64f), floorRow(.46f,.69f,.30f,.68f),
        "Row to stomach", "Drive your elbows back and keep your trunk still."),
    cable("wide-row", "Seated wide-grip cable row", p(.86f, .74f), FLOOR_ROW,
        floorRow(.64f,.60f,.52f,.60f), floorRow(.48f,.60f,.31f,.58f),
        "Row wide", "Keep your elbows wide and your shoulders down."),
    cable("underhand-row", "Seated underhand cable row", p(.90f, .76f), FLOOR_ROW,
        floorRow(.63f,.67f,.51f,.67f), floorRow(.45f,.73f,.31f,.71f),
        "Row to waist", "Keep your elbows brushing your sides."),
    cable("high-row", "Seated rope high row", p(.84f, .78f), FLOOR_ROW,
        floorRow(.63f,.59f,.51f,.61f), floorRow(.48f,.55f,.32f,.53f),
        "Pull high", "Keep your elbows high and squeeze your shoulder blades."),
    cable("single-arm-row", "Single-arm standing cable row", p(.88f, .70f), STANDING,
        one(stand(.70f,.40f,.59f,.38f,split = true)), one(stand(.53f,.41f,.37f,.39f,split = true)),
        "Row one arm", "Keep your shoulders square to the pulley."),
    cable("cable-curl", "Standing cable curl", p(.80f, .82f), STANDING,
        stand(.56f,.52f,.50f,.41f), stand(.59f,.31f,.50f,.41f),
        "Curl up", "Curl without swinging and lower for three seconds."),
    cable("cable-hammer-curl", "Cable rope hammer curl", p(.78f, .80f), STANDING,
        stand(.54f,.53f,.49f,.41f), stand(.56f,.30f,.49f,.41f),
        "Curl the rope", "Keep your palms facing each other."),
    cable("cable-reverse-curl", "Cable reverse curl", p(.84f, .83f), STANDING,
        stand(.58f,.51f,.50f,.41f), stand(.63f,.34f,.51f,.41f),
        "Curl palms down", "Keep your wrists flat and your elbows still."),
    cable("wrist-curl", "Seated cable wrist curl", p(.86f, .80f), SEATED,
        seat(.60f,.62f,.47f,.55f), seat(.57f,.55f,.47f,.55f),
        "Curl the wrists", "Keep your forearms resting and move only your wrists.", prop = CoachProp.CHAIR),
    cable("upright-row", "Cable upright row", p(.76f, .84f), STANDING,
        stand(.57f,.52f,.51f,.41f), stand(.57f,.34f,.62f,.29f),
        "Lift to chest", "Keep your elbows at or below your shoulders."),
    cable("front-raise", "Cable front raise", p(.84f, .82f), STANDING,
        stand(.54f,.53f,.50f,.41f), stand(.73f,.29f,.61f,.30f),
        "Raise forward", "Stop at shoulder height without leaning back."),
    cable("lateral-raise", "Single-arm cable lateral raise", p(.84f, .82f), STANDING,
        front(.40f,.53f,.37f,.40f,.63f,.53f,.63f,.41f), front(.16f,.32f,.29f,.30f,.63f,.53f,.63f,.41f),
        "Raise to the side", "Lead with a soft elbow and do not shrug.", view = CoachView.FRONT),
    cable("cable-shrug", "Cable shrug", p(.72f, .83f), STANDING,
        stand(.55f,.53f,.50f,.41f), stand(.55f,.49f,.50f,.37f,dip = -.035f),
        "Shrug up", "Lift straight up without rolling your shoulders."),
    cable("cable-rdl", "Cable Romanian deadlift", p(.86f, .82f), STANDING,
        stand(.55f,.52f,.51f,.41f), hinge(.59f,.66f,.59f,.54f),
        "Hips back", "Slide your hips back and keep your back flat."),
    cable("pull-through", "Cable pull-through", p(.12f, .80f), STANDING,
        hinge(.42f,.65f,.50f,.55f), stand(.53f,.51f,.50f,.40f),
        "Drive hips forward", "Let your hips move the rope while your arms stay long."),
    cable("cable-squat", "Cable squat", p(.88f, .80f), STANDING,
        stand(.62f,.46f,.50f,.41f), squat(.70f,.49f,.58f,.55f),
        "Sit down", "Keep your heels down and your chest tall."),
    cable("cable-calf-raise", "Cable calf raise", p(.82f, .84f), STANDING,
        stand(.54f,.54f,.49f,.42f), raise(),
        "Lift your heels", "Rise straight up and pause at the top."),
    cable("pallof-press", "Cable Pallof press", p(.88f, .82f), STANDING,
        front(.47f,.40f,.36f,.44f,.53f,.40f,.64f,.44f), front(.485f,.33f,.40f,.38f,.515f,.33f,.60f,.38f),
        "Press out", "Keep your chest facing forward and resist the pull.", view = CoachView.FRONT),
    cable("wood-chop", "Cable wood chop", p(.88f, .82f), STANDING,
        front(.54f,.50f,.47f,.40f,.62f,.52f,.64f,.41f), front(.30f,.20f,.32f,.31f,.38f,.17f,.50f,.22f),
        "Lift across", "Turn your shoulders and hips together with long arms.", view = CoachView.FRONT),
)
