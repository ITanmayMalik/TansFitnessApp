package com.alderrhythm.app.coach

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Each entry is deliberately mapped to its instructed setup, grip and motion. */
internal fun referenceEquipmentRoutines(): List<CoachRoutine> =
    referenceCurlRoutines() + referenceOverheadPressRoutines() + referenceBenchPressRoutines() +
        referenceTricepsRoutines() + referenceLowerBodyRoutines() + referenceRowRoutines() + referenceRaiseRoutines() + referenceBandRoutines()

internal fun ep(x: Float, y: Float) = Vec2(x, y)
internal fun Vec2.offset(x: Float = 0f, y: Float = 0f) = Vec2(this.x + x, this.y + y)
internal fun polar(origin: Vec2, length: Float, angle: Float): Vec2 {
    val radians = angle * PI / 180.0
    return origin.offset((sin(radians) * length).toFloat(), (cos(radians) * length).toFloat())
}

/** Joint angles are measured clockwise from down, in the coach's projected plane. */
internal fun equipmentPose(
    hip: Vec2 = ep(.50f, .51f), spine: Float = 180f, front: Boolean = false,
    upperL: Float = 0f, foreL: Float = 0f,
    upperR: Float = upperL, foreR: Float = foreL,
    kneeL: Vec2 = ep(.45f, .677f), ankleL: Vec2 = ep(.45f, .843f),
    kneeR: Vec2 = ep(.55f, .677f), ankleR: Vec2 = ep(.55f, .843f),
    gripL: Float = 0f, gripR: Float = gripL,
): CoachPose {
    val shoulder = polar(hip, BodyModel.TORSO, spine)
    val shL = shoulder.offset(if (front) -.085f else .008f)
    val shR = shoulder.offset(if (front) .085f else -.008f)
    val elL = polar(shL, BodyModel.UPPER_ARM, upperL)
    val elR = polar(shR, BodyModel.UPPER_ARM, upperR)
    val neck = polar(shoulder, BodyModel.NECK, spine)
    return CoachPose(polar(neck, BodyModel.HEAD_CENTER, spine), neck, shL, shR,
        elL, elR, polar(elL, BodyModel.FOREARM, foreL), polar(elR, BodyModel.FOREARM, foreR),
        hip, kneeL, kneeR, ankleL, ankleR,
        ankleL.offset(if (front) -.025f else .08f, .017f),
        ankleR.offset(if (front) .025f else .08f, .017f),
        gripAngleL = gripL, gripAngleR = gripR)
}

internal fun equipRoutine(
    id: String, equipment: CoachEquipment, poses: List<CoachPose>, setup: String, cue: String,
    view: CoachView = CoachView.SIDE, support: CoachSupport? = null,
    seconds: Float = 5f,
): CoachRoutine = CoachRoutine(
    exerciseId = id, title = id.replace('_', ' '), view = view,
    prop = if (support == null) CoachProp.NONE else CoachProp.BENCH,
    equipment = equipment, cycleSeconds = seconds,
    keyframes = poses.mapIndexed { index, pose ->
        val action = when (index) { 0 -> setup; poses.lastIndex -> "Return with control"; else -> cue }
        CoachKeyframe(index.toFloat() / poses.lastIndex, action, action,
            if (index == 1) BreathPhase.EXHALE else BreathPhase.INHALE, pose)
    },
    formChecklist = listOf(setup, cue), accessibilityDescription = id.replace('_', ' ') + ". $setup $cue", support = support,
)

private enum class CurlSeat { STAND, SEATED, INCLINE, PRONE, PREACHER, CONCENTRATION, STAND_PREACHER, HINGE, SUPINE }
private enum class CurlGrip { SUPINATED, HAMMER, REVERSE, ROTATING, ZOTTMAN, CROSS, INNER, DRAG }
private data class CurlSpec(
    val id: String, val equipment: CoachEquipment = CoachEquipment.DUMBBELL_PAIR,
    val seat: CurlSeat = CurlSeat.STAND, val grip: CurlGrip = CurlGrip.SUPINATED,
    val alternate: Boolean = false, val single: Boolean = false, val width: Float = .10f,
)

