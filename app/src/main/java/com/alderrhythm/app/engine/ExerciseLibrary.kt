package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

internal enum class Gear { NONE, DUMBBELL, KETTLEBELL, BARBELL, BAND, MACHINE }

internal enum class MovementRole { WARM_UP, MAIN, COOL_DOWN }

internal data class Movement(
    val exercise: Exercise,
    val joints: Set<Joint>,
    val gear: Gear = Gear.NONE,
    val pieces: Int = 1,
    val machine: Machine? = null,
    val requiresBench: Boolean = false,
    val role: MovementRole = MovementRole.MAIN,
    val beginnerFriendly: Boolean = false,
)

private fun movement(
    id: String, name: String, focus: Focus, directions: String, vararg joints: Joint,
    gear: Gear = Gear.NONE, pieces: Int = 1, machine: Machine? = null,
    timed: Boolean = false, bench: Boolean = false,
    role: MovementRole = MovementRole.MAIN,
    beginnerFriendly: Boolean = false,
) = Movement(
    Exercise(id, name, focus, directions, if (timed) TargetUnit.SECONDS else TargetUnit.REPS),
    joints.toSet(), gear, pieces, machine, bench, role, beginnerFriendly,
)

private val lower = arrayOf(Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT)
private val upper = arrayOf(Joint.NECK, Joint.SHOULDER, Joint.ELBOW, Joint.WRIST)

