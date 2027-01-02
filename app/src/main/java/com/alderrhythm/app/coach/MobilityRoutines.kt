package com.alderrhythm.app.coach

import com.alderrhythm.app.coach.DrillPoses.side
import com.alderrhythm.app.coach.DrillPoses.seat
import com.alderrhythm.app.coach.DrillPoses.stand
import com.alderrhythm.app.coach.DrillPoses.hinge
import com.alderrhythm.app.coach.DrillPoses.curl
import com.alderrhythm.app.coach.DrillPoses.front
import com.alderrhythm.app.coach.DrillPoses.wideShift
import com.alderrhythm.app.engine.MovementRole
import com.alderrhythm.app.engine.mobilityDrills

private fun p(x: Float, y: Float) = Vec2(x, y)

internal fun mobilityRoutines(): List<CoachRoutine> {
    val drills = mobilityDrills.associateBy { it.exercise.id }
    fun demo(
        id: String, start: CoachPose, end: CoachPose, action: String,
        prop: CoachProp = CoachProp.NONE, view: CoachView = CoachView.SIDE,
        alternate: Boolean = false,
    ): CoachRoutine {
        val movement = drills.getValue(id)
        val exercise = movement.exercise
        val stretch = movement.role == MovementRole.COOL_DOWN
        val setup = exercise.directions.substringBefore(". ") + "."
        val cue = exercise.directions.substringAfter(". ")
        val frames = buildList {
            add(CoachKeyframe(0f, "Start", setup, BreathPhase.INHALE, start))
            if (alternate) {
                add(CoachKeyframe(.25f, action, cue, BreathPhase.EXHALE, end))
                add(CoachKeyframe(.5f, "Return", setup, BreathPhase.INHALE, start))
                val other = if (view == CoachView.FRONT) {
                    fun mirror(point: Vec2) = p(1f - point.x, point.y)
                    start.copy(handR = mirror(end.handL), elbowR = mirror(end.elbowL),
                        kneeR = mirror(end.kneeL), ankleR = mirror(end.ankleL), footR = mirror(end.footL))
                } else {
                    end.copy(kneeR = end.kneeL, ankleR = end.ankleL, footR = end.footL,
                        kneeL = start.kneeL, ankleL = start.ankleL, footL = start.footL)
                }
                add(CoachKeyframe(.75f, "Other side", cue, BreathPhase.EXHALE, other))
            } else if (stretch) {
                add(CoachKeyframe(.22f, action, cue, BreathPhase.EXHALE, end))
                add(CoachKeyframe(.56f, "Breathe in", cue, BreathPhase.INHALE, end.copy(chestExpansion = .022f)))
                add(CoachKeyframe(.88f, "Relax", cue, BreathPhase.EXHALE, end))
            } else {
                add(CoachKeyframe(.5f, action, cue, BreathPhase.EXHALE, end))
            }
            add(CoachKeyframe(1f, "Return slowly", setup, BreathPhase.INHALE, start))
        }
        return CoachRoutine(id, exercise.name, view, prop, CoachEquipment.NONE,
            if (stretch) 8f else if (alternate) 5f else 3.6f, frames,
            listOf(setup, cue), "${exercise.name}. ${exercise.directions}")
    }

    val relaxed = stand(.51f,.54f,.49f,.42f)
    val open = front(.31f,.52f,.36f,.40f,.69f,.52f,.64f,.40f)
    val seated = seat(.57f,.60f,.46f,.51f)
    val supported = curl(.47f,.835f)
    val forward = side(p(.43f,.61f),p(.54f,.42f),p(.62f,.61f),p(.58f,.52f),p(.59f,.63f),p(.59f,.83f))
    val split = stand(.70f,.40f,.60f,.39f, split = true)
    val wide = open.copy(ankleL = p(.29f,.83f), footL = p(.26f,.85f), ankleR = p(.65f,.83f), footR = p(.68f,.85f))
    val chair = CoachProp.CHAIR
    val counter = CoachProp.COUNTER
    val sitting = open.copy(head = p(.50f,.27f), neck = p(.50f,.34f),
        shoulderL = p(.415f,.38f), shoulderR = p(.585f,.38f), pelvis = p(.50f,.60f),
        elbowL = p(.37f,.50f), elbowR = p(.63f,.50f), handL = p(.43f,.61f), handR = p(.57f,.61f))
    val loose = seat(.45f,.64f,.43f,.51f)
    return listOf(
        demo("warm-neck", loose, loose.copy(head = p(.457f,.29f)), "Nod gently", chair),
        demo("cool-neck", sitting, sitting.copy(head = p(.524f,.27f)), "Tilt gently", chair, CoachView.FRONT),
        demo("warm-traps", loose, seat(.45f,.61f,.43f,.48f, dip = -.025f),
            "Lift shoulders", chair),
        demo("cool-traps", seated.copy(shoulderElevation = .018f), seated, "Let shoulders drop", chair),
        demo("warm-obliques", sitting, sitting.copy(handL = p(.405f,.64f), elbowL = p(.405f,.51f)),
            "Brace gently", chair, CoachView.FRONT, alternate = true),
        demo("cool-obliques", sitting, sitting.copy(handL = p(.44f,.51f), handR = p(.56f,.51f),
            elbowL = p(.34f,.49f), elbowR = p(.66f,.49f)), "Breathe wide", chair, CoachView.FRONT),
        demo("warm-lower-back", stand(.48f,.50f,.39f,.41f), hinge(.41f,.54f,.43f,.42f), "Hips back"),
        demo("cool-lower-back", seated, forward.copy(handL = p(.66f,.62f), handR = p(.65f,.62f),
            elbowL = p(.54f,.57f), elbowR = p(.53f,.57f)), "Rest forearms", chair),
        demo("warm-abductors", open, open.copy(ankleL = p(.32f,.79f), footL = p(.28f,.85f)),
            "Tap out", view = CoachView.FRONT, alternate = true),
        demo("cool-abductors", sitting, sitting.copy(kneeL = p(.55f,.56f), ankleL = p(.62f,.71f),
            footL = p(.65f,.75f), handL = p(.51f,.55f), handR = p(.56f,.56f)),
            "Cross thighs", chair, CoachView.FRONT),
        demo("warm-chest", front(.17f,.36f,.29f,.32f,.83f,.36f,.71f,.32f),
            front(.49f,.35f,.34f,.36f,.51f,.35f,.66f,.36f), "Sweep together", view = CoachView.FRONT),
        demo("cool-chest", relaxed, stand(.35f,.51f,.41f,.40f), "Reach back"),
        demo("warm-back", stand(.73f,.30f,.61f,.30f), stand(.49f,.40f,.37f,.38f), "Pull back"),
        demo("cool-back", stand(.59f,.34f,.52f,.42f), stand(.74f,.32f,.61f,.32f), "Reach forward"),
        demo("warm-lats", front(.34f,.06f,.34f,.17f,.66f,.06f,.66f,.17f),
            front(.30f,.25f,.35f,.37f,.70f,.25f,.65f,.37f), "Draw elbows down", view = CoachView.FRONT),
        demo("cool-lats", seated, forward.copy(handL = p(.74f,.26f), handR = p(.73f,.26f),
            elbowL = p(.64f,.34f), elbowR = p(.63f,.34f)), "Reach long", chair),
        demo("warm-shoulders", front(.44f,.35f,.39f,.41f,.56f,.35f,.61f,.41f),
            front(.36f,.21f,.29f,.32f,.64f,.21f,.71f,.32f), "Lift elbows", view = CoachView.FRONT),
        demo("cool-shoulders", open, front(.57f,.29f,.49f,.40f,.49f,.41f,.62f,.40f),
            "Cradle elbow", view = CoachView.FRONT),
        demo("warm-biceps", relaxed, stand(.56f,.31f,.50f,.42f).copy(gripAngleL = 90f, gripAngleR = 90f), "Curl palms up"),
        demo("cool-biceps", open, front(.23f,.46f,.32f,.38f,.77f,.46f,.68f,.38f)
            .copy(gripAngleL = 60f, gripAngleR = -60f), "Open palms", view = CoachView.FRONT),
        demo("warm-triceps", hinge(.56f,.56f,.45f,.50f), hinge(.34f,.55f,.45f,.50f), "Straighten elbows"),
        demo("cool-triceps", front(.39f,.05f,.40f,.16f,.63f,.53f,.62f,.40f),
            front(.50f,.21f,.40f,.14f,.63f,.53f,.62f,.40f),
            "Let elbow rise", view = CoachView.FRONT),
        demo("warm-wrists", seat(.61f,.63f,.47f,.55f), seat(.60f,.56f,.47f,.55f)
            .copy(gripAngleL = 55f, gripAngleR = 55f), "Lift hands", chair),
        demo("cool-wrists", seat(.61f,.58f,.48f,.55f), seat(.61f,.65f,.48f,.55f)
            .copy(gripAngleL = -55f, gripAngleR = -55f), "Relax fingers", chair),
        demo("warm-core", seat(.56f,.56f,.46f,.50f), seated.copy(chestExpansion = .018f), "Press down", chair),
        demo("cool-core", seat(.48f,.52f,.38f,.50f), seat(.51f,.52f,.40f,.49f), "Soften belly", chair),
        demo("warm-glutes", seated, forward, "Tip forward", chair),
        demo("cool-glutes", seated, forward.copy(ankleL = p(.56f,.59f), footL = p(.64f,.60f),
            kneeL = p(.47f,.49f)), "Rest ankle on thigh", chair),
        demo("warm-quads", seated, seated.copy(ankleL = p(.74f,.68f), footL = p(.78f,.62f)),
            "Straighten one knee", chair, alternate = true),
        demo("cool-quads", supported.copy(handL = p(.45f,.54f)), curl(.38f,.55f)
            .copy(handL = p(.38f,.55f), elbowL = p(.39f,.42f)),
            "Hold ankle", counter),
        demo("warm-hamstrings", supported, curl(.34f,.69f), "Lift heel", counter, alternate = true),
        demo("cool-hamstrings", seated, forward.copy(ankleL = p(.69f,.81f), footL = p(.73f,.75f)),
            "Reach heel forward", chair),
        demo("warm-hips", supported, supported.copy(ankleL = p(.32f,.79f), footL = p(.39f,.85f)),
            "Tap back", counter, alternate = true),
        demo("cool-hips", split, split.copy(ankleR = p(.29f,.78f), footR = p(.35f,.85f),
            pelvis = p(.50f,.54f)), "Settle hips", counter),
        demo("warm-adductors", wide, wideShift().copy(ankleL = wide.ankleL, footL = wide.footL),
            "Shift sideways", view = CoachView.FRONT),
        demo("cool-adductors", seated, forward.copy(ankleL = p(.62f,.83f), ankleR = p(.56f,.83f),
            kneeL = p(.62f,.64f), kneeR = p(.56f,.64f)), "Lean forward", chair),
        demo("warm-calves", seated, seated.copy(ankleL = p(.61f,.78f), ankleR = p(.60f,.78f)),
            "Lift heels", chair),
        demo("cool-calves", split, split.copy(pelvis = p(.51f,.56f), kneeR = p(.49f,.69f),
            shoulderL = p(.53f,.34f), shoulderR = p(.52f,.34f)), "Bend knees gently", counter),
    )
}