private fun referenceCurlRoutines(): List<CoachRoutine> {
    val db = CoachEquipment.DUMBBELL_PAIR
    val one = CoachEquipment.DUMBBELL_SINGLE
    val bar = CoachEquipment.BARBELL
    val ez = CoachEquipment.EZ_BAR
    val specs = listOf(
        CurlSpec("Alternate_Hammer_Curl", grip = CurlGrip.HAMMER, alternate = true),
        CurlSpec("Alternate_Incline_Dumbbell_Curl", seat = CurlSeat.INCLINE, grip = CurlGrip.ROTATING, alternate = true),
        CurlSpec("Barbell_Curl", bar),
        CurlSpec("Barbell_Curls_Lying_Against_An_Incline", bar, CurlSeat.PRONE),
        CurlSpec("Close-Grip_EZ_Bar_Curl", ez, width = .065f),
        CurlSpec("Close-Grip_Standing_Barbell_Curl", bar, width = .060f),
        CurlSpec("Concentration_Curls", one, CurlSeat.CONCENTRATION, single = true),
        CurlSpec("Cross_Body_Hammer_Curl", grip = CurlGrip.CROSS, alternate = true),
        CurlSpec("Drag_Curl", bar, grip = CurlGrip.DRAG),
        CurlSpec("Dumbbell_Alternate_Bicep_Curl", grip = CurlGrip.ROTATING, alternate = true),
        CurlSpec("Dumbbell_Bicep_Curl", grip = CurlGrip.ROTATING),
        CurlSpec("Dumbbell_Prone_Incline_Curl", db, CurlSeat.PRONE),
        CurlSpec("EZ-Bar_Curl", ez),
        CurlSpec("Hammer_Curls", grip = CurlGrip.HAMMER),
        CurlSpec("Incline_Dumbbell_Curl", db, CurlSeat.INCLINE, CurlGrip.ROTATING),
        CurlSpec("Incline_Hammer_Curls", db, CurlSeat.INCLINE, CurlGrip.HAMMER),
        CurlSpec("Incline_Inner_Biceps_Curl", db, CurlSeat.INCLINE, CurlGrip.INNER),
        CurlSpec("Lying_Supine_Dumbbell_Curl", db, CurlSeat.SUPINE, CurlGrip.ROTATING),
        CurlSpec("One_Arm_Dumbbell_Preacher_Curl", one, CurlSeat.PREACHER, single = true),
        CurlSpec("Reverse_Barbell_Curl", bar, grip = CurlGrip.REVERSE),
        CurlSpec("Seated_Close-Grip_Concentration_Barbell_Curl", bar, CurlSeat.CONCENTRATION, width = .065f),
        CurlSpec("Seated_Dumbbell_Curl", db, CurlSeat.SEATED, CurlGrip.ROTATING),
        CurlSpec("Seated_Dumbbell_Inner_Biceps_Curl", db, CurlSeat.SEATED, CurlGrip.INNER),
        CurlSpec("Standing_Concentration_Curl", one, CurlSeat.HINGE, single = true),
        CurlSpec("Standing_Dumbbell_Reverse_Curl", grip = CurlGrip.REVERSE),
        CurlSpec("Standing_Inner-Biceps_Curl", grip = CurlGrip.INNER),
        CurlSpec("Standing_One-Arm_Dumbbell_Curl_Over_Incline_Bench", one, CurlSeat.STAND_PREACHER, single = true, width = .085f),
        CurlSpec("Two-Arm_Dumbbell_Preacher_Curl", db, CurlSeat.PREACHER),
        CurlSpec("Wide-Grip_Standing_Barbell_Curl", bar, width = .16f),
        CurlSpec("Zottman_Curl", grip = CurlGrip.ZOTTMAN),
        CurlSpec("Zottman_Preacher_Curl", db, CurlSeat.PREACHER, CurlGrip.ZOTTMAN),
    )
    return specs.map { spec ->
        val front = spec.seat in listOf(CurlSeat.STAND, CurlSeat.SEATED)
        val hip = when (spec.seat) {
            CurlSeat.STAND -> ep(.5f, .51f)
            CurlSeat.STAND_PREACHER, CurlSeat.HINGE -> ep(.43f, .51f)
            CurlSeat.PRONE -> ep(.40f, .62f)
            CurlSeat.SUPINE -> ep(.57f, .62f)
            else -> ep(.46f, .64f)
        }
        val spine = when (spec.seat) {
            CurlSeat.INCLINE -> 204f
            CurlSeat.PRONE -> 133f
            CurlSeat.SUPINE -> 270f
            CurlSeat.HINGE -> 120f
            CurlSeat.CONCENTRATION, CurlSeat.STAND_PREACHER -> 155f
            else -> 180f
        }
        val upper = when (spec.seat) {
            CurlSeat.PREACHER, CurlSeat.STAND_PREACHER -> 40f
            CurlSeat.CONCENTRATION -> 15f
            CurlSeat.PRONE, CurlSeat.SUPINE -> 0f
            CurlSeat.INCLINE -> -12f
            else -> if (front) -12f else 0f
        }
        val supination = spec.grip in listOf(CurlGrip.ROTATING, CurlGrip.INNER, CurlGrip.ZOTTMAN)
        fun pose(left: Float, right: Float, reverse: Boolean = false): CoachPose {
            val lowAngle = if (front) -5f else 5f
            val peakAngle = when (spec.grip) { CurlGrip.CROSS -> 143f; CurlGrip.INNER -> -150f; else -> 167f }
            fun wrist(amount: Float): Float = when (spec.grip) {
                CurlGrip.HAMMER, CurlGrip.CROSS -> 90f
                CurlGrip.REVERSE -> 180f
                CurlGrip.ZOTTMAN -> if (reverse) 180f else 90f * (1f - amount)
                else -> if (supination) 90f * (1f - amount) else 0f
            }
            val seated = spec.seat !in listOf(CurlSeat.STAND, CurlSeat.STAND_PREACHER, CurlSeat.HINGE)
            val kneeL = if (seated) hip.offset(if (front) -.14f else .16f, .03f) else ep(.445f, .677f)
            val kneeR = if (seated) hip.offset(if (front) .14f else .15f, .03f) else ep(.555f, .677f)
            val ankleL = kneeL.offset(0f, .166f)
            val ankleR = kneeR.offset(0f, .166f)
            var result = equipmentPose(hip, spine, front,
                upperL = upper - if (spec.grip == CurlGrip.DRAG) 30f * left else 0f,
                foreL = lowAngle + (peakAngle - lowAngle) * left,
                upperR = if (front) -upper + if (spec.grip == CurlGrip.DRAG) 30f * right else 0f else upper,
                foreR = if (front) -(lowAngle + (peakAngle - lowAngle) * right) else lowAngle + (peakAngle - lowAngle) * right,
                kneeL = kneeL, kneeR = kneeR, ankleL = ankleL, ankleR = ankleR,
                gripL = wrist(left), gripR = -wrist(right))
            if (front) {
                // Hand spacing is specified by the actual narrow, standard or wide grip.
                val sh = result.shoulderL.lerp(result.shoulderR, .5f)
                result = result.copy(handL = result.handL.copy(x = sh.x - spec.width + when(spec.grip) {
                        CurlGrip.CROSS -> .17f*left; CurlGrip.INNER -> -.075f*left; else -> 0f }),
                    handR = result.handR.copy(x = sh.x + spec.width - when(spec.grip) {
                        CurlGrip.CROSS -> .17f*right; CurlGrip.INNER -> -.075f*right; else -> 0f }))
            }
            if (front && seated) result=result.copy(thighProjectionL=.58f,thighProjectionR=.58f)
            if (spec.single) result = result.copy(elbowR = hip.offset(.10f, -.08f), handR = kneeR.offset(0f, -.025f))
            if (spec.seat == CurlSeat.SUPINE) result = result.copy(kneeL = hip.offset(.16f,.03f), kneeR = hip.offset(.15f,.03f))
            return result
        }
        val start = pose(0f,0f)
        val peak = pose(1f, if (spec.alternate || spec.single) 0f else 1f)
        val poses = if (spec.alternate) listOf(start, peak, start, pose(0f,1f), start)
            else if (spec.grip == CurlGrip.ZOTTMAN) listOf(start, peak, pose(1f,1f,true), pose(0f,0f,true), start)
            else listOf(start, peak, peak, start)
        val support = when (spec.seat) {
            CurlSeat.STAND, CurlSeat.HINGE -> null
            CurlSeat.PRONE -> CoachSupport(ep(.36f,.65f),ep(.65f,.35f))
            CurlSeat.INCLINE -> CoachSupport(ep(.50f,.68f),ep(.31f,.24f))
            CurlSeat.PREACHER, CurlSeat.STAND_PREACHER -> CoachSupport(ep(.48f,.42f),ep(.70f,.64f))
            CurlSeat.SUPINE -> CoachSupport(ep(.25f,.65f),ep(.64f,.65f))
            else -> CoachSupport(ep(.30f,.67f),ep(.62f,.67f))
        }
        val setup = when (spec.seat) {
            CurlSeat.HINGE -> "Hinge forward and let your working upper arm hang straight down."
            CurlSeat.STAND -> "Stand tall and keep your upper arms beside your ribs."
            CurlSeat.SEATED -> "Sit upright on the bench with your feet planted."
            CurlSeat.INCLINE -> "Rest against the incline bench and let your upper arms hang."
            CurlSeat.PRONE -> "Lie chest down on the incline bench; keep your upper arms still."
            CurlSeat.PREACHER, CurlSeat.STAND_PREACHER -> "Support your upper arms on the angled pad."
            CurlSeat.CONCENTRATION -> "Brace your elbow against the inside of your thigh."
            CurlSeat.SUPINE -> "Lie back on the bench with your upper arms pointing down."
        }
        val cue = when (spec.grip) {
            CurlGrip.HAMMER -> "Curl without turning your palms inward or outward."
            CurlGrip.REVERSE -> "Keep your palms down as you curl and lower."
            CurlGrip.ZOTTMAN -> "Curl palms up, turn palms down at the top, then lower."
            CurlGrip.CROSS -> "Curl one dumbbell toward the opposite shoulder."
            CurlGrip.INNER -> "Curl outward, turning your palms up without moving your upper arms."
            CurlGrip.DRAG -> "Slide the bar close to your torso as your elbows travel back."
            else -> "Bend your elbows to curl the weight; lower without swinging."
        }
        equipRoutine(spec.id, spec.equipment, poses, setup, cue,
            if (front) CoachView.FRONT else CoachView.SIDE, support, if (spec.alternate) 7f else 5f)
    }
}


private enum class PressStyle { STANDARD, NEUTRAL, ARNOLD, ALTERNATE, SEESAW, BEHIND, BRADFORD, SIDE, PARA }
private data class PressSpec(val id: String, val equipment: CoachEquipment,
    val seated: Boolean = false, val single: Boolean = false,
    val style: PressStyle = PressStyle.STANDARD, val sideView: Boolean = false, val floor: Boolean = false)

