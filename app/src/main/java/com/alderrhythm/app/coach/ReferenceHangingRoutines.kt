package com.alderrhythm.app.coach

internal fun referenceHangingRoutines():List<CoachRoutine> {
    val ids=listOf("Chin-Up","Pullups","Wide-Grip_Rear_Pull-Up","Scapular_Pull-Up",
        "Hanging_Leg_Raise","Hanging_Pike","Wind_Sprints","Gorilla_Chin_Crunch","One_Handed_Hang")
    return ids.map { id ->
        val legs=id in listOf("Hanging_Leg_Raise","Hanging_Pike","Wind_Sprints")
        val one=id=="One_Handed_Hang"
        val barY=if(legs||one).035f else .12f
        val front=!legs&&!one
        val width=when(id){"Chin-Up"->.065f;"Wide-Grip_Rear_Pull-Up"->.21f;else->.16f}
        fun pose(t:Float,right:Boolean=false):CoachPose {
            val startHip=if(legs).515f else if(one).515f else if(id=="Chin-Up").60f else if(id=="Wide-Grip_Rear_Pull-Up").57f else .585f
            val rise=if(id=="Scapular_Pull-Up").025f else if(legs||one)0f else startHip-if(id=="Wide-Grip_Rear_Pull-Up").37f else .40f
            val hip=ep(.5f,startHip-rise*t)
            var result=equipmentPose(hip,front=front,upperL=175f,foreL=175f,upperR=-175f,foreR=-175f,
                kneeL=ep(if(front).45f else .52f,hip.y+.15f),ankleL=ep(if(front).44f else .43f,hip.y+.23f),
                kneeR=ep(if(front).55f else .51f,hip.y+.15f),ankleR=ep(if(front).56f else .42f,hip.y+.23f))
                .copy(handL=ep(if(front).5f-width else .508f,barY),handR=ep(if(front).5f+width else .492f,barY),
                    elbowL=ep(if(front).35f else .43f,barY+.13f),elbowR=ep(if(front).65f else .42f,barY+.13f),
                    footL=ep(if(front).415f else .50f,hip.y+.245f),footR=ep(if(front).585f else .49f,hip.y+.245f),
                    gripAngleL=if(id=="Chin-Up")180f else 0f,gripAngleR=if(id=="Chin-Up")180f else 0f)
            if(front&&id!="Gorilla_Chin_Crunch")result=result.copy(thighProjectionL=.45f,thighProjectionR=.45f,
                kneeL=ep(.45f,hip.y+.075f),kneeR=ep(.55f,hip.y+.075f),
                ankleL=ep(.47f,hip.y+.23f),ankleR=ep(.53f,hip.y+.23f),
                footL=ep(.445f,hip.y+.245f),footR=ep(.555f,hip.y+.245f))
            when(id){
                "Scapular_Pull-Up"->result=result.copy(shoulderElevation=-.025f*t)
                "Wide-Grip_Rear_Pull-Up"->result=result.copy(head=result.head.offset(.025f*t),neck=result.neck.offset(.012f*t))
                "Hanging_Leg_Raise"->{
                    val angle=90f*t
                    result=result.copy(kneeL=polar(hip,.168f,angle),ankleL=polar(hip,.334f,angle),
                        kneeR=polar(hip.offset(-.012f),.168f,angle),ankleR=polar(hip.offset(-.012f),.334f,angle),
                        footL=polar(hip,.334f,angle).offset(.075f,.015f),footR=polar(hip.offset(-.012f),.334f,angle).offset(.075f,.015f))
                }
                "Hanging_Pike"->{
                    val pikeHip=ep(.5f+.04f*t,.515f-.10f*t)
                    val shoulder=ep(.5f-.10f*t,.295f-.05f*t)
                    val neck=shoulder.offset((shoulder.x-pikeHip.x)*.118f,(shoulder.y-pikeHip.y)*.118f)
                    result=result.copy(pelvis=pikeHip,shoulderL=shoulder.offset(.008f),shoulderR=shoulder.offset(-.008f),
                        neck=neck,head=neck.offset((shoulder.x-pikeHip.x)*.341f,(shoulder.y-pikeHip.y)*.341f),
                        kneeL=ep(.66f-.12f*t,.515f-.23f*t),ankleL=ep(.67f-.18f*t,.68f-.55f*t),
                        kneeR=ep(.65f-.12f*t,.525f-.23f*t),ankleR=ep(.66f-.18f*t,.69f-.55f*t),
                        footL=ep(.74f-.19f*t,.695f-.55f*t),footR=ep(.73f-.19f*t,.705f-.55f*t))
                }
                "Wind_Sprints"->{
                    val knee=ep(.50f+.16f*t,.683f-.168f*t)
                    val ankle=ep(.50f+.16f*t,.849f-.168f*t)
                    result=if(!right)result.copy(kneeL=knee,ankleL=ankle,footL=ankle.offset(.075f,.01f),
                        kneeR=ep(.49f,.68f),ankleR=ep(.49f,.837f),footR=ep(.565f,.85f))
                    else result.copy(kneeR=knee,ankleR=ankle,footR=ankle.offset(.075f,.01f),
                        kneeL=ep(.50f,.68f),ankleL=ep(.50f,.837f),footL=ep(.575f,.85f))
                }
                "Gorilla_Chin_Crunch"->result=result.copy(kneeL=ep(.48f,.74f-.39f*t),ankleL=ep(.64f,.75f-.35f*t),
                    kneeR=ep(.49f,.75f-.39f*t),ankleR=ep(.65f,.76f-.35f*t),
                    footL=ep(.71f,.76f-.35f*t),footR=ep(.72f,.77f-.35f*t))
                "One_Handed_Hang"->result=result.copy(handR=ep(.60f,.54f),elbowR=ep(.61f,.41f),
                    ankleL=ep(.47f,.835f),ankleR=ep(.53f,.835f),kneeL=ep(.47f,.67f),kneeR=ep(.53f,.67f),
                    footL=ep(.55f,.85f),footR=ep(.61f,.85f),shoulderElevation=.012f*t,
                    pelvis=result.pelvis.offset(0f,.012f*t),shoulderL=result.shoulderL.offset(0f,.012f*t),
                    shoulderR=result.shoulderR.offset(0f,.012f*t))
            }
            return result
        }
        val low=pose(0f);val high=pose(1f)
        val poses=if(id=="Wind_Sprints")listOf(low,high,low,pose(1f,true),low)else listOf(low,high,high,low)
        val setup=if(one)"Keep both feet on the floor while taking most of your weight through one hand on the bar."
            else "Take a secure grip on the bar and begin without swinging."
        val cue=when(id){"Scapular_Pull-Up"->"Keep your elbows straight and lift your body slightly by drawing your shoulders down."
            "Hanging_Leg_Raise"->"Raise both straight legs to hip height, then lower without swinging."
            "Hanging_Pike"->"Begin with bent knees, then curl your pelvis and extend your legs upward toward the bar."
            "Wind_Sprints"->"Alternate bringing each knee up toward your chest while the other leg lowers."
            "Gorilla_Chin_Crunch"->"Pull yourself up as you curl your knees toward your chest, then lower together."
            "One_Handed_Hang"->"Let the shoulder take a gentle stretch while keeping your feet supported; switch hands."
            "Wide-Grip_Rear_Pull-Up"->"Pull under control toward the back of the bar without jutting or forcing your neck."
            else->"Draw your elbows down to pull your chin above the bar, then lower slowly."}
        equipRoutine(id,CoachEquipment.NONE,poses,setup,cue,if(front)CoachView.FRONT else CoachView.SIDE,seconds=6f)
            .copy(prop=CoachProp.PULL_UP_BAR,anchorPoint=ep(.5f,barY))
    }
}