internal val movements = listOf(
    // Warm-up movements (timed, gentle joint preparation)
    movement("warmup-march", "Gentle warm-up march", Focus.MOBILITY,
        "March easily in place with relaxed arm swings. Breathe naturally and keep the pace gentle to warm up your joints and circulation.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, Joint.SHOULDER,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("warmup-rolls", "Seated shoulder rolls", Focus.MOBILITY,
        "Sit upright on a firm chair. Slowly circle your shoulders up, back, and down with a relaxed neck and easy breath.",
        Joint.NECK, Joint.SHOULDER,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),

    // Main movements (existing 23 kept in exact relative priority order)
    movement("leg-press", "Seated leg press", Focus.LOWER_BODY,
        "Keep your back against the pad and use a range that keeps your pelvis still. Exhale as you press. Learn the machine setup before starting.", *lower, gear = Gear.MACHINE, machine = Machine.LEG_PRESS),
    movement("goblet-stand", "Kettlebell chair stand", Focus.LOWER_BODY,
        "Hold the bell near your chest. Sit gently to a firm chair and rise as you breathe out. Keep the bell close and your back long.", *lower, *upper, gear = Gear.KETTLEBELL),
    movement("dumbbell-stand", "Dumbbell chair stand", Focus.LOWER_BODY,
        "Hold one weight at each side. Sit gently to a firm chair, then exhale and stand. Move slowly enough to stay steady.", *lower, *upper, gear = Gear.DUMBBELL, pieces = 2),
    movement("chair-stand", "Chair stand", Focus.LOWER_BODY,
        "Start on a firm chair that cannot slide. Stand as you exhale, then lower with control. Use a higher seat or light hand support if helpful.", *lower, beginnerFriendly = true),
    movement("glute-bridge", "Floor glute bridge", Focus.LOWER_BODY,
        "Lie on your back on a mat with knees bent and feet planted hip-width apart. Exhale and gently lift your hips into a comfortable line, then lower slowly.",
        Joint.BACK, Joint.HIP, Joint.KNEE, beginnerFriendly = true),
    movement("seated-knee", "Seated knee extension", Focus.LOWER_BODY,
        "Sit upright, slowly straighten one knee through a comfortable range, then lower. Repeat on the other side. The target is per side.", Joint.KNEE, beginnerFriendly = true),
    movement("seated-heel", "Seated heel raise", Focus.LOWER_BODY,
        "Sit with your feet flat. Lift both heels and lower slowly without shifting your weight forward.", Joint.ANKLE, Joint.FOOT, beginnerFriendly = true),
    movement("machine-press", "Machine chest press", Focus.PUSH,
        "Adjust the seat so the handles are near mid-chest. Keep your back against the pad and exhale as you press. Learn the machine setup before starting.", *upper, gear = Gear.MACHINE, machine = Machine.CHEST_PRESS),
    movement("dumbbell-bench", "Dumbbell bench press", Focus.PUSH,
        "Lie on a sturdy bench with feet supported. Press the weights up while breathing out, then lower slowly with elbows slightly in.", *upper, Joint.BACK, gear = Gear.DUMBBELL, pieces = 2, bench = true),
    movement("dumbbell-floor", "Dumbbell floor press", Focus.PUSH,
        "Lie with knees bent. Use one arm at a time and exhale as you press. Lower until your upper arm rests gently on the floor. The target is per side.", *upper, Joint.BACK, gear = Gear.DUMBBELL),
    movement("wall-press", "Wall push-up", Focus.PUSH,
        "Place hands on the wall at chest height. Bend your elbows with your body in a line, then gently push away as you exhale.", *upper, beginnerFriendly = true),
    movement("incline-push", "Counter push-up", Focus.PUSH,
        "Place hands on a sturdy counter edge at waist height. Keep your body in a long line, lower your chest gently, and exhale as you press away.", *upper, beginnerFriendly = true),
    movement("machine-row", "Machine seated row", Focus.PULL,
        "Sit tall with a supported, still trunk. Exhale as you draw your elbows back, then return slowly. Learn the machine setup before starting.", *upper, Joint.BACK, gear = Gear.MACHINE, machine = Machine.SEATED_ROW),
    movement("band-pull", "Band pull-apart", Focus.PULL,
        "Hold an undamaged band in both hands below shoulder height. Gently separate your hands as you exhale, then release the tension slowly.", *upper, gear = Gear.BAND, beginnerFriendly = true),
    movement("band-row", "Seated band row", Focus.PULL,
        "Sit tall with an undamaged band looped securely around your feet. Exhale and draw your elbows back along your ribs, then return with control.", *upper, Joint.BACK, gear = Gear.BAND, beginnerFriendly = true),
    movement("dumbbell-row", "Bench-supported dumbbell row", Focus.PULL,
        "Support your free hand on a sturdy bench. Keep your trunk still and draw your elbow toward your side as you exhale. The target is per side.", *upper, Joint.BACK, gear = Gear.DUMBBELL, bench = true),
    movement("barbell-curl", "Standing barbell curl", Focus.PULL,
        "Use only if you already know how to handle the bar. Stand tall and curl without swinging as you breathe out. Lower smoothly.", *upper, Joint.BACK, gear = Gear.BARBELL),
    movement("scapular-set", "Seated shoulder-blade squeeze", Focus.PULL,
        "Sit upright with hands resting. Let your shoulder blades move gently back, then relax. Keep your neck relaxed.", Joint.NECK, Joint.SHOULDER, beginnerFriendly = true),
    movement("tandem", "Supported staggered stance", Focus.BALANCE,
        "Stand next to a fixed counter with one foot slightly in front of the other. Keep your eyes open and a hand on the counter as needed. The target is per side.", *lower, timed = true, beginnerFriendly = true),
    movement("seated-balance", "Seated weight shift", Focus.BALANCE,
        "Sit on a firm chair with feet supported. Move a small amount to each side while keeping your trunk upright. Return to center each time.", Joint.BACK, Joint.HIP, timed = true, beginnerFriendly = true),
    movement("ankle-mobility", "Seated ankle pumps", Focus.MOBILITY,
        "From a supported chair, gently point and flex each foot while keeping your breath easy. The target is per side.", Joint.ANKLE, Joint.FOOT, beginnerFriendly = true),
    movement("hand-mobility", "Seated hand openings", Focus.MOBILITY,
        "Rest your forearms on your lap. Slowly open and close the fingers without gripping hard.", Joint.WRIST, beginnerFriendly = true),
    movement("breath", "Easy seated breathing", Focus.MOBILITY,
        "Sit comfortably with support. Let your shoulders soften and breathe at your natural pace.", timed = true, beginnerFriendly = true),
    movement("bike", "Easy stationary cycling", Focus.CARDIO,
        "Adjust the seat, begin gently, and keep a steady pace at which you can speak comfortably. Ease down before stepping off.", *lower, gear = Gear.MACHINE, machine = Machine.STATIONARY_BIKE, timed = true, beginnerFriendly = true),
    movement("walk", "Easy walking", Focus.CARDIO,
        "Walk along a clear, level space at home at a pace that lets you speak comfortably. Turn gently and slow down toward the end.", *lower, timed = true, beginnerFriendly = true),
    movement("seated-march", "Easy seated marching", Focus.CARDIO,
        "Sit on a firm chair. Take small alternating steps at a steady pace that lets you speak comfortably.", Joint.BACK, Joint.HIP, Joint.KNEE, timed = true, beginnerFriendly = true),

    // Cool-down stretch (timed, restorative)
    movement("cooldown-stretch", "Gentle calf & chest stretch", Focus.MOBILITY,
        "Stand lightly supported near a wall or chair. Step one foot back to feel a gentle calf stretch while opening your chest. Switch sides halfway.",
        Joint.SHOULDER, Joint.ANKLE, Joint.FOOT,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
)

internal fun movementById(id: String): Movement? = movements.firstOrNull { it.exercise.id == id }

internal fun sessionPhase(exercise: Exercise): SessionPhase = when (exercise.id) {
    "warmup-march", "warmup-rolls" -> SessionPhase.WARM_UP
    "breath", "cooldown-stretch" -> SessionPhase.COOL_DOWN
    else -> when (exercise.focus) {
        Focus.LOWER_BODY, Focus.PUSH, Focus.PULL -> SessionPhase.STRENGTH
        Focus.CARDIO -> SessionPhase.CARDIO
        Focus.BALANCE -> SessionPhase.BALANCE
        Focus.MOBILITY -> SessionPhase.MOBILITY
    }
}

/** Gradual weekly moderate-activity target aligned toward NHS 150 min/week guidance, not a mandatory starting rule. */
internal fun gradualWeeklyMinutesGoal(experience: Experience): Int = when (experience) {
    Experience.NEW -> 60
    Experience.RETURNING -> 100
    Experience.REGULAR -> 150
}