private fun referenceOverheadPressRoutines(): List<CoachRoutine> {
    val db = CoachEquipment.DUMBBELL_PAIR
    val one = CoachEquipment.DUMBBELL_SINGLE
    val bar = CoachEquipment.BARBELL
    val kb = CoachEquipment.KETTLEBELL
    val pair = CoachEquipment.KETTLEBELL_PAIR
    val specs = listOf(
        PressSpec("Arnold_Dumbbell_Press", db, seated = true, style = PressStyle.ARNOLD),
        PressSpec("Dumbbell_Shoulder_Press", db, seated = true),
        PressSpec("Seated_Dumbbell_Press", db, seated = true, sideView = true),
        PressSpec("Standing_Dumbbell_Press", db),
        PressSpec("Dumbbell_One-Arm_Shoulder_Press", one, single = true),
        PressSpec("Standing_Palms-In_Dumbbell_Press", db, style = PressStyle.NEUTRAL),
        PressSpec("Standing_Palm-In_One-Arm_Dumbbell_Press", one, single = true, style = PressStyle.NEUTRAL),
        PressSpec("Standing_Alternating_Dumbbell_Press", db, style = PressStyle.ALTERNATE),
        PressSpec("See-Saw_Press_Alternating_Side_Press", db, style = PressStyle.SEESAW),
        PressSpec("Barbell_Shoulder_Press", bar, seated = true),
        PressSpec("Seated_Barbell_Military_Press", bar, seated = true, sideView = true),
        PressSpec("Standing_Military_Press", bar),
        PressSpec("Standing_Barbell_Press_Behind_Neck", bar, style = PressStyle.BEHIND),
        PressSpec("Bradford_Rocky_Presses", bar, seated = true, style = PressStyle.BRADFORD),
        PressSpec("Standing_Bradford_Press", bar, style = PressStyle.BRADFORD),
        PressSpec("Alternating_Kettlebell_Press", pair, style = PressStyle.ALTERNATE),
        PressSpec("Two-Arm_Kettlebell_Military_Press", pair),
        PressSpec("Kettlebell_Arnold_Press", kb, single = true, style = PressStyle.ARNOLD),
        PressSpec("Kettlebell_Seated_Press", kb, single = true, floor = true),
        PressSpec("Kettlebell_Seesaw_Press", pair, style = PressStyle.SEESAW),
        PressSpec("One-Arm_Kettlebell_Military_Press_To_The_Side", kb, single = true, style = PressStyle.SIDE),
        PressSpec("One-Arm_Kettlebell_Para_Press", kb, single = true, style = PressStyle.PARA),
    )
    return specs.map { spec ->
        val front = !spec.sideView
        val hipY = if (spec.floor) .79f else if (spec.seated) .64f else .55f
        val hip = ep(.5f, hipY)
        fun pose(left: Float, right: Float, behind: Boolean = false): CoachPose {
            val arnold = spec.style == PressStyle.ARNOLD
            val lowUpper = if (arnold) -8f else -83f
            val upperL = lowUpper + (-172f - lowUpper) * left
            val upperR = -lowUpper + (172f + lowUpper) * right
            val foreL = if (arnold) -165f else -176f
            val foreR = -foreL
            val lean = when (spec.style) {
                PressStyle.SEESAW, PressStyle.SIDE, PressStyle.PARA -> (left - right) * 11f
                else -> 0f
            }
            val kneeL = when { spec.floor -> ep(.32f,.79f); spec.seated -> ep(.36f,.67f); else -> ep(.445f,.69f) }
            val kneeR = when { spec.floor -> ep(.68f,.79f); spec.seated -> ep(.64f,.67f); else -> ep(.555f,.69f) }
            val ankleL = when { spec.floor -> ep(.16f,.82f); spec.seated && !front -> ep(.65f,.83f); else -> ep(kneeL.x,.843f) }
            val ankleR = when { spec.floor -> ep(.84f,.82f); spec.seated && !front -> ep(.64f,.83f); else -> ep(kneeR.x,.843f) }
            var result = equipmentPose(hip,180f + lean,front,
                upperL,foreL + (if (spec.sideView) 3f else 0f),
                if (front) upperR else -upperL, if (front) foreR else -foreL,
                kneeL,ankleL,kneeR,ankleR,
                gripL = when(spec.style) { PressStyle.NEUTRAL -> 90f; PressStyle.ARNOLD -> 180f*(1f-left); else -> 0f },
                gripR = when(spec.style) { PressStyle.NEUTRAL -> -90f; PressStyle.ARNOLD -> -180f*(1f-right); else -> 0f })
            if(front&&spec.seated) result=result.copy(thighProjectionL=.58f,thighProjectionR=.58f)
            if (!front) {
                // Side projection uses a vertical shin and the hands in front of the shoulder.
                result = result.copy(kneeL=ep(.65f,.67f),kneeR=ep(.64f,.67f),
                    handL=result.handL.offset(.025f),handR=result.handR.offset(.025f))
            }
            if (behind || spec.style == PressStyle.BEHIND) result=result.copy(handL=result.handL.offset(-.025f),handR=result.handR.offset(-.025f))
            if (spec.single) result=result.copy(elbowR=hip.offset(.125f,-.09f),handR=hip.offset(.10f,.035f))
            if (spec.style == PressStyle.PARA) result=result.copy(pelvis=result.pelvis.offset(-.025f*left))
            return result
        }
        val low = pose(0f,0f)
        val high = pose(1f,if(spec.single)0f else 1f)
        val poses = when(spec.style) {
            PressStyle.ALTERNATE -> listOf(low,pose(1f,0f),low,pose(0f,1f),low)
            PressStyle.SEESAW -> listOf(pose(0f,1f),pose(1f,0f),pose(0f,1f))
            PressStyle.BRADFORD -> listOf(low,pose(.75f,.75f),pose(0f,0f,true),pose(.75f,.75f),low)
            else -> listOf(low,high,high,low)
        }
        val setup = if(spec.floor) "Sit on the floor with your legs spread comfortably and the kettlebell racked."
            else if(spec.seated) "Sit upright on the supported bench with both feet planted."
            else "Stand with your ribs stacked over your pelvis and the weight at shoulder height."
        val cue = when(spec.style) {
            PressStyle.ARNOLD -> "Turn your palms forward while you press overhead; reverse the turn as you lower."
            PressStyle.NEUTRAL -> "Keep your palms facing inward throughout the press."
            PressStyle.SEESAW -> "Press one arm as you lower the other, using a small controlled side bend."
            PressStyle.BRADFORD -> "Raise the bar just above your head, lower behind your head, then return in front."
            PressStyle.BEHIND -> "Press from behind your head only through a comfortable shoulder range."
            PressStyle.ALTERNATE -> "Press one arm while the other stays racked, then alternate."
            PressStyle.PARA -> "Use the side press with a controlled lean away from the kettlebell."
            PressStyle.SIDE -> "Press up and out to the side, then lower to the rack position."
            else -> "Press overhead without arching your lower back; lower with control."
        }
        equipRoutine(spec.id,spec.equipment,poses,setup,cue,
            if(front) CoachView.FRONT else CoachView.SIDE,
            if(spec.seated) CoachSupport(ep(.31f,.67f),ep(.69f,.67f)) else null,
            if(spec.style in listOf(PressStyle.ALTERNATE,PressStyle.BRADFORD))7f else 5f)
    }
}


private data class BenchSpec(val id: String, val equipment: CoachEquipment,
    val incline: Float = 0f, val floor: Boolean = false, val single: Boolean = false,
    val neutral: Boolean = false, val alternating: Boolean = false, val contact: Float = .04f,
    val width: Float = .10f, val arch: Boolean = false)

