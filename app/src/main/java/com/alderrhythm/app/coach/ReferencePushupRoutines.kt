package com.alderrhythm.app.coach

import kotlin.math.sqrt

/** Contacts and body angles are specific to each support and hand-position variant. */
internal fun referencePushupRoutines():List<CoachRoutine> {
    data class PushSpec(val id:String,val incline:Boolean=false,val decline:Float=0f,
        val spacing:Float=.018f,val single:Boolean=false,val reverse:Boolean=false,val dumbbell:Boolean=false)
    val specs=listOf(
        PushSpec("Pushups"),PushSpec("Push-Up_Wide",spacing=.065f),
        PushSpec("Push-Ups_-_Close_Triceps_Position",spacing=.005f),
        PushSpec("Pushups_Close_and_Wide_Hand_Positions",spacing=.05f),
        PushSpec("Incline_Push-Up",incline=true,spacing=.025f),
        PushSpec("Incline_Push-Up_Close-Grip",incline=true,spacing=.004f),
        PushSpec("Incline_Push-Up_Medium",incline=true,spacing=.018f),
        PushSpec("Incline_Push-Up_Reverse_Grip",incline=true,reverse=true),
        PushSpec("Incline_Push-Up_Wide",incline=true,spacing=.06f),
        PushSpec("Decline_Push-Up",decline=.16f,spacing=.04f),
        PushSpec("Push-Ups_With_Feet_Elevated",decline=.12f,spacing=.04f),
        PushSpec("Single-Arm_Push-Up",single=true),
        PushSpec("Close-Grip_Push-Up_off_of_a_Dumbbell",spacing=.002f,dumbbell=true),
        PushSpec("Body-Up"),PushSpec("Bench_Dips"),PushSpec("Handstand_Push-Ups"),
        PushSpec("Plyo_Push-up"),PushSpec("Push_Up_to_Side_Plank"),
    )
    return specs.map { spec ->
        var support:CoachSupport?=null
        var prop=CoachProp.MAT
        fun pose(t:Float,wide:Boolean=false,other:Boolean=false):CoachPose {
            if(spec.id=="Bench_Dips"){
                support=CoachSupport(ep(.17f,.625f),ep(.37f,.625f))
                val hipY=.62f+.10f*t
                val hip=ep(.76f-sqrt(.334f*.334f-(.82f-hipY)*(.82f-hipY)),hipY)
                val ankle=ep(.76f,.82f)
                val knee=hip.lerp(ankle,.168f/.334f)
                return posture(hip,hip.offset(-.01f,-.22f),hip.offset(-.13f,-.13f),ep(.34f,.61f),knee,ankle,
                    elbowR=hip.offset(-.145f,-.125f),handR=ep(.32f,.61f),kneeR=knee.offset(-.012f),ankleR=ankle.offset(-.012f))
            }
            if(spec.id=="Handstand_Push-Ups"){
                prop=CoachProp.WALL
                return equipmentPose(ep(.70f,.38f+.11f*t),0f,upperL=40f,foreL=-40f,
                    kneeL=ep(.72f,.21f+.11f*t),ankleL=ep(.74f,.046f+.11f*t),
                    kneeR=ep(.705f,.21f+.11f*t),ankleR=ep(.725f,.046f+.11f*t))
                    .copy(handL=ep(.62f,.837f),handR=ep(.68f,.837f),footL=ep(.78f,.04f+.11f*t),footR=ep(.77f,.04f+.11f*t))
            }
            val bodyUp=spec.id=="Body-Up"
            val ankle=ep(.18f,.81f-spec.decline)
            val angle=when {spec.incline->140f-13f*t;spec.decline>0f->98f-20f*t;bodyUp->100f+8.5f*t;else->114.5f-20f*t}
            val hip=polar(ankle,.334f,angle)
            val shoulder=polar(hip,.22f,angle)
            val handY=if(spec.incline).60f else if(spec.dumbbell).78f else .837f
            val handX=if(bodyUp).86f else if(spec.incline).69f else .70f
            val spacing=if(wide).065f else spec.spacing
            if(spec.incline)support=CoachSupport(ep(.65f,.625f),ep(.89f,.625f))
            if(spec.decline>0f)support=CoachSupport(ep(.10f,.84f-spec.decline),ep(.31f,.84f-spec.decline))
            if(spec.dumbbell)prop=CoachProp.UPRIGHT_DUMBBELL
            var result=posture(hip,shoulder,
                if(bodyUp)ep(.726f,.837f)else shoulder.offset(-.12f,.015f),ep(handX+spacing,handY),
                polar(ankle,.166f,angle),ankle,
                elbowR=shoulder.offset(-.13f,.02f),handR=ep(handX-spacing,handY),
                kneeR=polar(ankle.offset(-.012f,-.005f),.166f,angle),ankleR=ankle.offset(-.012f,-.005f))
                .copy(footL=ankle.offset(-.035f,.05f),footR=ankle.offset(-.055f,.045f),
                    gripAngleL=if(spec.reverse)180f else 0f,gripAngleR=if(spec.reverse)180f else 0f)
            if(spec.single)result=result.copy(handR=hip.offset(.03f,-.045f),elbowR=hip.offset(-.08f,-.09f),
                ankleR=ankle.offset(-.075f,-.015f),footR=ankle.offset(-.105f,.03f))
            if(other)result=result.copy(handR=shoulder.offset(-.04f,-.255f),elbowR=shoulder.offset(-.02f,-.125f),
                ankleR=ankle.offset(.012f),footR=ankle.offset(-.02f,.05f))
            return result
        }
        val high=pose(0f);val low=pose(1f)
        val poses=when(spec.id){
            "Pushups_Close_and_Wide_Hand_Positions"->listOf(high,low,high,pose(0f,true),pose(1f,true),pose(0f,true),high)
            "Push_Up_to_Side_Plank"->{
                val right=pose(0f,other=true)
                val left=high.copy(handL=right.handR,elbowL=right.elbowR,
                    ankleL=right.ankleR,footL=right.footR)
                listOf(high,low,high,right,high,low,high,left,high)
            }
            "Plyo_Push-up"->{
                val airborne=high.copy(handL=high.handL.offset(0f,-.07f),handR=high.handR.offset(0f,-.07f),
                    pelvis=high.pelvis.offset(0f,-.025f),shoulderL=high.shoulderL.offset(0f,-.04f),shoulderR=high.shoulderR.offset(0f,-.04f))
                listOf(high,low,airborne,high)
            }
            else->listOf(high,low,low,high)
        }
        val setup=when(spec.id){"Bench_Dips"->"Place your hands on the bench behind you and extend your legs with heels supported."
            "Handstand_Push-Ups"->"Establish a stable wall-supported handstand with hands planted and your head clear of the floor."
            "Body-Up"->"Start in a forearm plank with palms flat and your body in a long line."
            else->"Set your hands on the support and hold a long line from shoulders to heels."}
        val cue=when(spec.id){"Bench_Dips"->"Bend your elbows to lower your hips close to the bench, then press up."
            "Handstand_Push-Ups"->"Lower slowly toward the floor without resting on your head, then press back up."
            "Body-Up"->"Press through your palms to straighten your elbows, then return to your forearms."
            "Push_Up_to_Side_Plank"->"Perform a push-up, turn into a side plank and raise the upper arm; alternate sides."
            "Plyo_Push-up"->"Lower with control, press until your hands briefly leave the floor, then land softly."
            else->"Bend your elbows to lower your chest while keeping your hips in line, then press up."}
        equipRoutine(spec.id,CoachEquipment.NONE,
            poses,setup,cue,CoachView.THREE_QUARTER,support,if(spec.id=="Plyo_Push-up")3.5f else 5.5f)
            .copy(prop=if(support!=null)CoachProp.BENCH else prop)
    }
}
