package com.alderrhythm.app.catalog

import com.alderrhythm.app.engine.HomeTraining
import com.alderrhythm.app.engine.MovementRole
import com.alderrhythm.app.engine.movementById
import com.alderrhythm.app.engine.movements

internal enum class LibrarySection(val label: String) {
    ALL("All"), EXERCISES("Exercises"), WARM_UPS("Warm-ups"), STRETCHES("Stretches"),
}

/** The public library is deliberately curated. Historical IDs remain in the source catalog. */
internal object CuratedExerciseLibrary {
    val guidedIds: Set<String> = movements.filter { HomeTraining.canPlan(it.exercise.id) }
        .mapTo(linkedSetOf()) { it.exercise.id }

    val referenceIds: Set<String> = """
        Arnold_Dumbbell_Press Incline_Dumbbell_Press Decline_Dumbbell_Bench_Press Dumbbell_Flyes Incline_Dumbbell_Flyes One_Arm_Dumbbell_Bench_Press Close-Grip_Dumbbell_Press Straight-Arm_Dumbbell_Pullover Bent_Over_Two-Dumbbell_Row Dumbbell_Incline_Row Front_Dumbbell_Raise Dumbbell_Shrug Concentration_Curls Incline_Dumbbell_Curl Zottman_Curl Tricep_Dumbbell_Kickback Lying_Dumbbell_Tricep_Extension Dumbbell_Step_Ups Dumbbell_Lunges Dumbbell_Seated_One-Leg_Calf_Raise Dumbbell_Side_Bend External_Rotation Dumbbell_Lying_Pronation Dumbbell_Lying_Supination Split_Squat_with_Dumbbells Dumbbell_Squat
        Barbell_Squat Front_Barbell_Squat Barbell_Squat_To_A_Bench Barbell_Hip_Thrust Bent_Over_Barbell_Row Standing_Military_Press Barbell_Incline_Bench_Press_-_Medium_Grip Close-Grip_Barbell_Bench_Press Decline_Barbell_Bench_Press Romanian_Deadlift Sumo_Deadlift Barbell_Lunge Barbell_Step_Ups Barbell_Shrug Standing_Overhead_Barbell_Triceps_Extension Reverse_Barbell_Curl Good_Morning Barbell_Seated_Calf_Raise EZ-Bar_Curl Lying_Triceps_Press
        Back_Flyes_-_With_Bands Band_Good_Morning Band_Hip_Adductions Band_Skull_Crusher Calf_Raises_-_With_Bands External_Rotation_with_Band Hip_Extension_with_Bands Hip_Flexion_with_Band Internal_Rotation_with_Band Lateral_Raise_-_With_Bands Monster_Walk Seated_Band_Hamstring_Curl Shoulder_Press_-_With_Bands Squats_-_With_Bands Cross_Over_-_With_Bands
        Front_Squats_With_Two_Kettlebells One-Arm_Kettlebell_Row Two-Arm_Kettlebell_Military_Press One-Arm_Kettlebell_Floor_Press Kettlebell_One-Legged_Deadlift One-Arm_Kettlebell_Swings Kettlebell_Halo Kettlebell_Turkish_Get-Up_Lunge_style Kettlebell_Windmill Kettlebell_Thruster Kettlebell_Sumo_High_Pull Kettlebell_Overhead_Triceps_Extension
        Ab_Roller Air_Bike Alternate_Heel_Touchers Bodyweight_Walking_Lunge Bent-Knee_Hip_Raise Crunches Reverse_Crunch Russian_Twist Flutter_Kicks Glute_Kickback Seated_Leg_Tucks Push_Up_to_Side_Plank Step-up_with_Knee_Raise Side_Leg_Raises
        Chin-Up Pullups Hanging_Leg_Raise Scapular_Pull-Up
        Ball_Leg_Curl Exercise_Ball_Crunch Exercise_Ball_Pull-In Physioball_Hip_Bridge Medicine_Ball_Chest_Pass Overhead_Slam
        Burpees Mountain_Climbers Rope_Jumping Elliptical_Trainer Rowing_Stationary Running_Treadmill Walking_Treadmill Recumbent_Bike Shadow_Boxing
        Butt_Kicks High_Knees Jumping_Jacks Inchworm Standing_Hip_Circles Ankle_Circles Wrist_Circles
        90_90_Hamstring Adductor_Groin Calf_Stretch_Hands_Against_Wall Cat_Stretch Childs_Pose Chest_And_Front_Of_Shoulder_Stretch Hamstring_Stretch Kneeling_Hip_Flexor Lying_Glute On_Your_Side_Quad_Stretch Shoulder_Stretch Side_Neck_Stretch Triceps_Stretch Upper_Back_Stretch Worlds_Greatest_Stretch Kneeling_Forearm_Stretch Standing_Biceps_Stretch Standing_Lateral_Stretch One_Knee_To_Chest
    """.trimIndent().split(Regex("\\s+")).toSet()

    val size: Int get() = guidedIds.size + referenceIds.size

    private val warmupIds = setOf(
        "Butt_Kicks", "High_Knees", "Jumping_Jacks", "Inchworm", "Standing_Hip_Circles", "Ankle_Circles", "Wrist_Circles",
    )

    fun section(id: String, category: String? = null): LibrarySection {
        movementById(id)?.let {
            return when (it.role) {
                MovementRole.WARM_UP -> LibrarySection.WARM_UPS
                MovementRole.COOL_DOWN -> LibrarySection.STRETCHES
                MovementRole.MAIN -> LibrarySection.EXERCISES
            }
        }
        return when {
            id in warmupIds -> LibrarySection.WARM_UPS
            id == "Side_Leg_Raises" -> LibrarySection.EXERCISES
            category == "stretching" -> LibrarySection.STRETCHES
            else -> LibrarySection.EXERCISES
        }
    }

    /** Optional variations live inside the main entry rather than as repeated rows. */
    val variations: Map<String, List<String>> = mapOf(
        "incline-push" to listOf("Incline_Push-Up_Close-Grip", "Incline_Push-Up_Wide"),
        "pushup" to listOf("Push-Ups_-_Close_Triceps_Position", "Push-Up_Wide", "Decline_Push-Up"),
        "dumbbell-bench" to listOf("Dumbbell_Bench_Press_with_Neutral_Grip"),
        "dumbbell-curl" to listOf("Seated_Dumbbell_Curl"),
        "hammer-curl" to listOf("Incline_Hammer_Curls"),
        "barbell-curl" to listOf("Close-Grip_Standing_Barbell_Curl"),
        "dumbbell-lateral-raise" to listOf("Seated_Side_Lateral_Raise", "One-Arm_Side_Laterals"),
        "standing-press" to listOf("Standing_Palms-In_Dumbbell_Press"),
        "Incline_Dumbbell_Press" to listOf("Hammer_Grip_Incline_DB_Bench_Press"),
        "Bent_Over_Two-Dumbbell_Row" to listOf("Bent_Over_Two-Dumbbell_Row_With_Palms_In"),
        "Barbell_Squat" to listOf("Narrow_Stance_Squats", "Wide_Stance_Barbell_Squat"),
        "Bent_Over_Barbell_Row" to listOf("Reverse_Grip_Bent-Over_Rows"),
        "dumbbell-reverse-fly" to listOf("Seated_Bent-Over_Rear_Delt_Raise"),
        "Crunches" to listOf("Crunch_-_Hands_Overhead", "Cross-Body_Crunch"),
    )
}