private fun referenceBenchPressRoutines(): List<CoachRoutine> {
    val db = CoachEquipment.DUMBBELL_PAIR
    val one = CoachEquipment.DUMBBELL_SINGLE
    val bar = CoachEquipment.BARBELL
    val kb = CoachEquipment.KETTLEBELL
    val pair = CoachEquipment.KETTLEBELL_PAIR
    val specs = listOf(
        BenchSpec("Barbell_Bench_Press_-_Medium_Grip",bar),
        BenchSpec("Barbell_Guillotine_Bench_Press",bar,contact = -.01f),
        BenchSpec("Barbell_Incline_Bench_Press_-_Medium_Grip",bar,incline = 40f),
        BenchSpec("Bench_Press_-_Powerlifting",bar,contact = .075f,arch=true),
        BenchSpec("Close-Grip_Barbell_Bench_Press",bar,width = .045f),
        BenchSpec("Close-Grip_Dumbbell_Press",db,neutral=true,width=.035f),
        BenchSpec("Close-Grip_EZ-Bar_Press",CoachEquipment.EZ_BAR,width=.055f),
        BenchSpec("Decline_Barbell_Bench_Press",bar,incline=-18f),
        BenchSpec("Decline_Dumbbell_Bench_Press",db,incline=-18f),
        BenchSpec("Dumbbell_Bench_Press",db),
        BenchSpec("Dumbbell_Bench_Press_with_Neutral_Grip",db,neutral=true),
        BenchSpec("Dumbbell_Floor_Press",db,floor=true),
        BenchSpec("Hammer_Grip_Incline_DB_Bench_Press",db,incline=35f,neutral=true),
        BenchSpec("Incline_Dumbbell_Bench_With_Palms_Facing_In",db,incline=45f,neutral=true),
        BenchSpec("Incline_Dumbbell_Press",db,incline=40f),
        BenchSpec("One_Arm_Dumbbell_Bench_Press",one,single=true),
        BenchSpec("One_Arm_Floor_Press",one,floor=true,single=true),
        BenchSpec("One-Arm_Kettlebell_Floor_Press",kb,floor=true,single=true),
        BenchSpec("Alternating_Floor_Press",pair,floor=true,alternating=true),
        BenchSpec("Wide-Grip_Barbell_Bench_Press",bar,width=.17f),
        BenchSpec("Wide-Grip_Decline_Barbell_Bench_Press",bar,incline=-18f,width=.17f),
        BenchSpec("Neck_Press",bar,contact=-.025f,width=.15f),
        BenchSpec("Reverse_Triceps_Bench_Press",bar,neutral=true,width=.065f),
    )
    return specs.map { spec ->
        val hip = ep(.55f,if(spec.floor).80f else .62f)
        val spine = 270f-spec.incline
        val shoulder=polar(hip,.22f,spine)
        fun pose(left:Float,right:Float):CoachPose {
            fun hand(amount:Float,far:Boolean):Vec2 {
                val x=shoulder.x+spec.contact*(1f-amount)+.025f*amount
                val y=shoulder.y-.055f-(if(spec.floor).195f else .205f)*amount
                return ep(x+(if(far)-1 else 1)*spec.width*.36f,y+(if(far).008f else 0f))
            }
            var result=equipmentPose(hip,spine,false,upperL=68f,foreL=-140f,upperR=64f,foreR=-143f,
                kneeL=ep(.70f,hip.y+.035f),ankleL=ep(if(spec.floor).78f else .72f,.837f),
                kneeR=ep(.685f,hip.y+.043f),ankleR=ep(if(spec.floor).765f else .70f,.835f),
                gripL=if(spec.neutral)90f else 0f,gripR=if(spec.neutral)-90f else 0f)
                .copy(handL=hand(left,false),handR=hand(right,true),
                    elbowL=shoulder.offset(.12f,.035f),elbowR=shoulder.offset(.105f,.05f))
            if(spec.single) result=result.copy(handR=hip.offset(.045f,.025f),elbowR=shoulder.offset(.10f,.03f))
            if(spec.arch) result=result.copy(pelvis=hip.offset(0f,-.022f),kneeL=ep(.66f,.70f),ankleL=ep(.64f,.838f))
            return result
        }
        val low=pose(0f,0f)
        val high=pose(1f,if(spec.single)0f else 1f)
        val poses=if(spec.alternating) listOf(high,pose(0f,1f),high,pose(1f,0f),high)
            else listOf(high,low,low,high)
        val setup=if(spec.floor)"Lie on the floor with your knees bent and elbows clear of your torso."
            else if(spec.incline>0f)"Lie against the incline bench with both feet planted."
            else if(spec.incline<0f)"Secure your legs on the decline bench before taking the weight."
            else "Lie on the flat bench with your feet planted and shoulder blades supported."
        val cue=when {
            spec.alternating -> "Lower one kettlebell while the other stays extended, then alternate."
            spec.floor -> "Lower until your upper arm gently reaches the floor, pause, then press."
            spec.neutral -> "Keep the selected grip as you lower and press back above your chest."
            spec.contact<0f -> "Lower toward the upper chest with control, leaving clearance around the neck."
            else -> "Lower to chest level with your wrists above your elbows; press back up."
        }
        equipRoutine(spec.id,spec.equipment,poses,setup,cue,CoachView.SIDE,
            if(spec.floor)null else CoachSupport(shoulder.offset(-.10f,.035f),hip.offset(.06f,.035f)))
    }
}

private enum class TricepsSetup { OVERHEAD, SEATED_OVERHEAD, LYING, DECLINE, INCLINE, KICKBACK, SEATED_KICKBACK }
private data class TricepsSpec(val id:String,val equipment:CoachEquipment,val setup:TricepsSetup,
    val single:Boolean=false,val pronated:Boolean=false,val chin:Boolean=false,val behind:Boolean=false)

private fun referenceTricepsRoutines():List<CoachRoutine> {
    val db=CoachEquipment.DUMBBELL_PAIR
    val one=CoachEquipment.DUMBBELL_SINGLE
    val bar=CoachEquipment.BARBELL
    val ez=CoachEquipment.EZ_BAR
    val specs=listOf(
        TricepsSpec("Dumbbell_One-Arm_Triceps_Extension",one,TricepsSetup.SEATED_OVERHEAD,true),
        TricepsSpec("Standing_One-Arm_Dumbbell_Triceps_Extension",one,TricepsSetup.OVERHEAD,true),
        TricepsSpec("Standing_Dumbbell_Triceps_Extension",one,TricepsSetup.OVERHEAD),
        TricepsSpec("Seated_Triceps_Press",one,TricepsSetup.SEATED_OVERHEAD),
        TricepsSpec("Standing_Overhead_Barbell_Triceps_Extension",bar,TricepsSetup.OVERHEAD),
        TricepsSpec("Kettlebell_Overhead_Triceps_Extension",CoachEquipment.KETTLEBELL,TricepsSetup.OVERHEAD),
        TricepsSpec("Lying_Dumbbell_Tricep_Extension",db,TricepsSetup.LYING),
        TricepsSpec("Dumbbell_Tricep_Extension_-Pronated_Grip",db,TricepsSetup.LYING,pronated=true),
        TricepsSpec("One_Arm_Pronated_Dumbbell_Triceps_Extension",one,TricepsSetup.LYING,true,true),
        TricepsSpec("One_Arm_Supinated_Dumbbell_Triceps_Extension",one,TricepsSetup.LYING,true),
        TricepsSpec("EZ-Bar_Skullcrusher",ez,TricepsSetup.LYING),
        TricepsSpec("Lying_Triceps_Press",ez,TricepsSetup.LYING,behind=true),
        TricepsSpec("Lying_Close-Grip_Barbell_Triceps_Extension_Behind_The_Head",bar,TricepsSetup.LYING,behind=true),
        TricepsSpec("Lying_Close-Grip_Barbell_Triceps_Press_To_Chin",bar,TricepsSetup.LYING,chin=true),
        TricepsSpec("Decline_Dumbbell_Triceps_Extension",db,TricepsSetup.DECLINE),
        TricepsSpec("Decline_EZ_Bar_Triceps_Extension",ez,TricepsSetup.DECLINE),
        TricepsSpec("Incline_Barbell_Triceps_Extension",bar,TricepsSetup.INCLINE),
        TricepsSpec("Tricep_Dumbbell_Kickback",db,TricepsSetup.KICKBACK),
        TricepsSpec("Standing_Bent-Over_Two-Arm_Dumbbell_Triceps_Extension",db,TricepsSetup.KICKBACK,pronated=true),
        TricepsSpec("Standing_Bent-Over_One-Arm_Dumbbell_Triceps_Extension",one,TricepsSetup.KICKBACK,true),
        TricepsSpec("Seated_Bent-Over_One-Arm_Dumbbell_Triceps_Extension",one,TricepsSetup.SEATED_KICKBACK,true),
        TricepsSpec("Seated_Bent-Over_Two-Arm_Dumbbell_Triceps_Extension",db,TricepsSetup.SEATED_KICKBACK),
    )
    return specs.map { spec ->
        val kick=spec.setup in listOf(TricepsSetup.KICKBACK,TricepsSetup.SEATED_KICKBACK)
        val lying=spec.setup in listOf(TricepsSetup.LYING,TricepsSetup.DECLINE,TricepsSetup.INCLINE)
        val seated=spec.setup in listOf(TricepsSetup.SEATED_OVERHEAD,TricepsSetup.SEATED_KICKBACK)
        val spine=when(spec.setup){TricepsSetup.DECLINE->288f;TricepsSetup.INCLINE->235f;TricepsSetup.LYING->270f;
            TricepsSetup.KICKBACK,TricepsSetup.SEATED_KICKBACK->110f;else->180f}
        val hip=ep(if(kick).39f else if(lying).56f else .5f,if(lying||seated).64f else .55f)
        val shoulder=polar(hip,.22f,spine)
        fun pose(t:Float):CoachPose {
            val upper=if(kick)-80f else if(lying)175f else 178f
            val fore=if(kick) -87f*t else if(lying) -90f-90f*t else -90f-90f*t
            var result=equipmentPose(hip,spine,false,upperL=upper,foreL=fore,
                upperR=upper,foreR=fore,
                kneeL=if(lying||seated)hip.offset(.155f,.025f)else ep(.47f,.69f),
                ankleL=if(lying||seated)ep(hip.x+.17f,.835f)else ep(.47f,.835f),
                kneeR=if(lying||seated)hip.offset(.145f,.033f)else ep(.45f,.69f),
                ankleR=if(lying||seated)ep(hip.x+.155f,.835f)else ep(.45f,.835f),
                gripL=if(spec.pronated)180f else 90f,gripR=if(spec.pronated)180f else 90f)
            if(lying) {
                val elbow=shoulder.offset(if(spec.behind)-.025f else if(spec.chin).075f else .005f,-.12f)
                result=result.copy(elbowL=elbow,elbowR=elbow.offset(-.012f,.008f),
                    handL=polar(elbow,.135f,fore),handR=polar(elbow.offset(-.012f,.008f),.135f,fore))
            }
            if(spec.single)result=result.copy(handR=hip.offset(.03f,.015f),elbowR=shoulder.offset(.08f,.06f))
            return result
        }
        val low=pose(0f);val high=pose(1f)
        val setup=if(kick)"Hinge forward with a flat back and hold your upper arm beside your torso."
            else if(lying)"Lie supported on the bench and keep your upper arms steady."
            else "Hold the weight overhead with your upper arm close to your ear."
        val cue=if(kick)"Straighten your elbow behind you; bend it again without swinging your shoulder."
            else "Bend only at the elbows to lower the weight, then extend with control."
        val support=if(lying)CoachSupport(shoulder.offset(-.10f,.035f),hip.offset(.07f,.035f))
            else if(seated)CoachSupport(ep(.28f,.67f),ep(.62f,.67f))else null
        equipRoutine(spec.id,spec.equipment,listOf(low,high,high,low),setup,cue,CoachView.SIDE,support)
    }
}


