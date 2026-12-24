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
    /** 0 easy .. 3 advanced; a movement is offered once the user's level reaches its rank. */
    val rank: Int = 0,
    /** True for movements added with the harder programme; the original gentle plan never draws on them. */
    val added: Boolean = false,
    val impact: Boolean = false,
    val spinalBending: Boolean = false,
)

internal data class GuidedQuickWorkout(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val minutes: Int,
    val exerciseIds: List<String> = emptyList(),
    val slots: List<List<String>> = emptyList(),
    /** One easy set of each exercise. */
    val gentle: Boolean = false,
) {
    /** Where extra exercises come from when equipment or joints rule some of the listed ones out. */
    fun fillOrder(): List<Focus> {
        val first = when (category) {
            "Chest" -> listOf(Focus.PUSH, Focus.CORE)
            "Back" -> listOf(Focus.PULL, Focus.CORE)
            "Legs" -> listOf(Focus.LOWER_BODY, Focus.BALANCE)
            "Arms", "Shoulders" -> listOf(Focus.PUSH, Focus.PULL)
            "Core", "Mobility & Calm" -> listOf(Focus.CORE, Focus.BALANCE)
            "Cardio" -> listOf(Focus.CARDIO, Focus.MOBILITY, Focus.BALANCE)
            else -> emptyList()
        }
        val rest = listOf(Focus.CORE, Focus.LOWER_BODY, Focus.PULL, Focus.PUSH, Focus.BALANCE, Focus.MOBILITY, Focus.CARDIO)
        return (first + rest).distinct()
    }
}

private fun movement(
    id: String, name: String, focus: Focus, directions: String, vararg joints: Joint,
    gear: Gear = Gear.NONE, pieces: Int = 1, machine: Machine? = null,
    timed: Boolean = false, bench: Boolean = false,
    role: MovementRole = MovementRole.MAIN,
    beginnerFriendly: Boolean = false,
    rank: Int = 0, added: Boolean = false, impact: Boolean = false, spinalBending: Boolean = false,
) = Movement(
    Exercise(id, name, focus, directions, if (timed) TargetUnit.SECONDS else TargetUnit.REPS),
    joints.toSet(), gear, pieces, machine, bench, role, beginnerFriendly, rank, added, impact, spinalBending,
)

private val lower = arrayOf(Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT)
private val upper = arrayOf(Joint.NECK, Joint.SHOULDER, Joint.ELBOW, Joint.WRIST)

