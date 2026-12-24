package com.alderrhythm.app.engine

internal enum class ScalingType { MOBILITY, BODYWEIGHT, WEIGHTED }

internal data class ExerciseRating(
    val base: Double,
    val minimum: Double,
    val maximum: Double,
    val type: ScalingType,
)

/** Maps stable exercise IDs to the supplied base, range and scaling type. */
internal object ExerciseDifficultyCatalog {
    val coached by lazy { parse(COACHED_ROWS) }
    val reference by lazy { parse(REFERENCE_ROWS) }

    fun find(id: String): ExerciseRating? = coached[id] ?: reference[id]

    private fun parse(rows: String): Map<String, ExerciseRating> = rows.trim().lineSequence().associate { row ->
        val (id, base, minimum, maximum, type) = row.split('|')
        val scaling = when (type) {
            "M" -> ScalingType.MOBILITY
            "BW" -> ScalingType.BODYWEIGHT
            "W" -> ScalingType.WEIGHTED
            else -> error("Unknown scaling type for $id: $type")
        }
        id to ExerciseRating(base.toDouble(), minimum.toDouble(), maximum.toDouble(), scaling)
    }
}

private const val COACHED_ROWS = """
warmup-march|2|1.0|3.0|BW
goblet-stand|4|2.5|6.0|W
dumbbell-stand|4|2.5|6.0|W
chair-stand|2|1.0|3.5|BW
glute-bridge|2|1.0|3.5|BW
dumbbell-bench|5|3.5|8.0|W
dumbbell-floor|5|3.5|7.5|W
wall-press|2|1.0|3.5|BW
incline-push|3|2.0|4.5|BW
band-pull|2|1.0|3.5|W
band-row|2|1.0|4.0|W
dumbbell-row|4|2.5|6.5|W
barbell-curl|4|2.5|6.5|W
tandem|2|1.0|3.0|BW
bike|2|1.0|4.0|BW
walk|2|1.0|3.5|BW
cooldown-stretch|1|0.5|2.0|M
reverse-lunge|4|2.5|6.0|BW
dumbbell-rdl|4|2.5|6.5|W
overhead-press|5|3.5|7.5|W
band-press|3|1.5|5.0|W
one-arm-standing-row|4|2.5|6.0|W
single-leg-reach|2|1.0|3.5|BW
bodyweight-squat|4|2.5|6.0|BW
dumbbell-goblet-squat|5|3.5|7.5|W
kettlebell-goblet-squat|5|3.5|7.5|W
split-squat|5|3.5|8.0|W
single-leg-bridge|4|2.5|6.0|BW
hip-thrust|4|2.5|6.5|W
barbell-deadlift|7|5.5|10.0|W
pushup|4|2.5|6.5|BW
standing-press|5|3.5|7.5|W
barbell-bench|6|4.5|9.0|W
dumbbell-curl|4|2.5|6.0|W
superman|2|1.0|3.5|BW
plank|4|2.5|6.5|BW
bird-dog|2|1.0|3.5|BW
arm-circles|1|0.5|2.0|M
standing-calf-raise|2.5|1.5|4.0|BW
prone-w|2|1.0|3.5|BW
standing-ankle-rock|1|0.5|2.0|M
bulgarian-split-squat|7|5.5|9.5|W
dumbbell-lateral-raise|4|2.5|5.5|W
dumbbell-triceps-extension|4|2.5|6.0|W
dumbbell-reverse-fly|4|2.5|5.5|W
hammer-curl|4|2.5|6.0|W
side-plank|4|2.5|6.5|BW
dead-bug|2|1.0|3.5|BW
knee-pushup|3|2.0|4.5|BW
close-wall-press|2|1.0|3.5|BW
wall-shoulder-tap|2|1.0|3.5|BW
prone-y|2|1.0|3.5|BW
prone-t|2|1.0|3.5|BW
wall-angel|2|1.0|3.0|BW
shoulder-blade-squeeze|1.5|0.5|2.5|BW
wall-sit|3|1.5|4.5|BW
clamshell|2|1.0|3.0|BW
toe-taps|2|1.0|3.5|BW
heel-slide|1.5|0.5|2.5|BW
knee-plank|3|1.5|4.0|BW
knee-side-plank|3|1.5|4.0|BW
heel-toe-walk|2|1.0|3.0|BW
standing-back-leg|2|1.0|3.0|BW
standing-knee-lift|2|1.0|3.0|BW
step-touch|2|1.0|3.5|BW
low-impact-jack|2.5|1.5|4.0|BW
open-book|1|0.5|2.0|M
leg-swing|1|0.5|2.0|M
toe-raise|1|0.5|2.0|M
heel-dig|1.5|0.5|2.5|BW
shoulder-roll|1|0.5|2.0|M
pelvic-tilt|1|0.5|2.0|M
neck-turn|0.5|0.0|1.0|M
"""