private enum class LegAction { SQUAT, FRONT_SQUAT, GOBLET, OVERHEAD, DEADLIFT, STIFF, GOOD_MORNING, LUNGE, REVERSE_LUNGE, WALKING_LUNGE, SPLIT, SIDE_SPLIT, STEP, CALF, SEATED_CALF, SINGLE_HINGE, PISTOL }
private data class LegSpec(val id:String,val equipment:CoachEquipment,val action:LegAction,
    val stance:Float=.11f,val depth:Float=.17f,val bench:Boolean=false,val front:Boolean=false,
    val wide:Boolean=false,val deficit:Boolean=false,val single:Boolean=false)

private fun referenceLowerBodyRoutines():List<CoachRoutine> {
    val db=CoachEquipment.DUMBBELL_PAIR;val one=CoachEquipment.DUMBBELL_SINGLE
    val bar=CoachEquipment.BARBELL;val kb=CoachEquipment.KETTLEBELL;val pair=CoachEquipment.KETTLEBELL_PAIR
    val none=CoachEquipment.NONE
    val specs=listOf(
        LegSpec("Barbell_Squat",bar,LegAction.SQUAT,front=true),
        LegSpec("Barbell_Full_Squat",bar,LegAction.SQUAT,depth=.21f,front=true),
        LegSpec("Barbell_Squat_To_A_Bench",bar,LegAction.SQUAT,bench=true,front=true),
        LegSpec("Dumbbell_Squat",db,LegAction.SQUAT,front=true),
        LegSpec("Dumbbell_Squat_To_A_Bench",db,LegAction.SQUAT,bench=true,front=true),
        LegSpec("Front_Barbell_Squat",bar,LegAction.FRONT_SQUAT,front=true),
        LegSpec("Front_Barbell_Squat_To_A_Bench",bar,LegAction.FRONT_SQUAT,bench=true,front=true),
        LegSpec("Front_Squat_Clean_Grip",bar,LegAction.FRONT_SQUAT,stance=.10f),
        LegSpec("Frankenstein_Squat",bar,LegAction.FRONT_SQUAT,stance=.13f,front=true),
        LegSpec("Front_Squats_With_Two_Kettlebells",pair,LegAction.FRONT_SQUAT,front=true),
        LegSpec("Goblet_Squat",kb,LegAction.GOBLET,front=true),
        LegSpec("Plie_Dumbbell_Squat",one,LegAction.GOBLET,stance=.22f,front=true,wide=true),
        LegSpec("Narrow_Stance_Squats",bar,LegAction.SQUAT,stance=.06f,front=true),
        LegSpec("Wide_Stance_Barbell_Squat",bar,LegAction.SQUAT,stance=.22f,front=true,wide=true),
        LegSpec("Olympic_Squat",bar,LegAction.SQUAT,depth=.22f,stance=.12f),
        LegSpec("Overhead_Squat",bar,LegAction.OVERHEAD,front=true),
        LegSpec("Zercher_Squats",bar,LegAction.GOBLET,stance=.13f,front=true),
        LegSpec("Speed_Squats",bar,LegAction.SQUAT,depth=.15f,stance=.14f,front=true),
        LegSpec("Speed_Box_Squat",bar,LegAction.SQUAT,depth=.16f,stance=.16f,bench=true,front=true),
        LegSpec("Barbell_Deadlift",bar,LegAction.DEADLIFT),
        LegSpec("Clean_Deadlift",bar,LegAction.DEADLIFT,stance=.10f,depth=.18f),
        LegSpec("Snatch_Deadlift",bar,LegAction.DEADLIFT,stance=.13f,wide=true,front=true),
        LegSpec("Deficit_Deadlift",bar,LegAction.DEADLIFT,deficit=true),
        LegSpec("Sumo_Deadlift",bar,LegAction.DEADLIFT,stance=.23f,front=true,wide=true),
        LegSpec("Romanian_Deadlift",bar,LegAction.STIFF),
        LegSpec("Romanian_Deadlift_from_Deficit",bar,LegAction.STIFF,deficit=true),
        LegSpec("Stiff-Legged_Barbell_Deadlift",bar,LegAction.STIFF,depth=.015f),
        LegSpec("Stiff-Legged_Dumbbell_Deadlift",db,LegAction.STIFF,depth=.015f),
        LegSpec("Wide_Stance_Stiff_Legs",bar,LegAction.STIFF,stance=.20f,wide=true),
        LegSpec("Good_Morning",bar,LegAction.GOOD_MORNING),
        LegSpec("Stiff_Leg_Barbell_Good_Morning",bar,LegAction.GOOD_MORNING,depth=.015f),
        LegSpec("Kettlebell_One-Legged_Deadlift",kb,LegAction.SINGLE_HINGE,single=true),
        LegSpec("One-Arm_Side_Deadlift",bar,LegAction.DEADLIFT,single=true,stance=.15f),
        LegSpec("Barbell_Lunge",bar,LegAction.LUNGE),
        LegSpec("Dumbbell_Lunges",db,LegAction.LUNGE),
        LegSpec("Dumbbell_Rear_Lunge",db,LegAction.REVERSE_LUNGE),
        LegSpec("Barbell_Walking_Lunge",bar,LegAction.WALKING_LUNGE),
        LegSpec("Bodyweight_Walking_Lunge",none,LegAction.WALKING_LUNGE),
        LegSpec("Split_Squat_with_Dumbbells",db,LegAction.SPLIT),
        LegSpec("One_Leg_Barbell_Squat",bar,LegAction.SPLIT,bench=true),
        LegSpec("Barbell_Side_Split_Squat",bar,LegAction.SIDE_SPLIT,stance=.24f,front=true),
        LegSpec("Barbell_Step_Ups",bar,LegAction.STEP),
        LegSpec("Dumbbell_Step_Ups",db,LegAction.STEP),
        LegSpec("Kettlebell_Pistol_Squat",kb,LegAction.PISTOL,single=true),
        LegSpec("Standing_Barbell_Calf_Raise",bar,LegAction.CALF),
        LegSpec("Standing_Dumbbell_Calf_Raise",db,LegAction.CALF),
        LegSpec("Dumbbell_Seated_One-Leg_Calf_Raise",one,LegAction.SEATED_CALF,single=true),
        LegSpec("Barbell_Seated_Calf_Raise",bar,LegAction.SEATED_CALF),
    )
    return specs.map { spec ->
        val front=spec.front
        val squat=spec.action in listOf(LegAction.SQUAT,LegAction.FRONT_SQUAT,LegAction.GOBLET,LegAction.OVERHEAD,LegAction.PISTOL)
        val lunge=spec.action in listOf(LegAction.LUNGE,LegAction.REVERSE_LUNGE,LegAction.WALKING_LUNGE,LegAction.SPLIT)
        val hinge=spec.action in listOf(LegAction.STIFF,LegAction.GOOD_MORNING,LegAction.SINGLE_HINGE)
        val seated=spec.action==LegAction.SEATED_CALF
        fun pose(t:Float,other:Boolean=false):CoachPose {
            val lift=if(spec.action==LegAction.CALF).045f*t else 0f
            val floor=if(spec.deficit).79f else .838f
            var hip=ep(.50f,if(seated).64f else .51f-lift)
            var spine=180f
            var ankleL=ep(if(front).5f-spec.stance else .52f+spec.stance*.12f,floor-lift)
            var ankleR=ep(if(front).5f+spec.stance else .52f-spec.stance*.12f,floor-lift)
            var kneeL=ep(ankleL.x,.675f-lift)
            var kneeR=ep(ankleR.x,.68f-lift)
            if(squat){
                hip=ep(.50f-(if(front)0f else .09f*t),.51f+spec.depth*t)
                spine=180f-(if(front)0f else 30f*t)
                kneeL=ep(if(front).5f-spec.stance-.02f*t else .58f,.68f)
                kneeR=ep(if(front).5f+spec.stance+.02f*t else .56f,.68f)
                if(spec.action==LegAction.PISTOL){ankleR=ep(.55f+.20f*t,.838f-.22f*t);kneeR=hip.offset(.15f,.02f)}
            }else if(hinge||spec.action==LegAction.DEADLIFT){
                hip=ep(.50f-(if(front)0f else .10f)*t,.51f+(if(hinge)if(spec.depth<.02f).005f else .035f else if(front).20f else spec.depth-.03f)*t)
                spine=180f-(if(front)0f else if(spec.id=="Clean_Deadlift")68f*t else 76f*t)
                kneeL=ep(if(front).5f-spec.stance else .56f,.68f+.035f*t)
                kneeR=ep(if(front).5f+spec.stance else .54f,.685f+.035f*t)
                if(spec.action==LegAction.SINGLE_HINGE){ankleR=ep(.50f-.29f*t,.838f-.28f*t);kneeR=hip.offset(-.16f,-.025f)}
            }else if(lunge){
                val spread=if(spec.action==LegAction.SPLIT)1f else t
                hip=ep(.48f,.51f+.15f*t)
                val reverse=spec.action==LegAction.REVERSE_LUNGE
                ankleL=ep(.52f+if(reverse)0f else .19f*spread,.838f)
                ankleR=ep(.49f-if(reverse||spec.action==LegAction.SPLIT).19f*spread else 0f,if(spec.bench).715f else .838f)
                if(reverse)hip=hip.offset(-.08f*t)
                kneeL=ep(.68f,.68f)
                kneeR=ep(.41f,.785f)
                if(spec.action==LegAction.WALKING_LUNGE)hip=hip.offset(.06f*t)
            }else if(spec.action==LegAction.SIDE_SPLIT){
                hip=ep(.50f-.14f*t,.51f+.13f*t);kneeL=ep(.25f,.68f);kneeR=ep(.68f,.68f)
            }else if(spec.action==LegAction.STEP){
                hip=ep(.46f+.18f*t,.51f-.11f*t)
                ankleL=ep(.65f,.73f);kneeL=ep(.64f,.57f)
                ankleR=ep(.43f+.18f*t,.838f-.11f*t);kneeR=ep(.47f,.68f-.11f*t)
            }else if(seated){
                hip=ep(.43f,.64f);kneeL=ep(.59f,.66f-.035f*t);kneeR=ep(.58f,.67f-if(spec.single)0f else .035f*t)
                ankleL=ep(.61f,.82f-.035f*t);ankleR=ep(.60f,.82f-if(spec.single)0f else .035f*t)
            }
            var result=equipmentPose(hip,spine,front,kneeL=kneeL,ankleL=ankleL,kneeR=kneeR,ankleR=ankleR,
                upperL=if(front)-10f else 0f,foreL=if(front)-5f else 2f,
                upperR=if(front)10f else 0f,foreR=if(front)5f else 2f)
            val shoulder=result.shoulderL.lerp(result.shoulderR,.5f)
            if(spec.equipment==CoachEquipment.BARBELL && spec.action !in listOf(LegAction.DEADLIFT,LegAction.STIFF,LegAction.SEATED_CALF)){
                val frontRack=spec.action==LegAction.FRONT_SQUAT
                val hold=when(spec.action){LegAction.OVERHEAD->shoulder.offset(0f,-.245f);LegAction.GOBLET->shoulder.offset(.04f,.11f);
                    else->shoulder.offset(if(frontRack).045f else -.025f,.015f)}
                result=result.copy(handL=hold.offset(if(front)-.12f else .01f),handR=hold.offset(if(front).12f else -.01f),
                    elbowL=shoulder.offset(if(front)-.14f else if(frontRack).15f else -.08f,.10f),
                    elbowR=shoulder.offset(if(front).14f else .14f,.10f))
            }else if(spec.action in listOf(LegAction.GOBLET,LegAction.FRONT_SQUAT,LegAction.PISTOL)){
                val low=spec.id=="Plie_Dumbbell_Squat"
                result=result.copy(handL=shoulder.offset(if(front)-.025f else .06f,if(low).24f else .06f),
                    handR=shoulder.offset(if(front).025f else .045f,if(low).24f else .06f))
            }else if(spec.action==LegAction.DEADLIFT||spec.action==LegAction.STIFF){
                val gripHalf=if(spec.id=="Snatch_Deadlift").19f else .07f
                val target=ep(if(front).5f-gripHalf else .54f,.55f+(if(hinge).20f else .22f)*t)
                result=result.copy(handL=target,handR=target.offset(if(front)gripHalf*2f else -.018f,.006f))
                if(spec.single)result=result.copy(handR=shoulder.offset(-.13f,.04f))
            }else if(seated){
                result=result.copy(handL=kneeL.offset(-.025f,-.02f),handR=kneeR.offset(-.035f,-.02f))
            }
            if(spec.action==LegAction.CALF||seated){
                result=result.copy(footL=ep(ankleL.x+.07f,floor+.012f),footR=ep(ankleR.x+.07f,floor+.012f))
            }
            if(other)result=result.copy(kneeL=result.kneeR,kneeR=result.kneeL,ankleL=result.ankleR,ankleR=result.ankleL,
                footL=result.footR,footR=result.footL)
            return result
        }
        val high=pose(0f);val low=pose(1f)
        val poses=if(spec.action in listOf(LegAction.WALKING_LUNGE,LegAction.LUNGE,LegAction.REVERSE_LUNGE))
            listOf(high,low,high,pose(1f,true),high)else listOf(high,low,low,high)
        val setup=when{
            seated->"Sit with the weight secured above your knee and the ball of your foot supported."
            lunge->"Start with your torso tall and leave room to step into a stable split stance."
            hinge->"Brace your trunk, soften your knees and move through your hips."
            spec.action==LegAction.DEADLIFT->"Set your grip and brace with the weight close to your legs."
            spec.action==LegAction.STEP->"Place your whole leading foot on a stable step."
            else->"Set a stable stance and brace your trunk before moving."
        }
        val cue=when{
            spec.action==LegAction.CALF||seated->"Rise onto the balls of your feet and lower your heels slowly."
            hinge->"Send your hips back with a long spine, then drive your hips forward to stand."
            spec.action==LegAction.DEADLIFT->"Push through your feet and extend your knees and hips together."
            spec.action==LegAction.STEP->"Drive through the foot on the step, bring your trailing leg up, then step down."
            lunge->"Bend both knees under control, then push through your leading foot."
            spec.action==LegAction.SIDE_SPLIT->"Sit toward one hip while the opposite leg stays long."
            else->"Bend your knees in line with your toes, then stand without bouncing."
        }
        val support=when{
            spec.action==LegAction.STEP->CoachSupport(ep(.59f,.76f),ep(.83f,.76f))
            spec.deficit->CoachSupport(ep(.35f,.82f),ep(.70f,.82f))
            spec.action==LegAction.SPLIT&&spec.bench->CoachSupport(ep(.12f,.74f),ep(.34f,.74f))
            seated||spec.bench->CoachSupport(ep(.26f,.69f),ep(.58f,.69f))
            else->null
        }
        equipRoutine(spec.id,spec.equipment,poses,setup,cue,if(front)CoachView.FRONT else CoachView.SIDE,support,
            if(lunge)8f else if(spec.id.startsWith("Speed"))3.5f else 5.5f)
    }
}


