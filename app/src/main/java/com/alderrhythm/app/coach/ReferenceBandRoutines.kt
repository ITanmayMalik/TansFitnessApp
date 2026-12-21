package com.alderrhythm.app.coach

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** Band topology is authored independently of the body, so the resistance has the right origin. */
internal fun referenceBandRoutines():List<CoachRoutine> {
    data class BandSpec(val id:String,val anchor:CoachBandAnchor,val point:Vec2=ep(.86f,.46f),val front:Boolean=false)
    val specs=listOf(
        BandSpec("Back_Flyes_-_With_Bands",CoachBandAnchor.POST_HANDS,front=true),
        BandSpec("Band_Pull_Apart",CoachBandAnchor.HANDS,front=true),
        BandSpec("Cross_Over_-_With_Bands",CoachBandAnchor.POST_HANDS,ep(.14f,.33f),true),
        BandSpec("Band_Good_Morning",CoachBandAnchor.FOOT_NECK),
        BandSpec("Band_Good_Morning_Pull_Through",CoachBandAnchor.POST_NECK,ep(.12f,.80f)),
        BandSpec("Band_Hip_Adductions",CoachBandAnchor.POST_ANKLE,ep(.13f,.82f),true),
        BandSpec("Hip_Extension_with_Bands",CoachBandAnchor.POST_ANKLE,ep(.86f,.82f)),
        BandSpec("Hip_Flexion_with_Band",CoachBandAnchor.POST_ANKLE,ep(.12f,.82f)),
        BandSpec("Hip_Lift_with_Band",CoachBandAnchor.HIP_BELT),
        BandSpec("Band_Skull_Crusher",CoachBandAnchor.POST_HANDS,ep(.13f,.83f)),
        BandSpec("Bench_Press_-_With_Bands",CoachBandAnchor.POST_HANDS,ep(.27f,.83f)),
        BandSpec("Calf_Raises_-_With_Bands",CoachBandAnchor.FEET_HANDS,front=true),
        BandSpec("Lateral_Raise_-_With_Bands",CoachBandAnchor.FEET_HANDS,front=true),
        BandSpec("Shoulder_Press_-_With_Bands",CoachBandAnchor.FEET_HANDS,front=true),
        BandSpec("Squats_-_With_Bands",CoachBandAnchor.FEET_HANDS,front=true),
        BandSpec("Upright_Row_-_With_Bands",CoachBandAnchor.FEET_HANDS,front=true),
        BandSpec("Speed_Band_Overhead_Triceps",CoachBandAnchor.POST_HANDS,ep(.34f,.84f)),
        BandSpec("External_Rotation_with_Band",CoachBandAnchor.POST_HANDS,ep(.84f,.455f),true),
        BandSpec("Internal_Rotation_with_Band",CoachBandAnchor.POST_HANDS,ep(.14f,.455f),true),
        BandSpec("Monster_Walk",CoachBandAnchor.LEG_LOOPS,front=true),
        BandSpec("Seated_Band_Hamstring_Curl",CoachBandAnchor.POST_ANKLE,ep(.89f,.81f)),
        BandSpec("Hamstring_Stretch",CoachBandAnchor.FOOT_HANDS),
        BandSpec("IT_Band_and_Glute_Stretch",CoachBandAnchor.FOOT_HANDS),
        BandSpec("Intermediate_Groin_Stretch",CoachBandAnchor.FOOT_HANDS),
        BandSpec("Intermediate_Hip_Flexor_and_Quad_Stretch",CoachBandAnchor.FOOT_HANDS),
        BandSpec("Peroneals_Stretch",CoachBandAnchor.FOOT_HANDS),
        BandSpec("Posterior_Tibialis_Stretch",CoachBandAnchor.FOOT_HANDS),
        BandSpec("Quad_Stretch",CoachBandAnchor.FOOT_HANDS),
        BandSpec("Seated_Hamstring_and_Calf_Stretch",CoachBandAnchor.FOOT_HANDS),
        BandSpec("Standing_Hamstring_and_Calf_Stretch",CoachBandAnchor.FOOT_HANDS),
    )
    return specs.map { spec ->
        var support:CoachSupport?=null
        var setup="Set the band securely and brace your trunk before moving."
        var cue="Move against the band with control and return slowly."
        fun pose(t:Float):CoachPose {
            val base=equipmentPose(front=spec.front,upperL=-8f,upperR=8f,foreL=-6f,foreR=6f)
            return when(spec.id) {
                "Back_Flyes_-_With_Bands","Band_Pull_Apart","Cross_Over_-_With_Bands" -> {
                    setup="Hold your arms at shoulder height with soft elbows and your feet planted."
                    cue=if(spec.id=="Cross_Over_-_With_Bands")"Bring your arms together across your chest, then open slowly."
                        else "Open your arms out to your sides without shrugging or bending your elbows."
                    val spread=if(spec.id=="Cross_Over_-_With_Bands")1f-t else t
                    val projection=.20f+.80f*spread
                    equipmentPose(front=true,upperL=-90f,foreL=-90f,upperR=90f,foreR=90f)
                        .copy(upperArmProjectionL=projection,upperArmProjectionR=projection,
                            forearmProjectionL=projection,forearmProjectionR=projection,
                            handL=ep(.415f-.26f*projection,.29f),handR=ep(.585f+.26f*projection,.29f),
                            elbowL=ep(.415f-.125f*projection,.29f),elbowR=ep(.585f+.125f*projection,.29f))
                }
                "Band_Good_Morning","Band_Good_Morning_Pull_Through" -> {
                    setup="Loop the band securely behind your neck and keep a small bend in your knees."
                    cue="Send your hips back with a long spine, then extend your hips to stand."
                    val hip=ep(.5f-.10f*t,.51f+.035f*t)
                    val result=equipmentPose(hip,180f-76f*t,kneeL=ep(.54f,.69f),ankleL=ep(.50f,.838f),
                        kneeR=ep(.52f,.69f),ankleR=ep(.48f,.838f))
                    val shoulder=result.shoulderL.lerp(result.shoulderR,.5f)
                    result.copy(handL=shoulder.offset(.035f,.02f),handR=shoulder.offset(.02f,.025f),
                        elbowL=shoulder.offset(.10f,.10f),elbowR=shoulder.offset(.085f,.11f))
                }
                "Band_Hip_Adductions" -> {
                    setup="Stand side-on to a low anchor with the band around the nearer ankle."
                    cue="Draw the working leg inward toward the standing leg, then let it return outward."
                    val root=base.pelvis.offset(-BodyModel.HIP_HALF)
                    val dx=-.18f+.22f*t
                    val ankle=root.offset(dx,sqrt(.334f*.334f-dx*dx))
                    base.copy(ankleL=ankle,footL=ankle.offset(-.025f,.018f),
                        kneeL=root.lerp(ankle,.168f/.334f),handR=ep(.68f,.48f))
                }
                "Hip_Extension_with_Bands" -> {
                    setup="Face the low anchor and use the post for balance."
                    cue="Move the banded leg backward with a straight knee and a steady pelvis."
                    base.copy(ankleL=ep(.47f-.25f*t,.837f-.12f*t),footL=ep(.54f-.25f*t,.85f-.12f*t),
                        kneeL=ep(.48f-.13f*t,.68f-.06f*t),handR=ep(.76f,.45f),elbowR=ep(.66f,.40f))
                }
                "Hip_Flexion_with_Band" -> {
                    setup="Face away from the low anchor with the band secured around one ankle."
                    cue="Lift your knee to hip height and return without leaning back."
                    base.copy(kneeL=ep(.46f+.17f*t,.68f-.17f*t),ankleL=ep(.46f+.17f*t,.837f-.17f*t),
                        footL=ep(.53f+.17f*t,.85f-.17f*t))
                }
                "Hip_Lift_with_Band" -> {
                    setup="Lie on your back with bent knees and the secured band across your hips."
                    cue="Press through your heels and raise your hips against the band, keeping your shoulders down."
                    supine(hip=ep(.48f,.80f-.13f*t),upper=ep(.27f,.80f),knee=ep(.63f,.70f),ankle=ep(.70f,.836f))
                }
                "Band_Skull_Crusher","Bench_Press_-_With_Bands" -> {
                    support=CoachSupport(ep(.20f,.66f),ep(.61f,.66f))
                    setup="Lie supported on the flat bench with the band secured under its head end."
                    cue=if(spec.id=="Band_Skull_Crusher")"Keep your upper arms still as you extend and bend your elbows."
                        else "Lower the handles to chest level, then press them above your chest."
                    val p=equipmentPose(ep(.54f,.62f),270f,upperL=175f,foreL=-90f-90f*t,
                        upperR=175f,foreR=-90f-90f*t,kneeL=ep(.69f,.65f),ankleL=ep(.71f,.838f),
                        kneeR=ep(.68f,.66f),ankleR=ep(.69f,.838f))
                    if(spec.id=="Band_Skull_Crusher")p else p.copy(handL=ep(.36f,.55f-.20f*t),handR=ep(.345f,.56f-.20f*t),
                        elbowL=ep(.45f,.66f),elbowR=ep(.44f,.67f))
                }
                "Calf_Raises_-_With_Bands" -> {
                    setup="Stand on the band with the handles held at your shoulders."
                    cue="Keep the handles still relative to your shoulders as you rise onto your toes."
                    equipmentPose(ep(.50f,.51f-.045f*t),front=true,upperL=-85f,foreL=-175f,upperR=85f,foreR=175f,
                        ankleL=ep(.44f,.838f-.045f*t),ankleR=ep(.56f,.838f-.045f*t))
                        .copy(footL=ep(.42f,.855f),footR=ep(.58f,.855f))
                }
                "Lateral_Raise_-_With_Bands" -> {
                    setup="Stand on the center of the band with one handle in each hand."
                    cue="Raise your arms out to shoulder height with soft elbows and a still torso."
                    equipmentPose(front=true,upperL=-10f-82f*t,foreL=-5f-82f*t,upperR=10f+82f*t,foreR=5f+82f*t)
                }
                "Shoulder_Press_-_With_Bands" -> {
                    setup="Stand on the band with its handles at shoulder height."
                    cue="Press overhead without arching your lower back, then lower to your shoulders."
                    equipmentPose(ep(.5f,.55f),front=true,upperL=-85f-85f*t,foreL=-177f,
                        upperR=85f+85f*t,foreR=177f)
                }
                "Squats_-_With_Bands" -> {
                    setup="Stand evenly on the band and hold the handles beside your face."
                    cue="Sit down between your heels, keeping your knees aligned with your toes, then stand."
                    equipmentPose(ep(.5f,.51f+.17f*t),front=true,upperL=-83f,foreL=-175f,upperR=83f,foreR=175f,
                        kneeL=ep(.34f,.68f),ankleL=ep(.37f,.838f),kneeR=ep(.66f,.68f),ankleR=ep(.63f,.838f))
                }
                "Upright_Row_-_With_Bands" -> {
                    setup="Stand on the band and hold the handles in front of your thighs."
                    cue="Lead with your elbows as the handles rise close to your torso, then lower slowly."
                    equipmentPose(front=true,upperL=-10f-100f*t,foreL=-5f-150f*t,upperR=10f+100f*t,foreR=5f+150f*t)
                }
                "Speed_Band_Overhead_Triceps" -> {
                    setup="Stand over the secured band with your elbows raised beside your head."
                    cue="Keep your upper arms still while straightening your elbows against the band."
                    equipmentPose(ep(.5f,.55f),upperL=178f,foreL=-90f-90f*t,upperR=178f,foreR=-90f-90f*t)
                }
                "External_Rotation_with_Band","Internal_Rotation_with_Band" -> {
                    setup="Keep your working elbow bent to a right angle and pressed gently against your ribs."
                    cue=if(spec.id.startsWith("External"))"Rotate your forearm away from your stomach without moving your elbow."
                        else "Rotate your forearm inward toward your stomach without moving your elbow."
                    val amount=if(spec.id.startsWith("External"))t else 1f-t
                    val angle=(45f+120f*amount)*PI/180.0
                    val dx=(.135f*cos(angle)).toFloat()
                    val projection=sqrt(dx*dx+.018f*.018f)/.135f
                    equipmentPose(front=true,upperL=0f,foreL=90f).copy(
                        elbowL=ep(.415f,.415f),handL=ep(.415f+dx,.433f),
                        forearmProjectionL=projection,projectedArms=true,
                        handR=ep(.63f,.53f),elbowR=ep(.61f,.41f))
                }
                "Monster_Walk" -> {
                    setup="Place loops around your ankles and above your knees, keeping light tension in both."
                    cue="Take short steps forward, then take short steps back without letting your knees collapse inward."
                    val stride=if(t<.5f)t*2f else (1f-t)*2f
                    equipmentPose(ep(.50f,.55f),front=true,kneeL=ep(.36f,.69f),ankleL=ep(.35f,.835f-.09f*stride),
                        kneeR=ep(.64f,.69f),ankleR=ep(.65f,.835f-.04f*(1f-stride)))
                }
                "Seated_Band_Hamstring_Curl" -> {
                    support=CoachSupport(ep(.25f,.67f),ep(.52f,.67f))
                    setup="Sit on a bench facing the low anchor with the band behind your ankles."
                    cue="Bend your knees to draw your heels toward the bench, then straighten with control."
                    equipmentPose(ep(.43f,.64f),195f,kneeL=ep(.59f,.66f),ankleL=ep(.75f-.15f*t,.68f+.14f*t),
                        kneeR=ep(.58f,.67f),ankleR=ep(.74f-.15f*t,.69f+.14f*t))
                }
                "Hamstring_Stretch","IT_Band_and_Glute_Stretch","Intermediate_Groin_Stretch" -> {
                    setup="Lie on your back with a strap around the ball of the working foot."
                    cue=when(spec.id){"IT_Band_and_Glute_Stretch"->"Guide the straight leg across your body while keeping your shoulders down."
                        "Intermediate_Groin_Stretch"->"Guide the straight leg outward gently, keeping the opposite hip grounded."
                        else->"Use gentle strap tension to draw the raised leg toward you without bending your knee."}
                    val across=spec.id=="IT_Band_and_Glute_Stretch"
                    val outward=spec.id=="Intermediate_Groin_Stretch"
                    val ankle=ep(if(across).65f-.08f*t else if(outward).67f+.10f*t else .48f-.045f*t,
                        if(across||outward).59f+.05f*t else .47f-.02f*t)
                    supine(knee=ep(.64f,.81f),ankle=ep(.80f,.82f),arms=FloorHands.REACH,hand=ep(.44f,.64f))
                        .copy(kneeL=ep(.48f,.635f),ankleL=ankle,footL=ankle.offset(-.045f,-.05f))
                }
                "Intermediate_Hip_Flexor_and_Quad_Stretch","Quad_Stretch" -> {
                    val prone=spec.id.startsWith("Intermediate")
                    setup=if(prone)"Lie face down with a strap around one foot and the strap held over your shoulder."
                        else "Lie on your side with the strap around the top foot and the lower knee bent for balance."
                    cue="Bend the working knee and gently guide the heel toward your hip without pulling hard."
                    posture(ep(.48f,.79f),ep(if(prone).69f else .26f,.78f-.035f*t),ep(.70f,.65f),ep(.78f,.57f),
                        ep(.32f,.80f),ep(.34f+.035f*t,.65f-.035f*t),
                        kneeR=ep(.40f,.80f),ankleR=ep(.25f,.83f)).copy(footL=ep(.40f+.035f*t,.64f-.035f*t))
                }
                "Peroneals_Stretch","Posterior_Tibialis_Stretch","Seated_Hamstring_and_Calf_Stretch" -> {
                    setup="Sit with your working leg extended and a strap around the front of the foot."
                    cue=when(spec.id){"Peroneals_Stretch"->"Gently guide the sole inward using the strap."
                        "Posterior_Tibialis_Stretch"->"Gently guide the sole outward using the strap."
                        else->"Lean forward slightly and use gentle strap tension to draw your toes back."}
                    val side=if(spec.id=="Peroneals_Stretch")-1f else if(spec.id=="Posterior_Tibialis_Stretch")1f else 0f
                    posture(ep(.39f,.80f),ep(.40f+.025f*t,.58f),ep(.52f,.65f),ep(.62f,.73f),ep(.55f,.80f),ep(.72f,.80f),
                        kneeR=ep(.55f,.815f),ankleR=ep(.71f,.82f))
                        .copy(footL=ep(.75f+side*.04f*t,.74f-.015f*t))
                }
                "Standing_Hamstring_and_Calf_Stretch" -> {
                    setup="Place one heel ahead of you with the working leg straight and a strap around the forefoot."
                    cue="Bend the standing knee, hinge forward and gently draw the working toes upward."
                    posture(ep(.43f,.57f),ep(.54f+.04f*t,.38f+.03f*t),ep(.62f,.49f),ep(.68f,.60f),
                        ep(.62f,.69f),ep(.74f,.83f),kneeR=ep(.43f,.72f),ankleR=ep(.39f,.835f))
                        .copy(footL=ep(.79f,.78f-.025f*t))
                }
                else -> error("Unauthored band motion: "+spec.id)
            }
        }
        val low=pose(0f);val mid=pose(.5f);val high=pose(1f)
        val rotation=spec.id in listOf("External_Rotation_with_Band","Internal_Rotation_with_Band")
        val poses=if(rotation)(0..128).map { pose(((1.0-cos(2.0*PI*it/128))/2.0).toFloat()) }
            else if(spec.id=="Monster_Walk")listOf(low,mid,high,mid,low)
            else listOf(low,mid,high,high,mid,low)
        equipRoutine(spec.id,CoachEquipment.RESISTANCE_BAND,poses,setup,cue,
            if(spec.front)CoachView.FRONT else CoachView.SIDE,support,
            if(spec.id=="Speed_Band_Overhead_Triceps")3.5f else 7f)
            .copy(bandAnchor=spec.anchor,anchorPoint=spec.point,continuousKeyframes=rotation)
    }
}