private val baseMovements = listOf(
    // Warm-up movements (timed, gentle joint preparation)
    movement("warmup-march", "Gentle warm-up march", Focus.MOBILITY,
        "March easily in place with relaxed arm swings. Breathe naturally and keep the pace gentle to warm up your joints and circulation.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, Joint.SHOULDER,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),

    // Main movements
    movement("goblet-stand", "Kettlebell chair stand", Focus.LOWER_BODY,
        "Hold the bell near your chest. Sit gently to a firm chair and rise as you breathe out. Keep the bell close and your back long.", *lower, *upper, gear = Gear.KETTLEBELL),
    movement("dumbbell-stand", "Dumbbell chair stand", Focus.LOWER_BODY,
        "Hold one weight at each side. Sit gently to a firm chair, then exhale and stand. Move slowly enough to stay steady.", *lower, *upper, gear = Gear.DUMBBELL, pieces = 2),
    movement("chair-stand", "Chair stand", Focus.LOWER_BODY,
        "Start on a firm chair that cannot slide. Stand as you exhale, then lower with control. Use a higher seat or light hand support if helpful.", *lower, beginnerFriendly = true),
    movement("glute-bridge", "Floor glute bridge", Focus.MOBILITY,
        "Lie on your back on a mat with knees bent and feet planted hip-width apart. Exhale and gently lift your hips into a comfortable line, then lower slowly.",
        Joint.BACK, Joint.HIP, Joint.KNEE, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("dumbbell-bench", "Dumbbell bench press", Focus.PUSH,
        "Lie on a sturdy bench with feet supported. Press the weights up while breathing out, then lower slowly with elbows slightly in.", *upper, Joint.BACK, gear = Gear.DUMBBELL, pieces = 2, bench = true),
    movement("dumbbell-floor", "Dumbbell floor press", Focus.PUSH,
        "Lie with knees bent. Use one arm at a time and exhale as you press. Lower until your upper arm rests gently on the floor. The target is per side.", *upper, Joint.BACK, gear = Gear.DUMBBELL),
    movement("wall-press", "Wall push-up", Focus.PUSH,
        "Place hands on the wall at chest height. Bend your elbows with your body in a line, then gently push away as you exhale.", *upper, beginnerFriendly = true),
    movement("incline-push", "Counter push-up", Focus.PUSH,
        "Place hands on a sturdy counter edge at waist height. Keep your body in a long line, lower your chest gently, and exhale as you press away.", *upper, beginnerFriendly = true),
    movement("band-pull", "Band pull-apart", Focus.PULL,
        "Hold an undamaged band in both hands below shoulder height. Gently separate your hands as you exhale, then release the tension slowly.", *upper, gear = Gear.BAND, beginnerFriendly = true),
    movement("band-row", "Seated band row", Focus.PULL,
        "Sit tall with an undamaged band looped securely around your feet. Exhale and draw your elbows back along your ribs, then return with control.", *upper, Joint.BACK, gear = Gear.BAND, beginnerFriendly = true),
    movement("dumbbell-row", "Bench-supported dumbbell row", Focus.PULL,
        "Support your free hand on a sturdy bench. Keep your trunk still and draw your elbow toward your side as you exhale. The target is per side.", *upper, Joint.BACK, gear = Gear.DUMBBELL, bench = true),
    movement("barbell-curl", "Standing barbell curl", Focus.PULL,
        "Use only if you already know how to handle the bar. Stand tall and curl without swinging as you breathe out. Lower smoothly.", *upper, Joint.BACK, gear = Gear.BARBELL),
    movement("tandem", "Supported staggered stance", Focus.BALANCE,
        "Stand next to a fixed counter with one foot slightly in front of the other. Keep your eyes open and a hand on the counter as needed. The target is per side.", *lower, timed = true, beginnerFriendly = true),
    movement("bike", "Easy stationary cycling", Focus.CARDIO,
        "Adjust the seat, begin gently, and keep a steady pace at which you can speak comfortably. Ease down before stepping off.", *lower, gear = Gear.MACHINE, machine = Machine.STATIONARY_BIKE, timed = true, beginnerFriendly = true),
    movement("walk", "Easy walking", Focus.CARDIO,
        "Walk along a clear, level space at home at a pace that lets you speak comfortably. Turn gently and slow down toward the end.", *lower, timed = true, beginnerFriendly = true),

    // Cool-down stretch (timed, restorative)
    movement("cooldown-stretch", "Gentle calf & chest stretch", Focus.MOBILITY,
        "Stand lightly supported near a wall or chair. Step one foot back to feel a gentle calf stretch while opening your chest. Switch sides halfway.",
        Joint.SHOULDER, Joint.ANKLE, Joint.FOOT,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),

    // 6 additional home movements appended after existing 29 (preserves legacy selection order and painful-joint invariants)
    movement("reverse-lunge", "Supported reverse lunge", Focus.LOWER_BODY,
        "Hold a sturdy counter lightly. Step one foot back, lower gently within comfort, then exhale and return tall. The target is per side.",
        *lower, beginnerFriendly = true),
    movement("dumbbell-rdl", "Dumbbell hip hinge", Focus.LOWER_BODY,
        "Stand tall with weights at your thighs. Push your hips back with a long spine, then exhale and stand tall.",
        *lower, *upper, gear = Gear.DUMBBELL, pieces = 2),
    movement("overhead-press", "Seated dumbbell shoulder press", Focus.PUSH,
        "Sit tall on a firm chair with one dumbbell at shoulder height. Exhale to press gently overhead, then lower with control. The target is per side.",
        *upper, gear = Gear.DUMBBELL),
    movement("band-press", "Standing band chest press", Focus.PUSH,
        "Anchor an undamaged band behind your upper back. Stand staggered, exhale to press straight forward, and return slowly.",
        *upper, gear = Gear.BAND, beginnerFriendly = true),
    movement("one-arm-standing-row", "Chair-supported dumbbell row", Focus.PULL,
        "Place one hand on a firm chair seat with a neutral back. Exhale and pull your elbow toward your ribs, then lower slowly. The target is per side.",
        *upper, Joint.BACK, gear = Gear.DUMBBELL),
    movement("single-leg-reach", "Supported single-leg balance", Focus.BALANCE,
        "Stand beside a counter with fingertips resting lightly. Lift one foot slightly off the floor while keeping hips level. Switch sides halfway.",
        *lower, timed = true, beginnerFriendly = true),
)

private val progressiveMovements = listOf(
    // Lower body
    movement("bodyweight-squat", "Bodyweight squat", Focus.LOWER_BODY,
        "Feet shoulder-width apart. Sit your hips back and down until your thighs are about level, keeping your chest tall and heels down. Exhale as you stand.",
        *lower, rank = 1, added = true),
    movement("dumbbell-goblet-squat", "Dumbbell goblet squat", Focus.LOWER_BODY,
        "Hold one dumbbell upright against your chest. Squat down between your hips with your chest tall, then drive through your heels to stand.",
        *lower, *upper, gear = Gear.DUMBBELL, rank = 1, added = true),
    movement("kettlebell-goblet-squat", "Kettlebell goblet squat", Focus.LOWER_BODY,
        "Hold the kettlebell by the horns against your chest. Squat deep while keeping your elbows inside your knees, then stand tall.",
        *lower, *upper, gear = Gear.KETTLEBELL, rank = 2, added = true),
    movement("split-squat", "Split squat", Focus.LOWER_BODY,
        "Take a long stride and keep your feet planted. Lower your back knee toward the floor, then press through your front heel to rise. Do all reps on one side, then switch.",
        *lower, rank = 2, added = true),
    movement("single-leg-bridge", "Single-leg glute bridge", Focus.LOWER_BODY,
        "Lie on your back with one foot planted and the other leg extended. Drive your hips up with your glute, hold for a beat, then lower slowly. The target is per side.",
        Joint.BACK, Joint.HIP, Joint.KNEE, rank = 2, added = true),
    movement("hip-thrust", "Dumbbell glute bridge", Focus.LOWER_BODY,
        "Lie on a mat with a dumbbell across your hips and feet planted. Press through your heels to lift your hips to a straight line, then lower slowly.",
        Joint.BACK, Joint.HIP, Joint.KNEE, gear = Gear.DUMBBELL, rank = 2, added = true),
    movement("barbell-deadlift", "Barbell deadlift", Focus.LOWER_BODY,
        "Bar over mid-foot, hips back, flat back. Brace, push the floor away and stand tall, then lower the bar with control. Use only with good technique.",
        *lower, gear = Gear.BARBELL, rank = 3, added = true, spinalBending = true),

    // Push
    movement("pushup", "Push-up", Focus.PUSH,
        "Hands under your shoulders, body in one straight line from head to heels. Lower your chest to just above the floor, then press away as you exhale. Drop to your knees if you need to.",
        *upper, rank = 2, added = true),
    movement("standing-press", "Standing dumbbell shoulder press", Focus.PUSH,
        "Stand tall with a dumbbell in each hand at shoulder height and your ribs down. Press overhead as you exhale, then lower with control.",
        *upper, Joint.BACK, gear = Gear.DUMBBELL, pieces = 2, rank = 2, added = true),
    movement("barbell-bench", "Barbell bench press", Focus.PUSH,
        "Lie on a bench with feet planted and shoulder blades pinched. Lower the bar to mid-chest, then press it up as you exhale. Use a spotter or safety arms.",
        *upper, Joint.BACK, gear = Gear.BARBELL, bench = true, rank = 3, added = true),

    // Pull
    movement("dumbbell-curl", "Dumbbell biceps curl", Focus.PULL,
        "Stand tall with a dumbbell in each hand, elbows pinned to your sides. Curl up without swinging, squeeze, then lower for three seconds.",
        Joint.ELBOW, Joint.WRIST, gear = Gear.DUMBBELL, pieces = 2, rank = 1, added = true),

    movement("superman", "Prone superman raise", Focus.PULL,
        "Lie face down with arms reaching forward. Lift your arms, chest and legs a few centimetres by squeezing your back and glutes. Hold for a breath, then lower slowly.",
        Joint.BACK, Joint.SHOULDER, rank = 1, added = true, spinalBending = true),

    // Core
    movement("plank", "Forearm plank", Focus.CORE,
        "Forearms on the floor, elbows under shoulders, body in one straight line. Squeeze your glutes and brace your abs. Breathe steadily and stop before your hips sag.",
        Joint.SHOULDER, Joint.BACK, timed = true, rank = 1, added = true),
    movement("bird-dog", "Bird dog", Focus.CORE,
        "On hands and knees, reach one arm forward and the opposite leg back until they are level with your back. Pause, return slowly, then switch sides.",
        Joint.SHOULDER, Joint.WRIST, Joint.KNEE, rank = 1, added = true),
)

private val activeDrills = listOf(
    movement("arm-circles", "Standing arm circles", Focus.MOBILITY,
        "Stand tall with soft knees. Reach your arms out and make small, slow circles. Switch direction halfway.",
        Joint.NECK, Joint.SHOULDER, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("standing-calf-raise", "Standing calf raise", Focus.LOWER_BODY,
        "Hold a sturdy counter lightly. Lift both heels together, pause, then lower slowly.",
        Joint.ANKLE, Joint.FOOT, beginnerFriendly = true),
    movement("prone-w", "Prone W raise", Focus.PULL,
        "Lie face down with your forehead supported and arms bent into a W. Keep your ribs down and lift your elbows and hands slightly, then lower slowly.",
        Joint.BACK, Joint.NECK, Joint.SHOULDER, Joint.ELBOW, beginnerFriendly = true),
    movement("standing-ankle-rock", "Standing ankle rocks", Focus.MOBILITY,
        "Hold a sturdy counter lightly with your heels down. Bend your knees a little to rock forward over your toes, then straighten gently.",
        Joint.KNEE, Joint.ANKLE, Joint.FOOT, Joint.SHOULDER, beginnerFriendly = true),
)

private val targetedMovements = listOf(
    movement("bulgarian-split-squat", "Dumbbell Bulgarian split squat", Focus.LOWER_BODY,
        "Use a low, stable bench for the rear foot. Keep most of your weight on the front foot. Lower with control and exhale as you rise. Repeat on both sides.",
        *lower, *upper, gear = Gear.DUMBBELL, pieces = 2, bench = true, rank = 3, added = true),
    movement("dumbbell-lateral-raise", "Dumbbell lateral raise", Focus.PUSH,
        "Stand with a dumbbell in each hand, elbows soft. Raise your arms out to shoulder height without shrugging, then lower slowly.",
        *upper, gear = Gear.DUMBBELL, pieces = 2, rank = 1, added = true),
    movement("dumbbell-triceps-extension", "Overhead dumbbell triceps extension", Focus.PUSH,
        "Hold one dumbbell securely with both hands overhead. Keep upper arms steady as you lower behind your head, then straighten the elbows.",
        *upper, Joint.BACK, gear = Gear.DUMBBELL, rank = 2, added = true),
    movement("dumbbell-reverse-fly", "Dumbbell reverse fly", Focus.PULL,
        "Hinge at the hips with a long spine and soft knees. With elbows slightly bent, raise the weights out to the sides and lower slowly.",
        *upper, Joint.BACK, Joint.HIP, gear = Gear.DUMBBELL, pieces = 2, rank = 2, added = true, spinalBending = true),
    movement("hammer-curl", "Dumbbell hammer curl", Focus.PULL,
        "Hold the dumbbells with palms facing each other. Curl without moving the upper arms and lower the weights under control.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST, gear = Gear.DUMBBELL, pieces = 2, rank = 1, added = true),
    movement("side-plank", "Side plank", Focus.CORE,
        "Lie on your side with your elbow under your shoulder. Lift your hips without rotating. Breathe steadily and switch sides halfway.",
        Joint.SHOULDER, Joint.ELBOW, Joint.BACK, Joint.HIP, timed = true, rank = 2, added = true),
    movement("dead-bug", "Dead bug", Focus.CORE,
        "Lie on your back with arms up and knees bent. Slowly lower one arm and the opposite heel. Keep your ribs down and alternate sides.",
        Joint.SHOULDER, Joint.BACK, Joint.HIP, Joint.KNEE, beginnerFriendly = true),
)

/** Added so that every exercise has at least three alternatives, whatever equipment the user owns. */
private val alternativeMovements = listOf(
    // Push
    movement("knee-pushup", "Knee push-up", Focus.PUSH,
        "Kneel with your hands under your shoulders and your body straight from head to knees. Lower your chest toward the floor, then press away as you exhale.",
        *upper, Joint.KNEE),
    movement("close-wall-press", "Close-grip wall push-up", Focus.PUSH,
        "Place your hands on the wall close together at chest height. Keep your elbows near your ribs as you bend them, then press away as you exhale.",
        *upper, beginnerFriendly = true),
    movement("wall-shoulder-tap", "Wall shoulder taps", Focus.PUSH,
        "Lean on a wall with straight arms and your feet back. Lift one hand to tap the opposite shoulder without twisting, then switch sides.",
        *upper, beginnerFriendly = true),
    // Pull
    movement("prone-y", "Prone Y raise", Focus.PULL,
        "Lie face down with your arms overhead in a Y and thumbs up. Lift your arms slightly without shrugging, then lower slowly.",
        Joint.BACK, Joint.NECK, Joint.SHOULDER, beginnerFriendly = true),
    movement("prone-t", "Prone T raise", Focus.PULL,
        "Lie face down with your arms straight out to the sides. Squeeze your shoulder blades together to lift your arms slightly, then lower slowly.",
        Joint.BACK, Joint.NECK, Joint.SHOULDER, beginnerFriendly = true),
    movement("wall-angel", "Wall angels", Focus.PULL,
        "Stand with your back against a wall and your arms bent at shoulder height. Slide your arms up the wall as far as is comfortable, then slide them down.",
        Joint.SHOULDER, Joint.ELBOW, beginnerFriendly = true),
    movement("shoulder-blade-squeeze", "Shoulder blade squeeze", Focus.PULL,
        "Sit or stand tall with relaxed arms. Draw your shoulder blades back and down, hold for a breath, then let go slowly.",
        Joint.SHOULDER, beginnerFriendly = true),
    // Lower body
    movement("wall-sit", "Wall sit", Focus.LOWER_BODY,
        "Lean your back on a wall and slide down until your knees are comfortably bent. Hold for two breaths, then slide up. That is one rep.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, beginnerFriendly = true),
    movement("clamshell", "Clamshell", Focus.LOWER_BODY,
        "Lie on your side with your knees bent and feet together. Lift your top knee without rolling your hips back, then lower slowly. The target is per side.",
        Joint.HIP, beginnerFriendly = true),
    // Core
    movement("toe-taps", "Lying toe taps", Focus.CORE,
        "Lie on your back with your knees over your hips. Slowly lower one foot to tap the floor, bring it back, then switch sides. Keep your lower back still.",
        Joint.BACK, Joint.HIP, Joint.KNEE, beginnerFriendly = true),
    movement("heel-slide", "Lying heel slides", Focus.CORE,
        "Lie on your back with your knees bent. Brace gently and slide one heel along the floor until your leg is long, then draw it back and switch sides.",
        Joint.BACK, Joint.HIP, Joint.KNEE, beginnerFriendly = true),
    movement("knee-plank", "Knee plank", Focus.CORE,
        "Rest on your forearms and knees with your elbows under your shoulders. Keep a straight line from head to knees and breathe steadily.",
        Joint.SHOULDER, Joint.BACK, Joint.KNEE, timed = true, beginnerFriendly = true),
    movement("knee-side-plank", "Knee side plank", Focus.CORE,
        "Lie on your side with your knees bent and your elbow under your shoulder. Lift your hips into a straight line and breathe. Switch sides halfway.",
        Joint.SHOULDER, Joint.ELBOW, Joint.BACK, Joint.HIP, timed = true, beginnerFriendly = true),
    // Balance
    movement("heel-toe-walk", "Heel-to-toe walk", Focus.BALANCE,
        "Walk slowly beside a counter, placing the heel of one foot right in front of the toes of the other. Look ahead and touch the counter as needed.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, timed = true, beginnerFriendly = true),
    movement("standing-back-leg", "Standing back leg raise", Focus.BALANCE,
        "Hold a sturdy counter or chair lightly. Lift one straight leg behind you while you stay tall, then lower slowly. Switch sides halfway.",
        Joint.BACK, Joint.HIP, Joint.ANKLE, Joint.FOOT, timed = true, beginnerFriendly = true),
    movement("standing-knee-lift", "Slow standing knee lift", Focus.BALANCE,
        "Stand tall beside a counter. Lift one knee to a comfortable height, pause for a breath, then lower it and switch sides.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, timed = true, beginnerFriendly = true),
    // Cardio
    movement("step-touch", "Side step touch", Focus.CARDIO,
        "Step to one side and bring your feet together, then step back the other way. Keep an easy rhythm at which you can still talk.",
        *lower, timed = true, beginnerFriendly = true),
    movement("low-impact-jack", "Low-impact jacks", Focus.CARDIO,
        "Step one foot out to the side as you raise your arms, step back in, then switch sides. There is no jumping.",
        *lower, Joint.SHOULDER, timed = true, beginnerFriendly = true),
    // Mobility
    movement("open-book", "Open book rotation", Focus.MOBILITY,
        "Lie on your side with your knees bent and arms together in front of you. Open your top arm toward the floor behind you, breathe out, then return. The target is per side.",
        Joint.SHOULDER, Joint.BACK, beginnerFriendly = true),
    movement("leg-swing", "Standing leg swings", Focus.MOBILITY,
        "Hold a sturdy counter lightly. Swing one leg gently forward and back while you stay tall. The target is per side.",
        Joint.HIP, Joint.ANKLE, Joint.FOOT, beginnerFriendly = true),
    movement("toe-raise", "Standing toe raises", Focus.MOBILITY,
        "Hold a sturdy counter lightly. Keep your heels down as you lift your toes, pause, then lower them slowly.",
        Joint.ANKLE, Joint.FOOT, beginnerFriendly = true),
    // Warm-up
    movement("heel-dig", "Alternating heel digs", Focus.MOBILITY,
        "Stand tall and tap one heel on the floor in front of you, then switch sides. Keep a light, steady rhythm.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("shoulder-roll", "Standing shoulder rolls", Focus.MOBILITY,
        "Stand tall with relaxed arms. Roll your shoulders up, back and down in slow circles. Change direction halfway.",
        Joint.SHOULDER, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("pelvic-tilt", "Standing pelvic tilt", Focus.MOBILITY,
        "Stand with your back on a wall and your knees soft. Gently flatten your lower back toward the wall, then let it go.",
        Joint.BACK, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("neck-turn", "Gentle neck turns", Focus.MOBILITY,
        "Sit or stand tall. Slowly turn your head to look over one shoulder, come back to the middle, then turn the other way.",
        Joint.NECK, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
)

internal val movements: List<Movement> =
    baseMovements + progressiveMovements + activeDrills + targetedMovements + alternativeMovements

/** Extra curated cool-down stretches reused from the 200-movement catalog so longer sessions get 2 cool-downs. */
internal val extraCoolDownMovements: List<Movement> = listOf(
    movement("Childs_Pose", "Child's Pose", Focus.MOBILITY,
        "Kneel with toes together and hips back toward your heels. Reach arms forward gently and take slow breaths to release your back and shoulders.",
        Joint.KNEE, Joint.HIP, Joint.SHOULDER,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Shoulder_Stretch", "Shoulder Stretch", Focus.MOBILITY,
        "Draw one arm gently across your chest while keeping your shoulder relaxed down. Hold with steady breaths, then switch sides halfway.",
        Joint.SHOULDER,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Hamstring_Stretch", "Hamstring Stretch", Focus.MOBILITY,
        "Extend one leg slightly forward with toes up and hinge gently at the hips with a long spine. Switch sides halfway.",
        Joint.BACK, Joint.HIP, Joint.KNEE,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
)

/** Extra curated kettlebell exercises reused from the 200-movement catalog for gear-focused plans. */
internal val extraEquipmentMovements: List<Movement> = listOf(
    movement("Kettlebell_Halo", "Kettlebell Halo", Focus.PUSH,
        "Hold the kettlebell by the horns in front of your chest. Slowly circle it close around your head while keeping your ribs down, alternating directions.",
        *upper, gear = Gear.KETTLEBELL, rank = 1, added = true),
    movement("One-Arm_Kettlebell_Floor_Press", "One-Arm Kettlebell Floor Press", Focus.PUSH,
        "Lie on your back with knees bent and one kettlebell racked above your shoulder. Press straight up, then lower until your upper arm rests gently on the floor.",
        *upper, Joint.BACK, gear = Gear.KETTLEBELL, rank = 2, added = true),
    movement("Two-Arm_Kettlebell_Military_Press", "Two-Arm Kettlebell Military Press", Focus.PUSH,
        "Stand tall with kettlebells racked at your shoulders and ribs down. Press both weights overhead smoothly, then lower with control.",
        *upper, Joint.BACK, gear = Gear.KETTLEBELL, pieces = 2, rank = 2, added = true),
    movement("One-Arm_Kettlebell_Row", "One-Arm Kettlebell Row", Focus.PULL,
        "Support your free hand on a sturdy surface or thigh with a long spine. Pull the kettlebell elbow toward your ribs, then lower smoothly. The target is per side.",
        *upper, Joint.BACK, gear = Gear.KETTLEBELL, rank = 2, added = true),
)

/** Library exercises with their own demos that can be swapped in. */
internal val extraSwapMovements: List<Movement> = listOf(
    movement("Standing_Hip_Circles", "Standing Hip Circles", Focus.MOBILITY,
        "Hold a wall or counter lightly. Lift one knee and draw slow circles with it. Switch sides and direction halfway.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("Ankle_Circles", "Ankle Circles", Focus.MOBILITY,
        "Hold a sturdy counter lightly. Lift one foot a little and circle the ankle slowly. Switch sides and direction halfway.",
        Joint.ANKLE, Joint.FOOT, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("Wrist_Circles", "Wrist Circles", Focus.MOBILITY,
        "Hold your arms in front of you and circle both wrists slowly. Change direction halfway.",
        Joint.WRIST, timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("Butt_Kicks", "Butt Kicks", Focus.MOBILITY,
        "Jog lightly in place and bring your heels up behind you. Land softly.",
        *lower, timed = true, role = MovementRole.WARM_UP, rank = 1, added = true, impact = true),
    movement("High_Knees", "High Knees", Focus.MOBILITY,
        "Jog in place and lift your knees in front of you. Stay tall and land softly.",
        *lower, timed = true, role = MovementRole.WARM_UP, rank = 1, added = true, impact = true),
    movement("Jumping_Jacks", "Jumping Jacks", Focus.MOBILITY,
        "Jump your feet apart as your arms go overhead, then jump back in. Land softly with loose knees.",
        *lower, Joint.SHOULDER, timed = true, role = MovementRole.WARM_UP, rank = 1, added = true, impact = true),
    movement("Calf_Stretch_Hands_Against_Wall", "Calf Stretch Hands Against Wall", Focus.MOBILITY,
        "Place your hands on a wall and step one foot back with the heel down. Lean in gently and breathe. Switch sides halfway.",
        Joint.ANKLE, Joint.FOOT, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Cat_Stretch", "Cat Stretch", Focus.MOBILITY,
        "On hands and knees, gently round your back and let your head hang. Hold, breathe, then relax.",
        Joint.BACK, Joint.WRIST, Joint.KNEE, Joint.NECK, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true, spinalBending = true),
    movement("Kneeling_Hip_Flexor", "Kneeling Hip Flexor", Focus.MOBILITY,
        "Kneel on one knee with the other foot in front. Shift forward gently until you feel the front of your hip stretch. Switch sides halfway.",
        Joint.HIP, Joint.KNEE, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Lying_Glute", "Lying Glute", Focus.MOBILITY,
        "Lie on your back and cross one ankle over the other knee. Draw the legs gently toward you. Switch sides halfway.",
        Joint.HIP, Joint.KNEE, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("On_Your_Side_Quad_Stretch", "On Your Side Quad Stretch", Focus.MOBILITY,
        "Lie on your side, hold the top ankle and draw the heel gently toward your glutes. Switch sides halfway.",
        Joint.KNEE, Joint.SHOULDER, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Side_Neck_Stretch", "Side Neck Stretch", Focus.MOBILITY,
        "Sit or stand tall and let one ear tilt gently toward your shoulder. Do not pull hard. Switch sides halfway.",
        Joint.NECK, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Triceps_Stretch", "Triceps Stretch", Focus.MOBILITY,
        "Reach one hand down behind your head and support the elbow gently with your other hand. Switch sides halfway.",
        Joint.SHOULDER, Joint.ELBOW, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Upper_Back_Stretch", "Upper Back Stretch", Focus.MOBILITY,
        "Clasp your hands in front of you and reach forward until you feel your upper back open. Breathe slowly.",
        Joint.SHOULDER, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Standing_Biceps_Stretch", "Standing Biceps Stretch", Focus.MOBILITY,
        "Clasp your hands behind you and lift them gently with straight arms. Keep your chest open and breathe.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST, timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("Dumbbell_Flyes", "Dumbbell Flyes", Focus.PUSH,
        "Lie on a bench with the weights above your chest and elbows soft. Open your arms wide, then bring them together as you exhale.",
        *upper, Joint.BACK, gear = Gear.DUMBBELL, pieces = 2, bench = true, rank = 2, added = true),
    movement("Close-Grip_Dumbbell_Press", "Close-Grip Dumbbell Press", Focus.PUSH,
        "Lie on a bench and hold the weights together above your chest. Lower with your elbows close to your ribs, then press up.",
        *upper, Joint.BACK, gear = Gear.DUMBBELL, pieces = 2, bench = true, rank = 2, added = true),
    movement("Arnold_Dumbbell_Press", "Arnold Dumbbell Press", Focus.PUSH,
        "Sit tall with the weights in front of your shoulders and palms facing you. Turn your palms forward as you press overhead, then reverse.",
        *upper, Joint.BACK, gear = Gear.DUMBBELL, pieces = 2, rank = 2, added = true),
    movement("Front_Dumbbell_Raise", "Front Dumbbell Raise", Focus.PUSH,
        "Stand tall with the weights at your thighs. Raise them in front of you to shoulder height without swinging, then lower slowly.",
        *upper, gear = Gear.DUMBBELL, pieces = 2, rank = 1, added = true),
    movement("Tricep_Dumbbell_Kickback", "Tricep Dumbbell Kickback", Focus.PUSH,
        "Hinge forward with a long back and your upper arms by your ribs. Straighten your elbows behind you, then bend them slowly.",
        *upper, Joint.BACK, gear = Gear.DUMBBELL, pieces = 2, rank = 1, added = true),
    movement("Shoulder_Press_-_With_Bands", "Shoulder Press - With Bands", Focus.PUSH,
        "Stand on the middle of an undamaged band and hold the ends at your shoulders. Press overhead as you exhale, then lower slowly.",
        *upper, Joint.BACK, gear = Gear.BAND, beginnerFriendly = true),
    movement("Lateral_Raise_-_With_Bands", "Lateral Raise - With Bands", Focus.PUSH,
        "Stand on an undamaged band and hold the ends by your sides. Raise your arms out to shoulder height, then lower slowly.",
        *upper, gear = Gear.BAND, beginnerFriendly = true),
    movement("Kettlebell_Overhead_Triceps_Extension", "Kettlebell Overhead Triceps Extension", Focus.PUSH,
        "Hold one kettlebell overhead with both hands. Bend your elbows to lower it behind your head, then straighten them.",
        *upper, Joint.BACK, gear = Gear.KETTLEBELL, rank = 2, added = true),
    movement("Standing_Military_Press", "Standing Military Press", Focus.PUSH,
        "Hold the bar at your collarbones with your ribs down. Press it overhead as you exhale, then lower with control.",
        *upper, Joint.BACK, gear = Gear.BARBELL, rank = 3, added = true),
    movement("Bent_Over_Two-Dumbbell_Row", "Bent Over Two-Dumbbell Row", Focus.PULL,
        "Hinge at your hips with a long back. Pull both weights toward your ribs as you exhale, then lower slowly.",
        *upper, Joint.BACK, Joint.HIP, gear = Gear.DUMBBELL, pieces = 2, rank = 2, added = true),
    movement("Concentration_Curls", "Concentration Curls", Focus.PULL,
        "Sit and rest your upper arm on the inside of your thigh. Curl the weight without swinging, then lower slowly. The target is per side.",
        Joint.ELBOW, Joint.WRIST, gear = Gear.DUMBBELL, rank = 1, added = true),
    movement("Zottman_Curl", "Zottman Curl", Focus.PULL,
        "Curl with your palms up, turn your palms down at the top, then lower slowly.",
        Joint.ELBOW, Joint.WRIST, gear = Gear.DUMBBELL, pieces = 2, rank = 1, added = true),
    movement("Dumbbell_Shrug", "Dumbbell Shrug", Focus.PULL,
        "Stand tall with a weight in each hand. Lift your shoulders straight up, pause, then lower slowly.",
        Joint.NECK, Joint.SHOULDER, Joint.WRIST, gear = Gear.DUMBBELL, pieces = 2, rank = 1, added = true),
    movement("Reverse_Barbell_Curl", "Reverse Barbell Curl", Focus.PULL,
        "Hold the bar with your palms down and elbows by your sides. Curl without swinging, then lower slowly.",
        Joint.ELBOW, Joint.WRIST, Joint.BACK, gear = Gear.BARBELL, rank = 2, added = true),
    movement("Bent_Over_Barbell_Row", "Bent Over Barbell Row", Focus.PULL,
        "Hinge at your hips with a flat back. Pull the bar toward your stomach as you exhale, then lower with control.",
        *upper, Joint.BACK, Joint.HIP, gear = Gear.BARBELL, rank = 3, added = true, spinalBending = true),
    movement("Bodyweight_Walking_Lunge", "Bodyweight Walking Lunge", Focus.LOWER_BODY,
        "Step forward and lower both knees with control, then push up into the next step. Turn carefully when you run out of space.",
        *lower, rank = 2, added = true),
    movement("Glute_Kickback", "Glute Kickback", Focus.LOWER_BODY,
        "On hands and knees, lift one bent leg behind you until your thigh is level. Lower slowly. The target is per side.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.SHOULDER, Joint.WRIST, rank = 1, added = true),
    // The same move as a standing side leg raise, so it is the only one of its kind here.
    movement("Side_Leg_Raises", "Side Leg Raises", Focus.BALANCE,
        "Hold a sturdy counter or chair lightly. Lift one leg out to the side without leaning, then lower slowly. Switch sides halfway.",
        Joint.HIP, Joint.ANKLE, Joint.FOOT, timed = true, beginnerFriendly = true),
    movement("Dumbbell_Squat", "Dumbbell Squat", Focus.LOWER_BODY,
        "Hold a weight at each side. Sit your hips back and down with your chest tall, then stand as you exhale.",
        *lower, *upper, gear = Gear.DUMBBELL, pieces = 2, rank = 1, added = true),
    movement("Dumbbell_Lunges", "Dumbbell Lunges", Focus.LOWER_BODY,
        "Hold a weight at each side. Step forward, lower both knees with control, then push back to standing. The target is per side.",
        *lower, *upper, gear = Gear.DUMBBELL, pieces = 2, rank = 2, added = true),
    movement("Calf_Raises_-_With_Bands", "Calf Raises - With Bands", Focus.LOWER_BODY,
        "Stand on an undamaged band and hold the ends at your shoulders. Rise onto your toes, pause, then lower slowly.",
        Joint.ANKLE, Joint.FOOT, Joint.SHOULDER, gear = Gear.BAND, beginnerFriendly = true),
    movement("Crunches", "Crunches", Focus.CORE,
        "Lie on your back with your knees bent. Curl your shoulder blades off the floor as you exhale, then lower slowly.",
        Joint.BACK, Joint.NECK, rank = 1, added = true, spinalBending = true),
    movement("Alternate_Heel_Touchers", "Alternate Heel Touchers", Focus.CORE,
        "Lie with your knees bent and shoulders slightly lifted. Reach one hand toward the heel on the same side, then switch.",
        Joint.BACK, Joint.NECK, rank = 1, added = true, spinalBending = true),
    movement("Reverse_Crunch", "Reverse Crunch", Focus.CORE,
        "Lie on your back with your knees over your hips. Curl your hips off the floor, then lower them slowly.",
        Joint.BACK, Joint.HIP, rank = 1, added = true, spinalBending = true),
    movement("Flutter_Kicks", "Flutter Kicks", Focus.CORE,
        "Lift your legs slightly and make small, quick kicks. Keep your lower back still and stop if it lifts.",
        Joint.BACK, Joint.HIP, rank = 1, added = true, spinalBending = true),
    movement("Russian_Twist", "Russian Twist", Focus.CORE,
        "Sit back a little with a long spine and your knees bent. Turn your shoulders to one side, then the other.",
        Joint.BACK, Joint.HIP, rank = 2, added = true, spinalBending = true),
    movement("Air_Bike", "Air Bike", Focus.CORE,
        "Lie on your back and bring one elbow toward the opposite knee as the other leg reaches long. Switch sides with control.",
        Joint.BACK, Joint.NECK, Joint.HIP, Joint.KNEE, rank = 3, added = true, spinalBending = true),
    movement("Push_Up_to_Side_Plank", "Push Up to Side Plank", Focus.CORE,
        "Do one push-up, then turn onto one hand and reach the other arm up. Return and switch sides.",
        *upper, Joint.BACK, Joint.HIP, rank = 2, added = true),
    movement("Shadow_Boxing", "Shadow Boxing", Focus.CARDIO,
        "Stand with one foot in front and your hands up. Punch the air lightly, keep your feet moving and breathe steadily.",
        *lower, Joint.SHOULDER, Joint.ELBOW, timed = true, beginnerFriendly = true),
)

/** Offered as swaps, and used in plans only once the user likes them or dislikes something in the same area. */
internal val swapPool: List<Movement> = extraCoolDownMovements + extraEquipmentMovements + alternativeMovements + extraSwapMovements

private val swapPoolIds = (alternativeMovements + extraSwapMovements).mapTo(hashSetOf()) { it.exercise.id }

/** What plans are built from by default. */
internal val planPool: List<Movement> = movements.filter { it.exercise.id !in swapPoolIds }

private val plannableById: Map<String, Movement> by lazy { (movements + swapPool).associateBy { it.exercise.id } }

internal fun movementById(id: String): Movement? = movements.firstOrNull { it.exercise.id == id }

internal fun plannableMovementById(id: String): Movement? = plannableById[id]

internal fun sessionPhase(exercise: Exercise): SessionPhase = when (plannableMovementById(exercise.id)?.role) {
    MovementRole.WARM_UP -> SessionPhase.WARM_UP
    MovementRole.COOL_DOWN -> SessionPhase.COOL_DOWN
    else -> when (exercise.focus) {
        Focus.LOWER_BODY, Focus.PUSH, Focus.PULL -> SessionPhase.STRENGTH
        Focus.CARDIO -> SessionPhase.CARDIO
        Focus.CORE, Focus.BALANCE -> SessionPhase.BALANCE
        Focus.MOBILITY -> SessionPhase.MOBILITY
    }
}

internal fun targetMusclesLabel(exercise: Exercise): String = when (exercise.id) {
    "warmup-march" -> "Hips, Knees & Circulation"
    "arm-circles" -> "Shoulders & Upper Back"
    "goblet-stand", "dumbbell-stand", "chair-stand", "reverse-lunge" -> "Glutes, Quads & Hips"
    "glute-bridge", "dumbbell-rdl" -> "Glutes, Hamstrings & Hips"
    "standing-calf-raise", "standing-ankle-rock" -> "Calves & Ankles"
    "dumbbell-bench", "dumbbell-floor", "wall-press", "incline-push", "band-press" -> "Chest, Shoulders & Arms"
    "overhead-press", "Two-Arm_Kettlebell_Military_Press" -> "Shoulders & Triceps"
    "Kettlebell_Halo" -> "Shoulders, Upper Back & Core"
    "One-Arm_Kettlebell_Floor_Press" -> "Chest, Shoulders & Triceps"
    "One-Arm_Kettlebell_Row" -> "Upper Back, Lats & Biceps"
    "band-pull", "band-row", "dumbbell-row", "one-arm-standing-row" -> "Upper Back & Posture"
    "barbell-curl" -> "Biceps & Forearms"
    "tandem", "single-leg-reach" -> "Core, Hips & Balance"
    "bodyweight-squat", "dumbbell-goblet-squat", "kettlebell-goblet-squat", "split-squat" -> "Glutes, Quads & Hips"
    "single-leg-bridge", "hip-thrust", "barbell-deadlift" -> "Glutes, Hamstrings & Hips"
    "pushup", "barbell-bench" -> "Chest, Shoulders & Arms"
    "standing-press" -> "Shoulders & Triceps"
    "dumbbell-curl" -> "Biceps & Forearms"
    "superman" -> "Back, Glutes & Posture"
    "plank", "bird-dog" -> "Core & Stability"
    "cooldown-stretch" -> "Calves, Chest & Recovery"
    "Childs_Pose" -> "Back, Hips & Shoulders"
    "Shoulder_Stretch" -> "Shoulders & Upper Back"
    "Hamstring_Stretch" -> "Hamstrings & Lower Back"
    "bike", "walk" -> "Heart & Endurance"
    "Dumbbell_Flyes", "knee-pushup", "Close-Grip_Dumbbell_Press" -> "Chest, Shoulders & Arms"
    "Arnold_Dumbbell_Press", "Front_Dumbbell_Raise", "Shoulder_Press_-_With_Bands", "Lateral_Raise_-_With_Bands",
    "Standing_Military_Press", "wall-shoulder-tap" -> "Shoulders & Triceps"
    "Tricep_Dumbbell_Kickback", "Kettlebell_Overhead_Triceps_Extension" -> "Triceps"
    "Concentration_Curls", "Zottman_Curl", "Reverse_Barbell_Curl" -> "Biceps & Forearms"
    "Calf_Raises_-_With_Bands", "toe-raise" -> "Calves & Ankles"
    else -> when (exercise.focus) {
        Focus.LOWER_BODY -> "Glutes, Quads & Hips"
        Focus.PUSH -> "Chest, Shoulders & Arms"
        Focus.PULL -> "Upper Back & Posture"
        Focus.BALANCE, Focus.CORE -> "Core & Stability"
        Focus.MOBILITY -> "Joints & Mobility"
        Focus.CARDIO -> "Heart & Endurance"
    }
}

/** Curated 10-40 minute workouts tailored to user equipment & health rules. */
internal val guidedQuickWorkouts: List<GuidedQuickWorkout> = listOf(
    routine("chest", "Chest Day", "Chest", 30, "Horizontal presses and push-ups.",
        "dumbbell-bench barbell-bench dumbbell-floor pushup incline-push wall-press",
        "pushup incline-push wall-press band-press dumbbell-floor",
        "band-press dumbbell-floor dumbbell-bench incline-push wall-press",
        "dumbbell-lateral-raise incline-push wall-press",
        "dumbbell-triceps-extension wall-press incline-push",
        "plank dead-bug bird-dog"),
    routine("back", "Back Day", "Back", 30, "Rows, upper-back work and trunk control.",
        "dumbbell-row one-arm-standing-row band-row prone-w",
        "dumbbell-reverse-fly band-pull prone-w superman",
        "one-arm-standing-row band-row band-pull prone-w",
        "superman prone-w",
        "hammer-curl dumbbell-curl band-pull",
        "bird-dog dead-bug"),
    routine("legs", "Leg Day", "Legs", 35, "Squats, single-leg strength and calves.",
        "kettlebell-goblet-squat dumbbell-goblet-squat bodyweight-squat dumbbell-stand goblet-stand chair-stand",
        "bulgarian-split-squat split-squat reverse-lunge",
        "barbell-deadlift dumbbell-rdl hip-thrust single-leg-bridge",
        "standing-calf-raise",
        "bodyweight-squat chair-stand reverse-lunge",
        "single-leg-reach tandem"),
    routine("arms", "Arms Day", "Arms", 25, "Biceps, triceps and forearms.",
        "barbell-curl dumbbell-curl hammer-curl",
        "dumbbell-triceps-extension dumbbell-floor pushup incline-push wall-press",
        "hammer-curl dumbbell-curl barbell-curl",
        "standing-press overhead-press pushup incline-push wall-press",
        "band-pull band-row prone-w",
        "incline-push wall-press plank dead-bug"),
    routine("shoulders", "Shoulder Day", "Shoulders", 25, "Shoulder presses, raises and upper-back control.",
        "standing-press overhead-press band-press incline-push",
        "dumbbell-lateral-raise band-pull prone-w",
        "dumbbell-reverse-fly band-pull prone-w",
        "pushup incline-push wall-press",
        "prone-w band-pull superman",
        "plank dead-bug bird-dog"),
    routine("glutes", "Glutes & Hamstrings", "Legs", 30, "Hip hinges, glute strength and single-leg work.",
        "barbell-deadlift dumbbell-rdl hip-thrust single-leg-bridge",
        "bulgarian-split-squat split-squat reverse-lunge bodyweight-squat chair-stand",
        "hip-thrust single-leg-bridge dumbbell-goblet-squat bodyweight-squat",
        "reverse-lunge split-squat chair-stand",
        "standing-calf-raise",
        "bird-dog dead-bug"),
    routine("quads", "Quads & Calves", "Legs", 25, "Knee-dominant strength and calf raises.",
        "kettlebell-goblet-squat dumbbell-goblet-squat bodyweight-squat chair-stand",
        "bulgarian-split-squat split-squat reverse-lunge",
        "standing-calf-raise",
        "bodyweight-squat chair-stand",
        "reverse-lunge split-squat",
        "single-leg-reach tandem"),
    routine("core", "Core Stability", "Core", 20, "Work your front, side and cross-body trunk control.",
        "plank dead-bug", "side-plank", "bird-dog dead-bug",
        "single-leg-reach tandem",
        "superman prone-w",
        "plank bird-dog dead-bug"),
    routine("push", "Push Day", "Chest", 35, "Chest, shoulders and triceps.",
        "barbell-bench dumbbell-bench dumbbell-floor pushup incline-push wall-press",
        "standing-press overhead-press band-press",
        "dumbbell-triceps-extension pushup incline-push wall-press",
        "dumbbell-lateral-raise",
        "incline-push wall-press",
        "plank dead-bug"),
    routine("pull", "Pull Day", "Back", 35, "Back, rear shoulders and biceps.",
        "dumbbell-row one-arm-standing-row band-row prone-w",
        "dumbbell-reverse-fly band-pull prone-w superman",
        "barbell-curl dumbbell-curl hammer-curl",
        "band-pull prone-w superman",
        "hammer-curl dumbbell-curl band-row",
        "bird-dog dead-bug"),
    routine("upper", "Upper Body Strength", "Full Body", 35, "Horizontal push and pull with shoulder and arm work.",
        "dumbbell-bench dumbbell-floor pushup incline-push wall-press",
        "dumbbell-row one-arm-standing-row band-row prone-w",
        "standing-press overhead-press band-press",
        "hammer-curl dumbbell-curl band-pull",
        "prone-w band-pull superman",
        "plank dead-bug"),
    routine("full", "Full Body Strength", "Full Body", 40, "Squat, hinge, push, pull and core.",
        "kettlebell-goblet-squat dumbbell-goblet-squat bodyweight-squat chair-stand",
        "barbell-deadlift dumbbell-rdl hip-thrust single-leg-bridge",
        "dumbbell-bench dumbbell-floor pushup incline-push wall-press",
        "dumbbell-row one-arm-standing-row band-row prone-w",
        "side-plank plank bird-dog dead-bug",
        "reverse-lunge split-squat standing-calf-raise",
        "standing-press overhead-press band-press incline-push wall-press"),
    routine("balance", "Balance & Lower Body", "Core", 20, "Single-leg control and steady lower-body work.",
        "single-leg-reach tandem",
        "split-squat reverse-lunge chair-stand",
        "standing-calf-raise", "dead-bug bird-dog",
        "tandem single-leg-reach",
        "bird-dog dead-bug"),
    GuidedQuickWorkout(
        id = "quick-5-spark",
        title = "10-Min Morning Spark",
        subtitle = "Wake up joints, posture & circulation",
        category = "Quick",
        minutes = 10,
        gentle = true,
        exerciseIds = listOf("arm-circles", "chair-stand", "wall-press", "prone-w", "standing-calf-raise", "dead-bug", "standing-ankle-rock", "Shoulder_Stretch"),
    ),
    GuidedQuickWorkout(
        id = "quick-10-bone",
        title = "10-Min Bone & Joint Strength",
        subtitle = "Spine-neutral lower, push & pull",
        category = "Strength",
        minutes = 10,
        exerciseIds = listOf("warmup-march", "dumbbell-stand", "wall-press", "band-row", "standing-calf-raise", "dead-bug", "tandem", "cooldown-stretch"),
    ),
    GuidedQuickWorkout(
        id = "quick-12-upper",
        title = "12-Min Upper Body & Posture",
        subtitle = "Shoulder, chest & upper-back focus",
        category = "Strength",
        minutes = 12,
        exerciseIds = listOf("arm-circles", "incline-push", "overhead-press", "band-pull", "prone-w", "wall-press", "dead-bug", "Shoulder_Stretch"),
    ),
    GuidedQuickWorkout(
        id = "quick-15-lower",
        title = "15-Min Lower Body & Glutes",
        subtitle = "Steady leg strength & ankle support",
        category = "Strength",
        minutes = 15,
        exerciseIds = listOf("warmup-march", "glute-bridge", "chair-stand", "reverse-lunge", "standing-calf-raise", "single-leg-reach", "standing-ankle-rock", "tandem", "Hamstring_Stretch"),
    ),
    GuidedQuickWorkout(
        id = "quick-8-pelvic",
        title = "10-Min Pelvic-Safe Core & Calm",
        subtitle = "Gentle low-strain breath & stability",
        category = "Mobility & Calm",
        minutes = 10,
        gentle = true,
        exerciseIds = listOf("arm-circles", "glute-bridge", "dead-bug", "tandem", "standing-ankle-rock", "chair-stand", "single-leg-reach", "standing-calf-raise", "cooldown-stretch"),
    ),
    GuidedQuickWorkout(
        id = "quick-15-walk",
        title = "15-Min Indoor Walk & Mobility",
        subtitle = "Conversational cardio & joint ease",
        category = "Cardio",
        minutes = 15,
        exerciseIds = listOf("warmup-march", "walk", "tandem", "standing-ankle-rock", "chair-stand", "single-leg-reach", "standing-calf-raise", "cooldown-stretch"),
    ),
)

private fun routine(
    id: String, title: String, category: String, minutes: Int, subtitle: String, vararg slots: String,
) = GuidedQuickWorkout(id, title, subtitle, category, minutes, slots = slots.map { it.split(' ') })

/** Gradual weekly moderate-activity target aligned toward NHS 150 min/week guidance, not a mandatory starting rule. */
internal fun gradualWeeklyMinutesGoal(experience: Experience): Int = when (experience) {
    Experience.NEW -> 60
    Experience.RETURNING -> 100
    Experience.REGULAR -> 150
}