private enum class RowSetup { HINGE, INCLINE, BENCH, PLATFORM, PLANK, UPRIGHT }
private data class RowSpec(val id:String,val equipment:CoachEquipment,val setup:RowSetup=RowSetup.HINGE,
    val single:Boolean=false,val alternate:Boolean=false,val reverse:Boolean=false,val high:Boolean=false,
    val lean:Float=0f)

private fun referenceRowRoutines():List<CoachRoutine> {
    val bar=CoachEquipment.BARBELL;val db=CoachEquipment.DUMBBELL_PAIR
    val kb=CoachEquipment.KETTLEBELL;val pair=CoachEquipment.KETTLEBELL_PAIR;val land=CoachEquipment.LANDMINE
    val specs=listOf(
        RowSpec("Alternating_Kettlebell_Row",pair,alternate=true),
        RowSpec("Alternating_Renegade_Row",pair,RowSetup.PLANK,alternate=true),
        RowSpec("Barbell_Rear_Delt_Row",bar,high=true),
        RowSpec("Bent_Over_Barbell_Row",bar),
        RowSpec("Bent_Over_One-Arm_Long_Bar_Row",land,single=true),
        RowSpec("Bent_Over_Two-Arm_Long_Bar_Row",land),
        RowSpec("Bent_Over_Two-Dumbbell_Row",db),
        RowSpec("Bent_Over_Two-Dumbbell_Row_With_Palms_In",db,lean=8f),
        RowSpec("Dumbbell_Incline_Row",db,RowSetup.INCLINE),
        RowSpec("One-Arm_Dumbbell_Row",CoachEquipment.DUMBBELL_SINGLE,RowSetup.BENCH,single=true),
        RowSpec("One-Arm_Kettlebell_Row",kb,single=true),
        RowSpec("One-Arm_Long_Bar_Row",land,single=true,lean=18f),
        RowSpec("Reverse_Grip_Bent-Over_Rows",bar,reverse=true),
        RowSpec("Straight_Bar_Bench_Mid_Rows",bar,RowSetup.PLATFORM),
        RowSpec("Two-Arm_Kettlebell_Row",pair),
        RowSpec("Upright_Barbell_Row",bar,RowSetup.UPRIGHT),
        RowSpec("Standing_Dumbbell_Upright_Row",db,RowSetup.UPRIGHT),
        RowSpec("Dumbbell_One-Arm_Upright_Row",CoachEquipment.DUMBBELL_SINGLE,RowSetup.UPRIGHT,single=true),
        RowSpec("Dumbbell_Raise",db,RowSetup.UPRIGHT,high=true),
    )
    return specs.map { spec ->
        val upright=spec.setup==RowSetup.UPRIGHT
        val front=upright
        val hip=when(spec.setup){RowSetup.BENCH->ep(.39f,.50f);RowSetup.PLANK->ep(.44f,.62f);
            RowSetup.PLATFORM->ep(.39f,.51f);RowSetup.INCLINE->ep(.40f,.62f);
            RowSetup.UPRIGHT->ep(.50f,.55f);else->ep(.39f,.60f)}
        val spine=when(spec.setup){RowSetup.UPRIGHT->180f;RowSetup.INCLINE->135f;
            RowSetup.PLANK->106f;else->105f+spec.lean}
        fun pose(left:Float,right:Float):CoachPose {
            var result=equipmentPose(hip,spine,front,
                upperL=if(upright)-12f-100f*left else -115f*left,
                foreL=if(upright)-5f-150f*left else -20f*left,
                upperR=if(upright)12f+100f*right else -115f*right,
                foreR=if(upright)5f+150f*right else -20f*right,
                kneeL=ep(if(upright).44f else .47f,.69f),ankleL=ep(if(upright).44f else .42f,.838f),
                kneeR=ep(if(upright).56f else .44f,.69f),ankleR=ep(if(upright).56f else .40f,.838f),
                gripL=if(spec.reverse)0f else if(spec.equipment==bar)180f else 90f,
                gripR=if(spec.reverse)0f else if(spec.equipment==bar)180f else 90f)
            if(spec.setup==RowSetup.BENCH){
                result=result.copy(kneeR=ep(.43f,.69f),ankleR=ep(.27f,.695f),footR=ep(.19f,.705f),
                    handR=ep(.67f,.69f),elbowR=ep(.65f,.56f),
                    handL=result.handL.offset(0f,-.015f))
            }else if(spec.setup==RowSetup.PLATFORM){
                result=result.copy(ankleL=ep(.42f,.75f),ankleR=ep(.40f,.75f),footL=ep(.50f,.77f),footR=ep(.48f,.77f))
            }else if(spec.setup==RowSetup.PLANK){
                result=result.copy(ankleL=ep(.18f,.80f),ankleR=ep(.16f,.79f),
                    kneeL=ep(.30f,.70f),kneeR=ep(.28f,.69f),footL=ep(.13f,.845f),footR=ep(.11f,.838f))
            }
            if(spec.single&&spec.setup!=RowSetup.BENCH)result=result.copy(handR=ep(.47f,.70f),elbowR=ep(.54f,.60f))
            if(spec.high)result=result.copy(handL=result.handL.offset(0f,-.035f*left),handR=result.handR.offset(0f,-.035f*right),
                elbowL=result.elbowL.offset(0f,-.04f*left),elbowR=result.elbowR.offset(0f,-.04f*right))
            return result
        }
        val low=pose(0f,0f);val high=pose(1f,if(spec.single)0f else 1f)
        val poses=if(spec.alternate)listOf(low,pose(1f,0f),low,pose(0f,1f),low)else listOf(low,high,high,low)
        val setup=when(spec.setup){RowSetup.BENCH->"Brace one hand and knee on the bench; keep your hips level."
            RowSetup.PLANK->"Hold a wide-foot plank on the kettlebell handles."
            RowSetup.INCLINE->"Rest your chest against the incline bench with your arms hanging."
            RowSetup.PLATFORM->"Stand securely on the bench and hinge with a long spine."
            RowSetup.UPRIGHT->"Stand tall with the weight in front of your thighs."
            else->"Hinge forward, soften your knees and keep your torso steady."}
        val cue=if(upright)"Lead with your elbows as you raise the weight close to your torso; lower slowly."
            else if(spec.alternate)"Row one weight to your ribs while the other stays down, then change sides."
            else if(spec.high)"Row toward your upper chest with your elbows out."
            else "Draw your elbow back toward your hip, pause, then lower without rotating."
        val support=when(spec.setup){RowSetup.BENCH->CoachSupport(ep(.26f,.72f),ep(.73f,.72f));
            RowSetup.INCLINE->CoachSupport(ep(.36f,.65f),ep(.65f,.36f));
            RowSetup.PLATFORM->CoachSupport(ep(.30f,.79f),ep(.70f,.79f));else->null}
        equipRoutine(spec.id,spec.equipment,poses,setup,cue,if(front)CoachView.FRONT else CoachView.SIDE,support,
            if(spec.alternate)7f else 5f)
    }
}


