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
        Joint.SHOULDER, Joint.ELBOW, Joint.BACK, timed = true, rank = 1, added = true),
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
        Joint.SHOULDER, Joint.ELBOW, Joint.BACK, Joint.KNEE, timed = true, beginnerFriendly = true),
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

private fun station(
    id: String, name: String, focus: Focus, directions: String, vararg joints: Joint,
    rank: Int = 1, beginner: Boolean = false, spinalBending: Boolean = false,
) = movement(
    id, name, focus,
    if ("exhale" in directions || "Breathe out" in directions) directions else "$directions Breathe out on the effort.",
    *joints, gear = Gear.MACHINE, machine = Machine.HOME_GYM,
    beginnerFriendly = beginner, rank = rank, added = true, spinalBending = spinalBending,
)

/** Everything the photographed Marcy home gym can do: high pulley, press and butterfly arms, preacher pad, leg developer, low pulley. */
internal val homeGymMovements: List<Movement> = listOf(
    station("home-gym-rear-fly", "Single-arm high cable reverse fly", Focus.PULL,
        "Stand side on to the high pulley in open space. Hold the rope in your far hand across your chest. Sweep your arm out to the side with a soft elbow, then return slowly. The target is per side.",
        *lower, *upper, rank = 2),
    station("home-gym-front-lunge", "Cable forward lunge", Focus.LOWER_BODY,
        "Face the low pulley with the rope at chest height. Leave room to step forward clear of the frame. Bend both knees, then push through the front foot to step back. The target is per side.",
        *lower, *upper, rank = 2),
    station("home-gym-paused-leg-extension", "Paused leg extension", Focus.LOWER_BODY,
        "Remove the preacher pad. Sit with shins behind the rollers. Straighten your knees just short of locking, pause for two counts and lower all the way with control.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE),
    station("home-gym-alternating-leg-curl", "Alternating standing leg curl", Focus.LOWER_BODY,
        "Remove the preacher pad. Face the leg developer and hold the frame. Curl one ankle against the roller and lower until the stack rests. Plant that foot before switching. One left and one right make one rep.",
        *lower, *upper, rank = 2),
    station("home-gym-lat-pulldown", "Wide-grip lat pulldown", Focus.PULL,
        "Choose a load that keeps you seated. Clip the wide bar to the high pulley. Sit tall with feet flat, pull the bar to your upper chest as you exhale, then let it rise slowly. Never pull behind your neck.",
        *upper, Joint.BACK, beginner = true),
    station("home-gym-close-grip-pulldown", "Close-grip lat pulldown", Focus.PULL,
        "Choose a load that keeps you seated. Clip the V handle to the high pulley. Sit tall, draw your elbows down to your sides until the handle nears your chest, then return slowly.",
        *upper, Joint.BACK, beginner = true),
    station("home-gym-underhand-pulldown", "Underhand lat pulldown", Focus.PULL,
        "Choose a load that keeps you seated. Clip the short bar to the high pulley and hold it with your palms facing you. Keep your elbows close and pull to your collarbones, then let the bar rise with control.",
        *upper, Joint.BACK),
    station("home-gym-single-arm-pulldown", "Single-arm rope lat pulldown", Focus.PULL,
        "Choose a load that keeps you seated. Hold one end of the rope on the high pulley. Sit tall and draw your elbow down toward your hip without leaning, then reach up slowly. The target is per side.",
        *upper, Joint.BACK, rank = 2),
    station("home-gym-scapular-pulldown", "Scapular pulldown", Focus.PULL,
        "Choose a load that keeps you seated. Hold the wide bar on the high pulley with straight arms. Without bending your elbows, draw your shoulder blades down, pause briefly, then let them rise.",
        *upper, Joint.BACK, beginner = true),
    station("home-gym-straight-arm-pulldown", "Straight-arm cable pulldown", Focus.PULL,
        "Stand facing the high pulley and hold the short bar with soft, straight elbows. Sweep the bar down to your thighs, then let it return to shoulder height slowly.",
        *lower, *upper),
    station("home-gym-face-pull", "Cable face pull", Focus.PULL,
        "Clip the rope to the high pulley and stand in a split stance. Pull the rope toward your forehead with your elbows high, spread the ends, then return slowly.",
        *lower, *upper, beginner = true),
    station("home-gym-rope-pushdown", "Rope triceps pushdown", Focus.PUSH,
        "Hold the rope on the high pulley with your elbows by your ribs. Straighten your arms and part the ends at the bottom, then bend them slowly.",
        *lower, *upper, beginner = true),
    station("home-gym-bar-pushdown", "Straight-bar triceps pushdown", Focus.PUSH,
        "Hold the short bar on the high pulley with your palms down and elbows by your ribs. Press down until your arms are straight, then return with control.",
        *lower, *upper, beginner = true),
    station("home-gym-reverse-pushdown", "Reverse-grip triceps pushdown", Focus.PUSH,
        "Use a light weight. Hold the short bar on the high pulley with your palms up, keep your elbows still, straighten your arms, then return slowly.",
        *lower, *upper),
    station("home-gym-overhead-extension", "Overhead rope triceps extension", Focus.PUSH,
        "Face away from the high pulley with the rope behind your head and one foot forward. Check the space overhead, straighten your elbows forward and up, then bend them slowly.",
        *lower, *upper, rank = 2),
    station("home-gym-rope-crunch", "Kneeling rope crunch", Focus.CORE,
        "Kneel on a mat facing the high pulley with the rope beside your head. Curl your ribs toward your hips as you exhale, then rise slowly without sitting back.",
        *upper, Joint.BACK, Joint.HIP, Joint.KNEE, spinalBending = true, rank = 2),
    station("home-gym-chest-press", "Seated machine chest press", Focus.PUSH,
        "Lock the press arms for pressing. Sit against the back pad, hold the handles at chest height, press forward as you exhale, then return slowly without resting the stack.",
        *upper, Joint.BACK, beginner = true),
    station("home-gym-single-arm-chest-press", "Single-arm machine chest press", Focus.PUSH,
        "Lock the press arms for pressing. Press one handle forward while both shoulders stay on the back pad, then return slowly. The target is per side.",
        *upper, Joint.BACK, rank = 2),
    station("home-gym-butterfly", "Seated butterfly", Focus.PUSH,
        "Set the arms to butterfly. Sit against the back pad with your forearms on the foam pads, bring the pads together, then open only until level with your chest.",
        Joint.SHOULDER, Joint.ELBOW, Joint.NECK, Joint.BACK, beginner = true),
    station("home-gym-single-arm-butterfly", "Single-arm butterfly", Focus.PUSH,
        "Set the arms to butterfly. Bring one pad to the middle without turning your body, then open slowly to chest level. The target is per side.",
        Joint.SHOULDER, Joint.ELBOW, Joint.NECK, Joint.BACK, rank = 2),
    station("home-gym-preacher-curl", "Cable preacher curl", Focus.PULL,
        "Fit the preacher pad and clip the short bar to the low pulley. Rest your upper arms on the pad, curl up as you exhale, then lower slowly and stop before your elbows lock.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST, beginner = true),
    station("home-gym-preacher-hammer-curl", "Cable preacher hammer curl", Focus.PULL,
        "Fit the preacher pad and clip the rope to the low pulley. Keep your palms facing each other and upper arms on the pad, curl up, then lower slowly.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST, beginner = true),
    station("home-gym-preacher-reverse-curl", "Cable preacher reverse curl", Focus.PULL,
        "Fit the preacher pad and hold the short bar on the low pulley with your palms down. Use a light weight, keep your wrists flat, curl up and lower slowly.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST),
    station("home-gym-single-arm-preacher-curl", "Single-arm cable preacher curl", Focus.PULL,
        "Fit the preacher pad and hold one end of the rope on the low pulley. Rest that upper arm on the pad, curl up, then lower slowly. The target is per side.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST),
    station("home-gym-leg-extension", "Seated leg extension", Focus.LOWER_BODY,
        "Take the preacher pad off. Sit against the back pad with your shins behind the lower rollers, straighten your knees without snapping them, then lower slowly.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, beginner = true),
    station("home-gym-single-leg-extension", "Single-leg extension", Focus.LOWER_BODY,
        "Take the preacher pad off and use a light weight. Hook one shin behind the lower roller, straighten that knee, then lower slowly. The target is per side.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE, rank = 2),
    station("home-gym-leg-curl", "Standing leg curl", Focus.LOWER_BODY,
        "Remove the preacher pad. Stand facing the leg developer and hold the frame. Put the back of one ankle on the lower roller, bend your knee to bring your heel up, then lower slowly. The target is per side.",
        *lower, *upper, beginner = true),
    station("home-gym-seated-row", "Seated close-grip cable row", Focus.PULL,
        "Take the preacher pad off and clip the V handle to the low pulley. Sit tall on the floor with feet braced securely, pull to your stomach, then reach forward with control.",
        *upper, *lower, beginner = true),
    station("home-gym-wide-row", "Seated wide-grip cable row", Focus.PULL,
        "Clip the wide bar to the low pulley and sit facing it on the floor with feet braced. Pull toward your lower chest with your elbows wide, then return slowly.",
        *upper, *lower, rank = 2),
    station("home-gym-underhand-row", "Seated underhand cable row", Focus.PULL,
        "Clip the short bar to the low pulley and hold it with your palms up. Sit on the floor with feet braced, pull to your waist with your elbows close, then return slowly.",
        *upper, *lower),
    station("home-gym-high-row", "Seated rope high row", Focus.PULL,
        "Clip the rope to the low pulley and sit on the floor with feet braced. Pull the ends toward your upper chest with your elbows high, squeeze your shoulder blades, then return.",
        *upper, *lower, beginner = true),
    station("home-gym-single-arm-row", "Single-arm standing cable row", Focus.PULL,
        "Hold one end of the rope on the low pulley and stand in a split stance. Draw your elbow back without turning your body, then reach forward slowly. The target is per side.",
        *lower, *upper, rank = 2),
    station("home-gym-cable-curl", "Standing cable curl", Focus.PULL,
        "If needed for clearance, fit the extension chain. Hold the short bar on the low pulley. Stand tall with your elbows by your ribs, curl up without leaning, then lower slowly.",
        *lower, *upper, beginner = true),
    station("home-gym-cable-hammer-curl", "Cable rope hammer curl", Focus.PULL,
        "Hold the rope on the low pulley with your palms facing each other. Keep your elbows by your sides, curl up, then lower slowly.",
        *lower, *upper, beginner = true),
    station("home-gym-cable-reverse-curl", "Cable reverse curl", Focus.PULL,
        "Hold the short bar on the low pulley with your palms down. Use a light weight, keep your wrists flat, curl up and lower slowly.",
        *lower, *upper),
    station("home-gym-wrist-curl", "Seated cable wrist curl", Focus.PULL,
        "Sit facing the low pulley with your forearms on your thighs and palms up. Curl the short bar using only your wrists, then lower slowly.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST, Joint.BACK),
    station("home-gym-upright-row", "Cable upright row", Focus.PULL,
        "Hold the short bar on the low pulley with hands shoulder width apart. Lead with your elbows and stop at chest height, then lower slowly. Skip it if your shoulder pinches.",
        *lower, *upper),
    station("home-gym-front-raise", "Cable front raise", Focus.PUSH,
        "Use a light weight on the low pulley. Stand tall facing it, raise the short bar to shoulder height with soft elbows, then lower slowly without leaning back.",
        *lower, *upper),
    station("home-gym-lateral-raise", "Single-arm cable lateral raise", Focus.PUSH,
        "Stand side on to the low pulley, away from the wall, and hold one end of the rope in your far hand. Raise it to shoulder height, then lower slowly. The target is per side.",
        *lower, *upper, rank = 2),
    station("home-gym-cable-shrug", "Cable shrug", Focus.PULL,
        "Hold the short bar on the low pulley with straight arms. Lift your shoulders straight up, pause, then lower them slowly.",
        *lower, *upper, beginner = true),
    station("home-gym-cable-rdl", "Cable Romanian deadlift", Focus.LOWER_BODY,
        "If needed for clearance, fit the extension chain. Hold the short bar on the low pulley. Push your hips back with soft knees and a flat back, then squeeze your glutes to stand.",
        *lower, *upper, rank = 2),
    station("home-gym-pull-through", "Cable pull-through", Focus.LOWER_BODY,
        "Stand facing away from the low pulley with the rope between your legs. Push your hips back with a flat back, then drive them forward to stand tall.",
        *lower, *upper, rank = 2),
    station("home-gym-cable-squat", "Cable squat", Focus.LOWER_BODY,
        "Stand facing the low pulley holding the short bar at your waist. Sit your hips back and down with your heels flat, then stand as you exhale.",
        *lower, *upper, beginner = true),
    station("home-gym-cable-calf-raise", "Cable calf raise", Focus.LOWER_BODY,
        "Hold the short bar on the low pulley against your thighs. Rise onto the balls of your feet, pause, then lower your heels slowly.",
        *lower, *upper, beginner = true),
    station("home-gym-pallof-press", "Cable Pallof press", Focus.CORE,
        "Stand side on to the low pulley, away from the wall, with the rope at your chest. Press straight out, keep breathing without turning, then bring it back. The target is per side.",
        *lower, *upper, beginner = true),
    station("home-gym-wood-chop", "Cable wood chop", Focus.CORE,
        "Stand side on to the low pulley, away from the wall, and hold the rope with both hands. Pivot your feet and turn your hips and chest together to lift it across your body toward the far shoulder, then return slowly. The target is per side.",
        *lower, *upper, spinalBending = true, rank = 2),
    station("home-gym-paused-press", "Paused machine chest press", Focus.PUSH,
        "Lock both press arms. Sit against the pad and press the handles forward from chest height. Pause for two counts with soft elbows, then return slowly.",
        *upper, Joint.BACK, rank = 2),
    station("home-gym-butterfly-squeeze", "Butterfly squeeze", Focus.PUSH,
        "Select butterfly mode and sit tall. Bring the forearm pads together, hold for two counts as you breathe, then open slowly to chest level.",
        Joint.NECK, Joint.SHOULDER, Joint.ELBOW, Joint.BACK),
    station("home-gym-preacher-neutral-curl", "V handle preacher curl", Focus.PULL,
        "Secure the preacher pad and clip the V handle to the low pulley. Rest both upper arms on the pad, palms facing in. Curl up and lower just short of straight elbows.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST),
    station("home-gym-preacher-close-curl", "Close-grip slow preacher curl", Focus.PULL,
        "Lock the preacher pad and clip the short bar to the low pulley. Rest your arms on the pad with palms up and hands close. Curl up and lower for three counts.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST),
    station("home-gym-leg-squeeze", "Short arc leg extension", Focus.LOWER_BODY,
        "Remove the preacher pad and sit with shins behind the leg rollers. Straighten both knees just short of lockout. Lower a little, lift and pause. Lower fully after the set.",
        Joint.HIP, Joint.KNEE, Joint.ANKLE),
    station("home-gym-slow-leg-curl", "Slow standing leg curl", Focus.LOWER_BODY,
        "Remove the preacher pad. Face the leg developer and hold the frame. Curl one ankle against the roller, pause and lower for three counts. The target is per side.",
        *lower, *upper),
    station("home-gym-high-curl", "High cable biceps curl", Focus.PULL,
        "Clip the short bar to the high pulley. Face it and step back with palms up. Keep upper arms raised and bend your elbows toward your forehead. Stop well clear of your face and return slowly.",
        *lower, *upper),
    station("home-gym-reverse-wrist-curl", "Seated reverse wrist curl", Focus.PULL,
        "Sit facing the low pulley. Hold the short bar palms down, forearms resting on your thighs. Lift your knuckles a little, then lower slowly. Use a light setting.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST, Joint.BACK),
    station("home-gym-front-squat", "Cable front squat", Focus.LOWER_BODY,
        "Face the low pulley with the rope ends at your shoulders. Keep your heels planted, bend your hips and knees together and push the floor away to stand.",
        *lower, *upper, rank = 2),
    station("home-gym-split-squat", "Cable split squat", Focus.LOWER_BODY,
        "Face the low pulley with the rope at your chest. Step one foot back. Keep your feet in place and bend both knees a little. Press through your front foot to stand. The target is per side.",
        *lower, *upper, rank = 2),
    station("home-gym-side-lunge", "Cable side lunge", Focus.LOWER_BODY,
        "Face the low pulley with room on both sides. Hold the rope at your chest. Step wide and sit back over that foot, keeping the other leg long. Push back to center. The target is per side.",
        *lower, *upper, rank = 2),
    station("home-gym-side-bend", "Cable side bend", Focus.CORE,
        "Stand side on to the low pulley in open space. Hold the rope with your near hand, arm long. Let your ribs tip slightly toward the pulley and return upright without twisting. The target is per side.",
        *lower, *upper, spinalBending = true, rank = 2),
    station("home-gym-seated-crunch", "Seated cable crunch", Focus.CORE,
        "Clip the rope to the high pulley. Sit facing away with feet flat and rope ends beside your shoulders. Breathe out and curl your ribs toward your hips. Rise slowly without pulling on your neck.",
        *upper, Joint.BACK, Joint.HIP, spinalBending = true, rank = 2),
    station("home-gym-high-chop", "High to low cable chop", Focus.CORE,
        "Stand side on to the high pulley with plenty of room. Hold the rope near your shoulder. Pivot your feet and turn your hips and chest together to draw it toward the opposite hip. Return slowly. The target is per side.",
        *lower, *upper, spinalBending = true, rank = 2),
)

internal val mobilityDrills = listOf(
    movement("warm-neck", "Seated chin nods", Focus.MOBILITY,
        "Sit tall and look ahead. Make a tiny yes motion with your chin and return to level. Keep your shoulders still.",
        Joint.NECK,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-neck", "Gentle neck release", Focus.MOBILITY,
        "Sit tall with arms loose. Let one ear drift a little toward that shoulder. Breathe slowly and switch halfway without pulling on your head.",
        Joint.NECK,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-traps", "Seated shoulder lifts", Focus.MOBILITY,
        "Sit tall with arms hanging loosely. Lift both shoulders a little as you breathe out and lower them as you breathe in.",
        Joint.NECK, Joint.SHOULDER,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-traps", "Shoulder drop breathing", Focus.MOBILITY,
        "Sit with hands resting on your thighs. Breathe out slowly and let your shoulders settle away from your ears. Keep your chin level.",
        Joint.NECK, Joint.SHOULDER,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-obliques", "Seated side braces", Focus.MOBILITY,
        "Sit tall with feet flat. Press one forearm gently against the outside of that thigh and resist leaning. Release and alternate sides.",
        Joint.BACK, Joint.SHOULDER, Joint.ELBOW, Joint.HIP,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-obliques", "Side rib breathing", Focus.MOBILITY,
        "Sit upright and place your hands on either side of your lower ribs. Breathe into your hands, then let your ribs settle inward slowly.",
        Joint.BACK, Joint.SHOULDER, Joint.ELBOW, Joint.HIP,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-lower-back", "Hip hinge practice", Focus.MOBILITY,
        "Stand with hands on hips and soft knees. Move your hips back a little with a long spine, then stand tall. Keep your feet still.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-lower-back", "Supported back release", Focus.MOBILITY,
        "Sit on a firm chair with your feet apart. Tip forward from your hips and rest your forearms on your thighs. Keep your back long and breathe slowly.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.SHOULDER, Joint.ELBOW,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-abductors", "Side toe taps", Focus.MOBILITY,
        "Stand tall with soft knees. Slide one foot out to the side, tap the floor and return. Alternate feet with hips level.",
        *lower,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-abductors", "Seated outer hip stretch", Focus.MOBILITY,
        "Sit tall on a firm chair. Cross one thigh over the other if comfortable and bring the top knee gently toward the opposite shoulder. Keep your hips on the chair and switch halfway.",
        *lower, Joint.SHOULDER, Joint.ELBOW,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-chest", "Chest sweeps", Focus.MOBILITY,
        "Stand with arms open below shoulder height. Sweep your hands together in front of your chest, then open gently.",
        Joint.SHOULDER, Joint.ELBOW, Joint.NECK,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-chest", "Low chest opener", Focus.MOBILITY,
        "Stand tall with palms forward. Reach both hands slightly behind your hips and breathe slowly with your shoulders down.",
        Joint.SHOULDER, Joint.ELBOW, Joint.NECK,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-back", "Elbow pulls", Focus.MOBILITY,
        "Stand tall and reach forward. Pull your elbows back beside your ribs, squeeze your shoulder blades and reach again.",
        Joint.NECK, Joint.SHOULDER, Joint.ELBOW,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-back", "Upper back reach", Focus.MOBILITY,
        "Stand with hands together at chest height. Reach forward until your shoulder blades spread. Keep your head level and breathe.",
        Joint.NECK, Joint.SHOULDER, Joint.ELBOW,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-lats", "Overhead elbow draws", Focus.MOBILITY,
        "Stand with arms raised comfortably. Draw your elbows down to your sides, then reach up again without arching your back.",
        Joint.NECK, Joint.SHOULDER, Joint.ELBOW, Joint.BACK,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-lats", "Seated lat reach", Focus.MOBILITY,
        "Sit on a firm chair with feet planted. Tip forward from your hips and reach both arms forward beside your ears. Keep your spine long.",
        Joint.NECK, Joint.SHOULDER, Joint.ELBOW, Joint.BACK,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-shoulders", "Bent arm raises", Focus.MOBILITY,
        "Stand with elbows bent and hands in front. Lift your elbows out to the sides below shoulder height and lower slowly.",
        Joint.NECK, Joint.SHOULDER, Joint.ELBOW,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-shoulders", "Shoulder cradle", Focus.MOBILITY,
        "Stand tall. Rest one hand on the opposite shoulder and support that elbow with your free hand. Let the elbow settle inward. Switch halfway.",
        Joint.NECK, Joint.SHOULDER, Joint.ELBOW,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-biceps", "Palm turn curls", Focus.MOBILITY,
        "Stand with arms down. Turn your palms up as you bend both elbows, then turn them in as you lower.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-biceps", "Open palm stretch", Focus.MOBILITY,
        "Stand with arms low and slightly out to the sides. Turn your palms forward and gently draw your fingertips back. Keep your elbows soft.",
        Joint.SHOULDER, Joint.ELBOW, Joint.WRIST,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-triceps", "Elbow kickbacks", Focus.MOBILITY,
        "Stand with soft knees and tip forward a little from your hips. Keep elbows by your ribs as you straighten and bend both arms.",
        Joint.SHOULDER, Joint.ELBOW, Joint.BACK, Joint.HIP, Joint.KNEE,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-triceps", "Bent elbow stretch", Focus.MOBILITY,
        "Stand tall and lift one elbow toward the ceiling. Let that hand rest behind your head. Keep your ribs down and switch halfway.",
        Joint.SHOULDER, Joint.ELBOW, Joint.BACK, Joint.NECK,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-wrists", "Seated wrist waves", Focus.MOBILITY,
        "Sit with forearms on your thighs, palms down and hands free. Slowly lift and lower your hands from the wrists.",
        Joint.ELBOW, Joint.WRIST, Joint.SHOULDER,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-wrists", "Forearm release", Focus.MOBILITY,
        "Sit with forearms resting on your thighs. Let your hands hang past your knees, palms down. Relax your fingers and breathe out slowly.",
        Joint.ELBOW, Joint.WRIST, Joint.SHOULDER,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-core", "Seated thigh presses", Focus.MOBILITY,
        "Sit tall with both hands on your thighs. Breathe out and press down gently as you brace your middle. Release as you breathe in.",
        Joint.BACK, Joint.HIP, Joint.ELBOW, Joint.SHOULDER, Joint.WRIST,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-core", "Seated belly breathing", Focus.MOBILITY,
        "Sit upright with both hands on your belly. Feel your belly expand as you breathe in. Slowly breathe out and let your middle soften.",
        Joint.BACK, Joint.HIP, Joint.ELBOW, Joint.SHOULDER, Joint.WRIST,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-glutes", "Seated hip hinges", Focus.MOBILITY,
        "Sit near the front of a firm chair, feet flat. Tip forward from your hips with a long back, then squeeze your seat to sit tall.",
        Joint.BACK, Joint.HIP, Joint.KNEE,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-glutes", "Seated glute stretch", Focus.MOBILITY,
        "Sit tall on a firm chair. Rest one ankle across the other thigh and lean forward slightly from your hips. Leave your knee relaxed. Switch halfway.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-quads", "Seated knee extensions", Focus.MOBILITY,
        "Sit back in a firm chair. Slowly straighten one knee, lower your foot and alternate legs without kicking.",
        Joint.HIP, Joint.KNEE,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-quads", "Standing thigh stretch", Focus.MOBILITY,
        "Hold a sturdy counter. Bend one knee and take that ankle with your free hand. Keep knees close and hips still. Switch halfway.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, Joint.SHOULDER, Joint.WRIST, Joint.ELBOW,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-hamstrings", "Standing heel curls", Focus.MOBILITY,
        "Hold a sturdy counter and stand tall. Bring one heel toward your seat, lower slowly and alternate legs.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, Joint.SHOULDER, Joint.WRIST, Joint.ELBOW,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-hamstrings", "Seated heel stretch", Focus.MOBILITY,
        "Sit near the front of a firm chair. Slide one heel forward with toes up. Tip forward at your hips until the back of your thigh feels a light stretch. Switch halfway.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-hips", "Step back taps", Focus.MOBILITY,
        "Stand tall and hold a counter. Tap one foot behind you without leaning forward, return and alternate feet.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, Joint.SHOULDER, Joint.WRIST, Joint.ELBOW,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-hips", "Split stance hip stretch", Focus.MOBILITY,
        "Hold a counter and step one foot back, heel lifted. Soften your front knee and gently tuck your hips until you feel the front of the back hip. Switch halfway.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, Joint.SHOULDER, Joint.WRIST, Joint.ELBOW,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-adductors", "Side weight shifts", Focus.MOBILITY,
        "Stand with feet wider than hips. Bend one knee a little as you shift toward it. Return to center and alternate sides.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-adductors", "Wide seated hip stretch", Focus.MOBILITY,
        "Sit on a firm chair with knees wide and feet flat under them. Lean forward slightly from your hips and breathe slowly. Let your knees stay open.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
    movement("warm-calves", "Seated heel lifts", Focus.MOBILITY,
        "Sit tall with feet flat under your knees. Keep the balls of both feet down, lift both heels and slowly lower.",
        Joint.KNEE, Joint.ANKLE, Joint.FOOT,
        timed = true, role = MovementRole.WARM_UP, beginnerFriendly = true),
    movement("cool-calves", "Bent knee calf stretch", Focus.MOBILITY,
        "Hold a counter with one foot behind you. Keep both heels down and bend both knees a little until you feel the lower calf stretch. Switch halfway.",
        Joint.BACK, Joint.HIP, Joint.KNEE, Joint.ANKLE, Joint.FOOT, Joint.SHOULDER, Joint.WRIST, Joint.ELBOW,
        timed = true, role = MovementRole.COOL_DOWN, beginnerFriendly = true),
)

internal val movements: List<Movement> =
    baseMovements + progressiveMovements + activeDrills + targetedMovements + alternativeMovements + homeGymMovements + mobilityDrills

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
    "warm-neck", "cool-neck" -> "Neck"
    "warm-traps", "cool-traps" -> "Traps & Shoulders"
    "warm-obliques", "cool-obliques" -> "Obliques & Core"
    "warm-lower-back", "cool-lower-back" -> "Lower Back & Hips"
    "warm-abductors", "cool-abductors" -> "Outer Hips & Glutes"
    "home-gym-rear-fly" -> "Rear Shoulders & Upper Back"
    "home-gym-front-lunge" -> "Quads, Glutes & Hips"
    "home-gym-paused-leg-extension" -> "Quads"
    "home-gym-alternating-leg-curl" -> "Hamstrings"
    "warm-chest", "cool-chest" -> "Chest & Shoulders"
    "warm-back", "cool-back" -> "Upper Back & Shoulders"
    "warm-lats", "cool-lats" -> "Lats & Shoulders"
    "warm-shoulders", "cool-shoulders" -> "Shoulders & Upper Back"
    "warm-biceps", "cool-biceps" -> "Biceps & Forearms"
    "warm-triceps", "cool-triceps" -> "Triceps & Shoulders"
    "warm-wrists", "cool-wrists" -> "Forearms & Wrists"
    "warm-core", "cool-core" -> "Core & Stability"
    "warm-glutes", "cool-glutes" -> "Glutes & Hips"
    "warm-quads", "cool-quads" -> "Quads & Knees"
    "warm-hamstrings", "cool-hamstrings" -> "Hamstrings & Hips"
    "warm-hips", "cool-hips" -> "Hip Flexors & Glutes"
    "warm-adductors", "cool-adductors" -> "Inner Thighs & Hips"
    "warm-calves", "cool-calves" -> "Calves & Ankles"
    "home-gym-paused-press" -> "Chest, Shoulders & Arms"
    "home-gym-butterfly-squeeze" -> "Chest & Shoulders"
    "home-gym-preacher-neutral-curl" -> "Biceps & Forearms"
    "home-gym-preacher-close-curl" -> "Biceps & Forearms"
    "home-gym-leg-squeeze" -> "Quads"
    "home-gym-slow-leg-curl" -> "Hamstrings"
    "home-gym-high-curl" -> "Biceps & Forearms"
    "home-gym-reverse-wrist-curl" -> "Forearms & Wrists"
    "home-gym-front-squat" -> "Glutes, Quads & Hips"
    "home-gym-split-squat" -> "Quads, Glutes & Hips"
    "home-gym-side-lunge" -> "Inner Thighs, Glutes & Quads"
    "home-gym-side-bend" -> "Core & Obliques"
    "home-gym-seated-crunch" -> "Core & Stability"
    "home-gym-high-chop" -> "Core & Obliques"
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
    "home-gym-lat-pulldown", "home-gym-close-grip-pulldown", "home-gym-underhand-pulldown", "home-gym-single-arm-pulldown", "home-gym-straight-arm-pulldown" ->
        "Lats & Upper Back"
    "home-gym-scapular-pulldown", "home-gym-seated-row", "home-gym-wide-row", "home-gym-underhand-row", "home-gym-high-row", "home-gym-single-arm-row", "home-gym-face-pull" -> "Upper Back & Posture"
    "home-gym-rope-pushdown", "home-gym-bar-pushdown", "home-gym-reverse-pushdown", "home-gym-overhead-extension" -> "Triceps"
    "home-gym-chest-press", "home-gym-single-arm-chest-press", "home-gym-butterfly", "home-gym-single-arm-butterfly" -> "Chest, Shoulders & Arms"
    "home-gym-preacher-curl", "home-gym-preacher-hammer-curl", "home-gym-preacher-reverse-curl", "home-gym-single-arm-preacher-curl", "home-gym-cable-curl", "home-gym-cable-hammer-curl", "home-gym-cable-reverse-curl", "home-gym-wrist-curl" -> "Biceps & Forearms"
    "home-gym-upright-row", "home-gym-front-raise", "home-gym-lateral-raise", "home-gym-cable-shrug" -> "Shoulders & Upper Back"
    "home-gym-leg-extension", "home-gym-single-leg-extension" -> "Quads"
    "home-gym-leg-curl" -> "Hamstrings"
    "home-gym-cable-rdl", "home-gym-pull-through" -> "Glutes, Hamstrings & Hips"
    "home-gym-cable-squat" -> "Glutes, Quads & Hips"
    "home-gym-cable-calf-raise" -> "Calves & Ankles"
    "home-gym-rope-crunch", "home-gym-pallof-press", "home-gym-wood-chop" -> "Core & Stability"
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