// The three rows absent from the supplied table use the range for comparable dumbbell isolation movements.
private const val REFERENCE_ROWS = """
90_90_Hamstring|1|0.5|2.0|M
Ab_Roller|5|3.5|7.5|BW
Adductor_Groin|1|0.5|2.0|M
Air_Bike|7|5.0|10.0|BW
Alternate_Heel_Touchers|3|2.0|4.5|BW
Ankle_Circles|0|0.0|0.5|M
Arnold_Dumbbell_Press|5|3.5|7.5|W
Back_Flyes_-_With_Bands|3|1.5|4.5|W
Ball_Leg_Curl|4|2.5|5.5|BW
Band_Good_Morning|3|1.5|4.5|W
Band_Hip_Adductions|2|1.0|3.5|W
Band_Skull_Crusher|3|1.5|4.5|W
Barbell_Hip_Thrust|5|3.5|8.0|W
Barbell_Incline_Bench_Press_-_Medium_Grip|6|4.5|9.0|W
Barbell_Lunge|7|5.5|9.5|W
Barbell_Seated_Calf_Raise|4|2.5|6.0|W
Barbell_Shrug|5|3.5|7.5|W
Barbell_Squat|7|5.5|10.0|W
Barbell_Squat_To_A_Bench|6|4.5|9.0|W
Barbell_Step_Ups|7|5.5|9.5|W
Bent-Knee_Hip_Raise|3|2.0|4.5|BW
Bent_Over_Barbell_Row|6|4.5|9.0|W
Bent_Over_Two-Dumbbell_Row|5|3.5|7.5|W
Bent_Over_Two-Dumbbell_Row_With_Palms_In|5|3.5|7.5|W
Bodyweight_Walking_Lunge|5|3.5|7.0|BW
Burpees|7|5.5|9.5|BW
Butt_Kicks|3|2.0|4.5|BW
Calf_Raises_-_With_Bands|2|1.0|3.5|W
Calf_Stretch_Hands_Against_Wall|1|0.5|2.0|M
Cat_Stretch|1|0.5|2.0|M
Chest_And_Front_Of_Shoulder_Stretch|1|0.5|2.0|M
Childs_Pose|1|0.5|2.0|M
Chin-Up|7|5.5|9.0|BW
Close-Grip_Barbell_Bench_Press|6|4.5|9.0|W
Close-Grip_Dumbbell_Press|5|3.5|7.5|W
Close-Grip_Standing_Barbell_Curl|4|2.5|6.0|W
Concentration_Curls|4|2.5|5.5|W
Cross-Body_Crunch|3|2.0|4.5|BW
Cross_Over_-_With_Bands|3|1.5|4.5|W
Crunch_-_Hands_Overhead|3|2.0|4.5|BW
Crunches|3|2.0|4.5|BW
Decline_Barbell_Bench_Press|6|4.5|9.0|W
Decline_Dumbbell_Bench_Press|5|3.5|7.5|W
Decline_Push-Up|5|3.5|7.0|BW
Dumbbell_Bench_Press_with_Neutral_Grip|5|3.5|8.0|W
Dumbbell_Flyes|4|2.5|6.0|W
Dumbbell_Incline_Row|4|2.5|6.5|W
Dumbbell_Lunges|5|3.5|8.0|W
Dumbbell_Lying_Pronation|3|1.5|4.5|W
Dumbbell_Lying_Supination|3|1.5|4.5|W
Dumbbell_Seated_One-Leg_Calf_Raise|4|2.5|6.0|W
Dumbbell_Shrug|4|2.5|6.5|W
Dumbbell_Side_Bend|4|2.5|6.0|W
Dumbbell_Squat|5|3.5|8.0|W
Dumbbell_Step_Ups|5|3.5|7.5|W
EZ-Bar_Curl|4|2.5|6.0|W
Elliptical_Trainer|3|1.5|7.0|BW
Exercise_Ball_Crunch|3|2.0|4.5|BW
Exercise_Ball_Pull-In|4|2.5|5.5|BW
External_Rotation|2|1.0|3.5|W
External_Rotation_with_Band|2|1.0|3.5|W
Flutter_Kicks|3|2.0|5.0|BW
Front_Barbell_Squat|8|6.5|10.0|W
Front_Dumbbell_Raise|4|2.5|5.5|W
Front_Squats_With_Two_Kettlebells|8|6.5|9.5|W
Glute_Kickback|3|2.0|4.5|BW
Good_Morning|6|4.5|9.0|W
Hammer_Grip_Incline_DB_Bench_Press|5|3.5|7.5|W
Hamstring_Stretch|1|0.5|2.0|M
Hanging_Leg_Raise|6|4.5|8.0|BW
High_Knees|4|2.5|6.5|BW
Hip_Extension_with_Bands|2|1.0|3.5|W
Hip_Flexion_with_Band|2|1.0|3.5|W
Inchworm|5|3.5|6.5|BW
Incline_Dumbbell_Curl|4|2.5|6.0|W
Incline_Dumbbell_Flyes|4|2.5|6.0|W
Incline_Dumbbell_Press|5|3.5|8.0|W
Incline_Hammer_Curls|4|2.5|6.0|W
Incline_Push-Up_Close-Grip|4|2.5|5.5|BW
Incline_Push-Up_Wide|4|2.5|5.5|BW
Internal_Rotation_with_Band|2|1.0|3.5|W
Jumping_Jacks|3|2.0|5.0|BW
Kettlebell_Halo|4|2.5|6.0|W
Kettlebell_One-Legged_Deadlift|7|5.5|9.0|W
Kettlebell_Overhead_Triceps_Extension|5|3.5|7.0|W
Kettlebell_Sumo_High_Pull|6|4.5|8.5|W
Kettlebell_Thruster|7|5.5|9.5|W
Kettlebell_Turkish_Get-Up_Lunge_style|8|6.5|10.0|W
Kettlebell_Windmill|6|4.5|8.5|W
Kneeling_Forearm_Stretch|1|0.5|2.0|M
Kneeling_Hip_Flexor|1|0.5|2.0|M
Lateral_Raise_-_With_Bands|3|1.5|4.5|W
Lying_Dumbbell_Tricep_Extension|5|3.5|7.0|W
Lying_Glute|1|0.5|2.0|M
Lying_Triceps_Press|5|3.5|7.5|W
Medicine_Ball_Chest_Pass|5|3.5|7.0|W
Monster_Walk|2|1.0|4.0|W
Mountain_Climbers|4|2.5|6.5|BW
Narrow_Stance_Squats|5|3.5|8.0|W
On_Your_Side_Quad_Stretch|1|0.5|2.0|M
One-Arm_Kettlebell_Floor_Press|5|3.5|7.5|W
One-Arm_Kettlebell_Row|5|3.5|7.5|W
One-Arm_Kettlebell_Swings|6|4.5|8.5|W
One-Arm_Side_Laterals|4|2.5|5.5|W
One_Arm_Dumbbell_Bench_Press|5|3.5|7.5|W
One_Knee_To_Chest|1|0.5|2.0|M
Overhead_Slam|6|4.5|8.0|W
Physioball_Hip_Bridge|3|2.0|4.5|BW
Pullups|7|5.5|9.5|BW
Push-Up_Wide|5|3.5|7.0|BW
Push-Ups_-_Close_Triceps_Position|5|3.5|7.0|BW
Push_Up_to_Side_Plank|5|3.5|7.0|BW
Recumbent_Bike|2|1.0|5.0|BW
Reverse_Barbell_Curl|4|2.5|6.0|W
Reverse_Crunch|3|2.0|4.5|BW
Reverse_Grip_Bent-Over_Rows|6|4.5|8.5|W
Romanian_Deadlift|6|4.5|9.0|W
Rope_Jumping|5|3.5|8.0|BW
Rowing_Stationary|5|3.5|8.5|BW
Running_Treadmill|6|4.5|9.5|BW
Russian_Twist|4|2.5|6.0|BW
Scapular_Pull-Up|5|3.5|7.0|BW
Seated_Band_Hamstring_Curl|2|1.0|3.5|W
Seated_Bent-Over_Rear_Delt_Raise|4|2.5|5.5|W
Seated_Dumbbell_Curl|4|2.5|6.0|W
Seated_Leg_Tucks|3|2.0|4.5|BW
Seated_Side_Lateral_Raise|4|2.5|5.5|W
Shadow_Boxing|4|2.5|6.0|BW
Shoulder_Press_-_With_Bands|3|1.5|5.0|W
Shoulder_Stretch|1|0.5|2.0|M
Side_Leg_Raises|3|2.0|4.5|BW
Side_Neck_Stretch|0|0.0|0.5|M
Split_Squat_with_Dumbbells|6|4.5|9.0|W
Squats_-_With_Bands|7|5.5|10.0|W
Standing_Biceps_Stretch|1|0.5|2.0|M
Standing_Hip_Circles|1|0.5|2.0|M
Standing_Lateral_Stretch|1|0.5|2.0|M
Standing_Military_Press|6|4.5|9.0|W
Standing_Overhead_Barbell_Triceps_Extension|5|3.5|7.5|W
Standing_Palms-In_Dumbbell_Press|5|3.5|7.5|W
Step-up_with_Knee_Raise|5|3.5|7.5|BW
Straight-Arm_Dumbbell_Pullover|5|3.5|7.0|W
Sumo_Deadlift|7|5.5|10.0|W
Tricep_Dumbbell_Kickback|4|2.5|5.5|W
Triceps_Stretch|1|0.5|2.0|M
Two-Arm_Kettlebell_Military_Press|6|4.5|8.5|W
Upper_Back_Stretch|1|0.5|2.0|M
Walking_Treadmill|2|1.0|4.5|BW
Wide_Stance_Barbell_Squat|7|5.5|10.0|W
Worlds_Greatest_Stretch|2|1.0|3.5|M
Wrist_Circles|0|0.0|0.5|M
Zottman_Curl|4|2.5|6.0|W
"""