private enum class RaiseAction { LATERAL, FRONT, SCAPTION, ABOVE_HEAD, ALTERNATE_PLANES, LATERAL_TO_FRONT, SHRUG }
private data class RaiseSpec(val id:String,val action:RaiseAction,val equipment:CoachEquipment=CoachEquipment.DUMBBELL_PAIR,
    val seated:Boolean=false,val incline:Boolean=false,val single:Boolean=false,val alternate:Boolean=false,
    val behind:Boolean=false,val wide:Boolean=false)

private fun referenceRaiseRoutines():List<CoachRoutine> {
    val bar=CoachEquipment.BARBELL;val one=CoachEquipment.DUMBBELL_SINGLE
    val specs=listOf(
        RaiseSpec("Side_Lateral_Raise",RaiseAction.LATERAL),
        RaiseSpec("Seated_Side_Lateral_Raise",RaiseAction.LATERAL,seated=true),
        RaiseSpec("One-Arm_Side_Laterals",RaiseAction.LATERAL,one,single=true),
        RaiseSpec("Front_Dumbbell_Raise",RaiseAction.FRONT,alternate=true),
        RaiseSpec("Front_Two-Dumbbell_Raise",RaiseAction.FRONT),
        RaiseSpec("Front_Incline_Dumbbell_Raise",RaiseAction.FRONT,seated=true,incline=true),
        RaiseSpec("Dumbbell_Scaption",RaiseAction.SCAPTION),
        RaiseSpec("Standing_Dumbbell_Straight-Arm_Front_Delt_Raise_Above_Head",RaiseAction.ABOVE_HEAD),
        RaiseSpec("Standing_Front_Barbell_Raise_Over_Head",RaiseAction.ABOVE_HEAD,bar),
        RaiseSpec("Single_Dumbbell_Raise",RaiseAction.FRONT,one,single=true,wide=true),
        RaiseSpec("Alternating_Deltoid_Raise",RaiseAction.ALTERNATE_PLANES),
        RaiseSpec("Side_Laterals_to_Front_Raise",RaiseAction.LATERAL_TO_FRONT),
        RaiseSpec("Dumbbell_Shrug",RaiseAction.SHRUG),
        RaiseSpec("Barbell_Shrug",RaiseAction.SHRUG,bar),
        RaiseSpec("Barbell_Shrug_Behind_The_Back",RaiseAction.SHRUG,bar,behind=true),
        RaiseSpec("Clean_Shrug",RaiseAction.SHRUG,bar,seated=false,incline=true),
        RaiseSpec("Snatch_Shrug",RaiseAction.SHRUG,bar,incline=true,wide=true),
    )
    return specs.map { spec ->
        val front=spec.action==RaiseAction.LATERAL||spec.action==RaiseAction.SCAPTION||spec.action==RaiseAction.SHRUG
        val hip=ep(.50f,if(spec.seated).64f else .55f)
        val spine=if(spec.incline&&spec.seated)205f else if(spec.incline)170f else 180f
        fun pose(t:Float,lateral:Boolean=front,right:Float=t):CoachPose {
            val angle=if(spec.action==RaiseAction.ABOVE_HEAD)172f else if(spec.action==RaiseAction.SCAPTION)75f else 90f
            val shrug=spec.action==RaiseAction.SHRUG
            val base=if(front)-10f else 3f
            val move=if(shrug)0f else angle*t
            var result=equipmentPose(hip,spine,front,
                upperL=if(lateral)base-move else base+move,
                foreL=if(lateral)base-move+8f else base+move-8f,
                upperR=if(front)-base+if(shrug)0f else angle*right else base+if(shrug)0f else angle*right,
                foreR=if(front)-base+if(shrug)-8f else angle*right-8f else base+if(shrug)-8f else angle*right-8f,
                kneeL=if(spec.seated)hip.offset(if(front)-.14f else .16f,.03f)else ep(if(spec.wide).33f else .44f,.69f),
                ankleL=if(spec.seated)ep(if(front).36f else .67f,.838f)else ep(if(spec.wide).33f else .44f,.838f),
                kneeR=if(spec.seated)hip.offset(if(front).14f else .15f,.03f)else ep(if(spec.wide).67f else .56f,.69f),
                ankleR=if(spec.seated)ep(if(front).64f else .65f,.838f)else ep(if(spec.wide).67f else .56f,.838f),
                gripL=if(spec.action==RaiseAction.LATERAL)12f*t else 0f,
                gripR=if(spec.action==RaiseAction.LATERAL)-12f*right else 0f)
            if(shrug){
                val elevation=.035f*t
                result=result.copy(shoulderElevation=elevation,
                    handL=result.handL.offset(if(spec.behind)-.045f else 0f,-elevation),
                    handR=result.handR.offset(if(spec.behind)-.045f else 0f,-elevation),
                    elbowL=result.elbowL.offset(0f,-elevation),elbowR=result.elbowR.offset(0f,-elevation))
                if(spec.wide)result=result.copy(handL=result.handL.offset(-.08f),handR=result.handR.offset(.08f))
            }
            if(spec.seated&&front)result=result.copy(thighProjectionL=.58f,thighProjectionR=.58f)
            if(spec.single){
                if(spec.id=="Single_Dumbbell_Raise")result=result.copy(handR=result.handL.offset(-.018f),elbowR=result.elbowL.offset(-.018f))
                else result=result.copy(handR=ep(.72f,.52f),elbowR=ep(.66f,.43f))
            }
            return result
        }
        val low=pose(0f);val high=pose(1f,right=if(spec.alternate||spec.single)0f else 1f)
        val poses=when{
            spec.alternate->listOf(low,high,low,pose(0f,right=1f),low)
            spec.action==RaiseAction.ALTERNATE_PLANES->listOf(low,pose(1f,false),low,pose(1f,true),low)
            spec.action==RaiseAction.LATERAL_TO_FRONT->listOf(low,pose(1f,true),pose(1f,false),low,pose(1f,false),pose(1f,true),low)
            else->listOf(low,high,high,low)
        }
        val setup=if(spec.seated)"Sit supported on the bench with your feet planted."
            else "Stand tall with soft knees and the weights held without swinging."
        val cue=when(spec.action){RaiseAction.SHRUG->"Raise your shoulders toward your ears with your elbows straight, then relax them down."
            RaiseAction.LATERAL->"Raise out to the sides with soft elbows and stop near shoulder height."
            RaiseAction.SCAPTION->"Raise your arms on a diagonal between straight ahead and out to the side."
            RaiseAction.ABOVE_HEAD->"Sweep your nearly straight arms forward and overhead, then lower slowly."
            RaiseAction.ALTERNATE_PLANES->"Perform a front raise, lower, then perform a lateral raise."
            RaiseAction.LATERAL_TO_FRONT->"Raise to shoulder height, move between the side and front, then lower."
            else->"Raise forward to shoulder height with soft elbows and a steady torso."}
        val support=if(spec.incline&&spec.seated)CoachSupport(ep(.53f,.68f),ep(.30f,.25f))
            else if(spec.seated)CoachSupport(ep(.30f,.67f),ep(.70f,.67f))
            else if(spec.id=="One-Arm_Side_Laterals")CoachSupport(ep(.72f,.54f),ep(.90f,.54f))else null
        equipRoutine(spec.id,spec.equipment,poses,setup,cue,if(front)CoachView.FRONT else CoachView.SIDE,support,
            if(spec.alternate||spec.action==RaiseAction.ALTERNATE_PLANES)7f else 5f)
    }
}
