package com.alderrhythm.app.coach

import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** Continuous machine cycles are sampled densely so neither the pedals nor the gait stop at each key. */
internal fun referenceCardioRoutines():List<CoachRoutine> = buildList {
    fun cycle(id:String,prop:CoachProp,seconds:Float,setup:String,cue:String,
        equipment:CoachEquipment=CoachEquipment.NONE,view:CoachView=CoachView.SIDE,
        pose:(Float)->CoachPose):CoachRoutine {
        val frames=(0..128).map { index ->
            val phase=if(index==128)0f else index/128f
            CoachKeyframe(index/128f,cue,cue,BreathPhase.STEADY,pose(phase))
        }
        return CoachRoutine(id,id.replace('_',' '),view,prop,equipment,seconds,frames,
            listOf(setup,cue),id.replace('_',' ')+". "+setup+" "+cue,continuousKeyframes=true)
    }
    listOf("Walking_Treadmill","Jogging_Treadmill","Running_Treadmill").forEachIndexed { speed,id ->
        add(cycle(id,CoachProp.TREADMILL,listOf(2.1f,1.3f,.95f)[speed],
            "Start the belt at a manageable pace with the safety stop attached.",
            "Keep your posture tall and let your arms swing opposite your legs.") { phase ->
            val theta=2*PI*phase
            val stride=listOf(.105f,.13f,.15f)[speed]
            val lift=listOf(.045f,.09f,.14f)[speed]
            val bob=if(speed==0).004f else if(speed==1).015f else .036f
            val hip=ep(.48f,.51f-if(speed==0)bob*(1f-cos(2*theta).toFloat()) else bob*cos(theta).toFloat().pow(2))
            fun ankle(offset:Double):Vec2 {
                val a=theta+offset
                val flight=if(speed==0)0f else (if(speed==1).025f else .05f)*abs(cos(theta).toFloat()).pow(8)
                // The belt carries the planted foot from front to back; recovery travels back to front.
                return ep(.48f+stride*cos(a).toFloat(),.817f-lift*max(0f,-sin(a).toFloat())-flight)
            }
            val left=ankle(0.0);val right=ankle(PI)
            val swing=cos(theta).toFloat()*if(speed==0)22f else 35f
            equipmentPose(hip,if(speed==0)180f else 172f,upperL=-swing,foreL=if(speed==0)-swing+18f else 80f-swing,
                upperR=swing,foreR=if(speed==0)swing+18f else 80f+swing,
                kneeL=solveTwoBone(hip,left,BodyModel.THIGH,BodyModel.SHIN,1f),ankleL=left,
                kneeR=solveTwoBone(hip,right,BodyModel.THIGH,BodyModel.SHIN,1f),ankleR=right)
                .copy(footL=left.offset(.075f,.015f),footR=right.offset(.075f,.015f))
        })
    }
    add(cycle("Recumbent_Bike",CoachProp.RECUMBENT_BIKE,3f,
        "Sit back in the supported seat and adjust it so your knees remain soft at full extension.",
        "Pedal smoothly while your back remains supported.") { phase ->
        val a=2*PI*phase
        val hip=ep(.28f,.64f)
        fun pedal(offset:Double)=ep(.59f+.065f*cos(a+offset).toFloat(),.71f+.065f*sin(a+offset).toFloat())
        val footL=pedal(0.0);val footR=pedal(PI)
        val ankleL=footL.offset(-.08359f,-.01543f);val ankleR=footR.offset(-.08359f,-.01543f)
        equipmentPose(hip,195f,upperL=0f,foreL=30f,upperR=0f,foreR=30f,
            kneeL=solveTwoBone(hip,ankleL,BodyModel.THIGH,BodyModel.SHIN),ankleL=ankleL,
            kneeR=solveTwoBone(hip,ankleR,BodyModel.THIGH,BodyModel.SHIN),ankleR=ankleR)
            .copy(footL=footL,footR=footR,pedalAngleDeg=phase*360f)
    })
    add(cycle("Fan_Bike",CoachProp.FAN_BIKE,2.2f,
        "Adjust the seat, then take a secure grip on both moving handles.",
        "Pedal while pushing one handle and pulling the other; keep your trunk controlled.") { phase ->
        val motion=cos(2*PI*phase).toFloat()
        CoachCatalog.sampleBikePose(phase*360f).copy(handL=ep(.665f+.065f*motion,.46f+.018f*motion),
            handR=ep(.665f-.065f*motion,.46f-.018f*motion))
    })
    add(cycle("Elliptical_Trainer",CoachProp.ELLIPTICAL,2.8f,
        "Step securely onto the pedals and hold the moving handles.",
        "Move in smooth opposing strides while your feet remain planted on the pedals.") { phase ->
        val a=2*PI*phase
        val hip=ep(.5f,.51f)
        val footL=ep(.50f+.12f*cos(a).toFloat(),.827f+.015f*sin(a).toFloat())
        val footR=ep(.50f-.12f*cos(a).toFloat(),.827f-.015f*sin(a).toFloat())
        val ankleL=footL.offset(-.04f,-.025f);val ankleR=footR.offset(-.04f,-.025f)
        equipmentPose(hip,upperL=35f,foreL=90f,upperR=35f,foreR=90f,
            kneeL=solveTwoBone(hip,ankleL,BodyModel.THIGH,BodyModel.SHIN),ankleL=ankleL,
            kneeR=solveTwoBone(hip,ankleR,BodyModel.THIGH,BodyModel.SHIN),ankleR=ankleR)
            .copy(handL=ep(.56f-.09f*cos(a).toFloat(),.44f-.025f*cos(a).toFloat()),
                handR=ep(.56f+.09f*cos(a).toFloat(),.44f+.025f*cos(a).toFloat()),footL=footL,footR=footR)
    })
    fun rowPose(hipX:Float,spine:Float,hand:Vec2):CoachPose {
        val hip=ep(hipX,.64f);val ankle=ep(.65f,.75f)
        return equipmentPose(hip,spine,upperL=100f,foreL=80f,
            kneeL=solveTwoBone(hip,ankle,BodyModel.THIGH,BodyModel.SHIN,1f),ankleL=ankle,
            kneeR=solveTwoBone(hip,ankle.offset(-.012f,.005f),BodyModel.THIGH,BodyModel.SHIN,1f),ankleR=ankle.offset(-.012f,.005f))
            .copy(handL=hand,handR=hand.offset(-.014f,.008f),footL=ep(.72f,.765f),footR=ep(.708f,.770f))
    }
    val catch=rowPose(.50f,135f,ep(.88f,.62f))
    val drive=rowPose(.36f,135f,ep(.74f,.62f))
    val open=rowPose(.36f,196f,ep(.53f,.55f))
    val finish=rowPose(.36f,196f,ep(.46f,.56f))
    val row=equipRoutine("Rowing_Stationary",CoachEquipment.NONE,
        listOf(catch,drive,open,finish,open,drive,catch),
        "Secure your feet and sit tall at the front of the slide.",
        "Drive with your legs, open your hips, then draw the handle to your ribs. Recover arms, body, then legs.",seconds=5f)
    add(row.copy(prop=CoachProp.ROWER,keyframes=row.keyframes.mapIndexed { index,key ->
        key.copy(progress=listOf(0f,.18f,.30f,.40f,.52f,.72f,1f)[index])
    }))
    add(cycle("Rope_Jumping",CoachProp.NONE,1.1f,
        "Hold the rope ends beside your hips and begin with small, soft jumps.",
        "Turn the rope with your wrists and clear it with a small two-foot jump.",CoachEquipment.JUMP_ROPE,CoachView.FRONT) { phase ->
        val a=2*PI*phase
        val jump=.05f*max(0f,cos(a).toFloat()).pow(8)
        equipmentPose(ep(.5f,.51f-jump),front=true,upperL=-18f,foreL=-45f,upperR=18f,foreR=45f,
            ankleL=ep(.46f,.838f-jump),ankleR=ep(.54f,.838f-jump),
            kneeL=ep(.45f,.68f-jump),kneeR=ep(.55f,.68f-jump))
            .copy(footL=ep(.435f,.854f-jump),footR=ep(.565f,.854f-jump),pedalAngleDeg=phase*360f)
    })
}
