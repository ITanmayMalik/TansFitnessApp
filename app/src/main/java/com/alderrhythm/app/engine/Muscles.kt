package com.alderrhythm.app.engine

import com.alderrhythm.app.catalog.ReferenceExercise
import com.alderrhythm.app.domain.Exercise
import com.alderrhythm.app.domain.SessionPlan
import com.alderrhythm.app.domain.TargetUnit
import com.alderrhythm.app.domain.Workout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Muscle regions matching [com.alderrhythm.app.ui.BodyRegion] one-to-one by enum name, [key] and [label].
 * [key] matches the exercise catalog names (assets/catalog/exercises.json.gzip) and BodyMap keys.
 */
internal enum class MuscleGroup(val key: String, val label: String) {
    NECK("neck", "Neck"),
    TRAPS("traps", "Traps"),
    SHOULDERS("shoulders", "Shoulders"),
    CHEST("chest", "Chest"),
    BICEPS("biceps", "Biceps"),
    TRICEPS("triceps", "Triceps"),
    FOREARMS("forearms", "Forearms"),
    ABDOMINALS("abdominals", "Abs"),
    OBLIQUES("obliques", "Obliques"),
    UPPER_BACK("middle back", "Upper back"),
    LATS("lats", "Lats"),
    LOWER_BACK("lower back", "Lower back"),
    ABDUCTORS("abductors", "Outer hips"),
    GLUTES("glutes", "Glutes"),
    ADDUCTORS("adductors", "Inner thighs"),
    QUADRICEPS("quadriceps", "Quads"),
    HAMSTRINGS("hamstrings", "Hamstrings"),
    CALVES("calves", "Calves"),
    ;

    companion object {
        private val aliases = mapOf(
            "delts" to SHOULDERS,
            "deltoids" to SHOULDERS,
            "abs" to ABDOMINALS,
            "core" to ABDOMINALS,
            "quads" to QUADRICEPS,
            "upper back" to UPPER_BACK,
            "rhomboids" to UPPER_BACK,
            "hips" to ABDUCTORS,
            "trapezius" to TRAPS,
            "pecs" to CHEST,
            "pectorals" to CHEST,
            "hams" to HAMSTRINGS,
            "latissimus dorsi" to LATS,
        )

        fun fromKey(key: String): MuscleGroup? {
            val name = key.trim().lowercase().replace('_', ' ').replace('-', ' ')
            return entries.firstOrNull {
                it.key == name || it.name.lowercase().replace('_', ' ') == name || it.label.lowercase() == name
            } ?: aliases[name]
        }
    }
}

/** Reference weekly effective sets used to scale body-map heat from 0 to 1. */
internal const val DEFAULT_WEEKLY_SET_TARGET = 10.0

/**
 * Primary and secondary muscles worked by an exercise or workout.
 * No muscle may appear in both [primary] and [secondary].
 */
internal data class MuscleTargets(
    val primary: Set<MuscleGroup>,
    val secondary: Set<MuscleGroup> = emptySet(),
) {
    val all: Set<MuscleGroup> get() = primary + secondary

    init {
        require(primary.none { it in secondary }) {
            "A muscle cannot be both primary and secondary: ${primary intersect secondary}"
        }
    }
}

/** Weekly training summary for a single [MuscleGroup]. */
internal data class MuscleWeeklyStats(
    val muscle: MuscleGroup,
    val primarySets: Int = 0,
    val secondarySets: Int = 0,
    val volumeGrams: Long = 0L,
    val lastTrainedAt: Long? = null,
    val exercises: List<Exercise> = emptyList(),
) {
    /** Effective weekly sets counting primary sets as 1.0 and secondary sets as 0.5. */
    val effectiveSets: Double get() = primarySets + secondarySets * 0.5

    /** Raw count of sets where this muscle was primary or secondary. */
    val totalSets: Int get() = primarySets + secondarySets
}

private fun m(primary: MuscleGroup, vararg secondary: MuscleGroup): MuscleTargets =
    MuscleTargets(setOf(primary), secondary.toSet())

private fun m(primary: Set<MuscleGroup>, vararg secondary: MuscleGroup): MuscleTargets =
    MuscleTargets(primary, secondary.toSet())

/**
 * Exact primary and secondary anatomy for every movement in [movements] (base, progressive,
 * active drills, targeted, alternatives, and all 42 Marcy home gym stations).
 */
private val coachedMuscles: Map<String, MuscleTargets> = mapOf(
    // baseMovements (23)
    "warmup-march" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS, MuscleGroup.SHOULDERS,
    ),
    "goblet-stand" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.ABDOMINALS, MuscleGroup.UPPER_BACK,
    ),
    "dumbbell-stand" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.FOREARMS, MuscleGroup.ABDOMINALS,
    ),
    "chair-stand" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES,
    ),
    "glute-bridge" to m(
        MuscleGroup.GLUTES,
        MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.ABDOMINALS,
    ),
    "dumbbell-bench" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
    "dumbbell-floor" to m(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS, MuscleGroup.OBLIQUES),
    "wall-press" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "incline-push" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "band-pull" to m(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRAPS),
    "band-row" to m(MuscleGroup.UPPER_BACK, MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.SHOULDERS),
    "dumbbell-row" to m(
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.SHOULDERS, MuscleGroup.FOREARMS,
    ),
    "barbell-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "tandem" to m(MuscleGroup.ABDUCTORS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ABDOMINALS),
    "bike" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "walk" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "cooldown-stretch" to m(setOf(MuscleGroup.CALVES, MuscleGroup.CHEST), MuscleGroup.SHOULDERS),
    "reverse-lunge" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS,
    ),
    "dumbbell-rdl" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK, MuscleGroup.FOREARMS),
    "overhead-press" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.TRAPS, MuscleGroup.ABDOMINALS),
    "band-press" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "one-arm-standing-row" to m(
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.SHOULDERS, MuscleGroup.FOREARMS,
    ),
    "single-leg-reach" to m(MuscleGroup.ABDUCTORS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ABDOMINALS),

    // progressiveMovements (14)
    "bodyweight-squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDOMINALS,
    ),
    "dumbbell-goblet-squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.ABDOMINALS, MuscleGroup.UPPER_BACK,
    ),
    "kettlebell-goblet-squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.ABDOMINALS, MuscleGroup.UPPER_BACK,
    ),
    "split-squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS,
    ),
    "single-leg-bridge" to m(
        MuscleGroup.GLUTES,
        MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.ABDUCTORS, MuscleGroup.ABDOMINALS,
    ),
    "hip-thrust" to m(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.QUADRICEPS),
    "barbell-deadlift" to m(
        MuscleGroup.HAMSTRINGS,
        MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK, MuscleGroup.QUADRICEPS, MuscleGroup.TRAPS, MuscleGroup.FOREARMS,
    ),
    "pushup" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "standing-press" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.TRAPS, MuscleGroup.ABDOMINALS),
    "barbell-bench" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
    "dumbbell-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "superman" to m(
        MuscleGroup.LOWER_BACK,
        MuscleGroup.GLUTES, MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.HAMSTRINGS,
    ),
    "plank" to m(
        MuscleGroup.ABDOMINALS,
        MuscleGroup.OBLIQUES, MuscleGroup.SHOULDERS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK,
    ),
    "bird-dog" to m(
        MuscleGroup.LOWER_BACK,
        MuscleGroup.ABDOMINALS, MuscleGroup.GLUTES, MuscleGroup.SHOULDERS, MuscleGroup.OBLIQUES,
    ),

    // activeDrills (4)
    "arm-circles" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS),
    "standing-calf-raise" to m(MuscleGroup.CALVES),
    "prone-w" to m(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRAPS, MuscleGroup.LOWER_BACK),
    "standing-ankle-rock" to m(MuscleGroup.CALVES),

    // targetedMovements (7)
    "bulgarian-split-squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.ABDUCTORS, MuscleGroup.CALVES, MuscleGroup.FOREARMS,
    ),
    "dumbbell-lateral-raise" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRAPS),
    "dumbbell-triceps-extension" to m(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
    "dumbbell-reverse-fly" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS, MuscleGroup.LOWER_BACK),
    "hammer-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "side-plank" to m(
        MuscleGroup.OBLIQUES,
        MuscleGroup.ABDOMINALS, MuscleGroup.ABDUCTORS, MuscleGroup.SHOULDERS, MuscleGroup.LOWER_BACK,
    ),
    "dead-bug" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES, MuscleGroup.QUADRICEPS),

    // alternativeMovements (25)
    "knee-pushup" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "close-wall-press" to m(MuscleGroup.TRICEPS, MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "wall-shoulder-tap" to m(
        MuscleGroup.SHOULDERS,
        MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES,
    ),
    "prone-y" to m(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRAPS, MuscleGroup.LOWER_BACK),
    "prone-t" to m(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRAPS, MuscleGroup.LOWER_BACK),
    "wall-angel" to m(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRAPS),
    "shoulder-blade-squeeze" to m(MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS, MuscleGroup.SHOULDERS),
    "wall-sit" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CALVES),
    "clamshell" to m(MuscleGroup.ABDUCTORS, MuscleGroup.GLUTES),
    "toe-taps" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "heel-slide" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "knee-plank" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES, MuscleGroup.SHOULDERS, MuscleGroup.GLUTES),
    "knee-side-plank" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS, MuscleGroup.ABDUCTORS, MuscleGroup.SHOULDERS),
    "heel-toe-walk" to m(MuscleGroup.ABDUCTORS, MuscleGroup.CALVES, MuscleGroup.GLUTES, MuscleGroup.ABDOMINALS),
    "standing-back-leg" to m(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.ABDUCTORS),
    "standing-knee-lift" to m(
        MuscleGroup.ABDUCTORS,
        MuscleGroup.QUADRICEPS, MuscleGroup.ABDOMINALS, MuscleGroup.GLUTES, MuscleGroup.CALVES,
    ),
    "step-touch" to m(
        MuscleGroup.ABDUCTORS,
        MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ADDUCTORS,
    ),
    "low-impact-jack" to m(MuscleGroup.QUADRICEPS, MuscleGroup.SHOULDERS, MuscleGroup.ABDUCTORS, MuscleGroup.CALVES),
    "open-book" to m(MuscleGroup.UPPER_BACK, MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.OBLIQUES),
    "leg-swing" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS, MuscleGroup.ABDUCTORS),
    // Works the shins, which have no muscle group here, so it counts towards none.
    "toe-raise" to MuscleTargets(emptySet()),
    "heel-dig" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.QUADRICEPS),
    "shoulder-roll" to m(MuscleGroup.TRAPS, MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK),
    "pelvic-tilt" to m(MuscleGroup.LOWER_BACK, MuscleGroup.ABDOMINALS, MuscleGroup.GLUTES),
    "neck-turn" to m(MuscleGroup.NECK, MuscleGroup.TRAPS),

    // Home gym
    "home-gym-rear-fly" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS),
    "home-gym-front-lunge" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "home-gym-paused-leg-extension" to m(MuscleGroup.QUADRICEPS),
    "home-gym-alternating-leg-curl" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.GLUTES),
    "home-gym-paused-press" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
    "home-gym-butterfly-squeeze" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "home-gym-preacher-neutral-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-preacher-close-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-leg-squeeze" to m(MuscleGroup.QUADRICEPS),
    "home-gym-slow-leg-curl" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.GLUTES),
    "home-gym-high-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS, MuscleGroup.SHOULDERS),
    "home-gym-reverse-wrist-curl" to m(MuscleGroup.FOREARMS),
    "home-gym-front-squat" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.ABDOMINALS),
    "home-gym-split-squat" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "home-gym-side-lunge" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.ADDUCTORS),
    "home-gym-side-bend" to m(MuscleGroup.OBLIQUES, MuscleGroup.LOWER_BACK),
    "home-gym-seated-crunch" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "home-gym-high-chop" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS, MuscleGroup.SHOULDERS, MuscleGroup.GLUTES),
    "home-gym-lat-pulldown" to m(
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.SHOULDERS, MuscleGroup.FOREARMS,
    ),
    "home-gym-close-grip-pulldown" to m(MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-underhand-pulldown" to m(MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.UPPER_BACK, MuscleGroup.FOREARMS),
    "home-gym-single-arm-pulldown" to m(
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.OBLIQUES, MuscleGroup.FOREARMS,
    ),
    "home-gym-scapular-pulldown" to m(MuscleGroup.UPPER_BACK, MuscleGroup.LATS, MuscleGroup.TRAPS, MuscleGroup.FOREARMS),
    "home-gym-straight-arm-pulldown" to m(
        MuscleGroup.LATS,
        MuscleGroup.TRICEPS, MuscleGroup.UPPER_BACK, MuscleGroup.ABDOMINALS,
    ),
    "home-gym-face-pull" to m(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRAPS, MuscleGroup.BICEPS),
    "home-gym-rope-pushdown" to m(MuscleGroup.TRICEPS, MuscleGroup.FOREARMS),
    "home-gym-bar-pushdown" to m(MuscleGroup.TRICEPS, MuscleGroup.FOREARMS),
    "home-gym-reverse-pushdown" to m(MuscleGroup.TRICEPS, MuscleGroup.FOREARMS),
    "home-gym-overhead-extension" to m(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS, MuscleGroup.ABDOMINALS),
    "home-gym-rope-crunch" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "home-gym-chest-press" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
    "home-gym-single-arm-chest-press" to m(
        MuscleGroup.CHEST,
        MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.OBLIQUES,
    ),
    "home-gym-butterfly" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "home-gym-single-arm-butterfly" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.OBLIQUES),
    "home-gym-preacher-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-preacher-hammer-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-preacher-reverse-curl" to m(MuscleGroup.FOREARMS, MuscleGroup.BICEPS),
    "home-gym-single-arm-preacher-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-leg-extension" to m(MuscleGroup.QUADRICEPS),
    "home-gym-single-leg-extension" to m(MuscleGroup.QUADRICEPS),
    "home-gym-leg-curl" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.GLUTES),
    "home-gym-seated-row" to m(
        MuscleGroup.UPPER_BACK,
        MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.SHOULDERS, MuscleGroup.FOREARMS,
    ),
    "home-gym-wide-row" to m(
        MuscleGroup.UPPER_BACK,
        MuscleGroup.SHOULDERS, MuscleGroup.LATS, MuscleGroup.TRAPS, MuscleGroup.BICEPS,
    ),
    "home-gym-underhand-row" to m(MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-high-row" to m(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRAPS, MuscleGroup.BICEPS),
    "home-gym-single-arm-row" to m(
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.OBLIQUES, MuscleGroup.FOREARMS,
    ),
    "home-gym-cable-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-cable-hammer-curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "home-gym-cable-reverse-curl" to m(MuscleGroup.FOREARMS, MuscleGroup.BICEPS),
    "home-gym-wrist-curl" to m(MuscleGroup.FOREARMS),
    "home-gym-upright-row" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRAPS, MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS),
    "home-gym-front-raise" to m(MuscleGroup.SHOULDERS, MuscleGroup.CHEST, MuscleGroup.TRAPS),
    "home-gym-lateral-raise" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRAPS),
    "home-gym-cable-shrug" to m(MuscleGroup.TRAPS, MuscleGroup.FOREARMS, MuscleGroup.UPPER_BACK),
    "home-gym-cable-rdl" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK, MuscleGroup.FOREARMS),
    "home-gym-pull-through" to m(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK),
    "home-gym-cable-squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.ABDOMINALS, MuscleGroup.FOREARMS,
    ),
    "home-gym-cable-calf-raise" to m(MuscleGroup.CALVES, MuscleGroup.FOREARMS),
    "home-gym-pallof-press" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS, MuscleGroup.SHOULDERS, MuscleGroup.CHEST),
    "home-gym-wood-chop" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS, MuscleGroup.SHOULDERS, MuscleGroup.GLUTES),
) + mobilityMuscles()

private fun mobilityMuscles(): Map<String, MuscleTargets> = mapOf(
    "neck" to m(MuscleGroup.NECK, MuscleGroup.TRAPS),
    "traps" to m(MuscleGroup.TRAPS, MuscleGroup.SHOULDERS),
    "obliques" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS),
    "lower-back" to m(MuscleGroup.LOWER_BACK, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
    "abductors" to m(MuscleGroup.ABDUCTORS, MuscleGroup.GLUTES),
    "chest" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "back" to m(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRAPS),
    "lats" to m(MuscleGroup.LATS, MuscleGroup.SHOULDERS),
    "shoulders" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK),
    "biceps" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "triceps" to m(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
    "wrists" to m(MuscleGroup.FOREARMS),
    "core" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "glutes" to m(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
    "quads" to m(MuscleGroup.QUADRICEPS),
    "hamstrings" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "hips" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
    "adductors" to m(MuscleGroup.ADDUCTORS, MuscleGroup.GLUTES),
    "calves" to m(MuscleGroup.CALVES),
).flatMap { (group, targets) ->
    listOf("warm-$group" to targets, "cool-$group" to targets)
}.toMap()

/**
 * Exact primary and secondary anatomy for all 152 entries in the bundled ReferenceCatalog
 * (also covers every reference-backed entry in extraCoolDownMovements, extraEquipmentMovements,
 * and extraSwapMovements).
 */
private val referenceMuscles: Map<String, MuscleTargets> = mapOf(
    "90_90_Hamstring" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK),
    "Ab_Roller" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES, MuscleGroup.SHOULDERS, MuscleGroup.LATS),
    "Adductor_Groin" to m(MuscleGroup.ADDUCTORS),
    "Air_Bike" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS, MuscleGroup.QUADRICEPS),
    "Alternate_Heel_Touchers" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS),
    "Ankle_Circles" to m(MuscleGroup.CALVES),
    "Arnold_Dumbbell_Press" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.TRAPS, MuscleGroup.ABDOMINALS),
    "Back_Flyes_-_With_Bands" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS),
    "Ball_Leg_Curl" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.LOWER_BACK),
    "Band_Good_Morning" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK),
    "Band_Hip_Adductions" to m(MuscleGroup.ADDUCTORS),
    "Band_Skull_Crusher" to m(MuscleGroup.TRICEPS, MuscleGroup.FOREARMS),
    "Barbell_Hip_Thrust" to m(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.QUADRICEPS),
    "Barbell_Incline_Bench_Press_-_Medium_Grip" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
    "Barbell_Lunge" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS, MuscleGroup.FOREARMS,
    ),
    "Barbell_Seated_Calf_Raise" to m(MuscleGroup.CALVES),
    "Barbell_Shrug" to m(MuscleGroup.TRAPS, MuscleGroup.FOREARMS, MuscleGroup.UPPER_BACK),
    "Barbell_Squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.ADDUCTORS, MuscleGroup.ABDOMINALS,
    ),
    "Barbell_Squat_To_A_Bench" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.ABDOMINALS,
    ),
    "Barbell_Step_Ups" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS, MuscleGroup.FOREARMS,
    ),
    "Bent-Knee_Hip_Raise" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "Bent_Over_Barbell_Row" to m(
        MuscleGroup.UPPER_BACK,
        MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.LOWER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.FOREARMS,
    ),
    "Bent_Over_Two-Dumbbell_Row" to m(
        MuscleGroup.UPPER_BACK,
        MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.LOWER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.FOREARMS,
    ),
    "Bent_Over_Two-Dumbbell_Row_With_Palms_In" to m(
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.LOWER_BACK, MuscleGroup.FOREARMS,
    ),
    "Bodyweight_Walking_Lunge" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS,
    ),
    "Burpees" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.GLUTES, MuscleGroup.ABDOMINALS, MuscleGroup.CALVES,
    ),
    "Butt_Kicks" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS),
    "Calf_Raises_-_With_Bands" to m(MuscleGroup.CALVES),
    "Calf_Stretch_Hands_Against_Wall" to m(MuscleGroup.CALVES),
    "Cat_Stretch" to m(MuscleGroup.LOWER_BACK, MuscleGroup.UPPER_BACK, MuscleGroup.NECK),
    "Chest_And_Front_Of_Shoulder_Stretch" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "Childs_Pose" to m(MuscleGroup.LOWER_BACK, MuscleGroup.LATS, MuscleGroup.SHOULDERS, MuscleGroup.GLUTES),
    "Chin-Up" to m(MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.UPPER_BACK, MuscleGroup.FOREARMS),
    "Close-Grip_Barbell_Bench_Press" to m(MuscleGroup.TRICEPS, MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "Close-Grip_Dumbbell_Press" to m(MuscleGroup.TRICEPS, MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "Close-Grip_Standing_Barbell_Curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "Concentration_Curls" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "Cross-Body_Crunch" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS),
    "Cross_Over_-_With_Bands" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "Crunch_-_Hands_Overhead" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "Crunches" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "Decline_Barbell_Bench_Press" to m(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
    "Decline_Dumbbell_Bench_Press" to m(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
    "Decline_Push-Up" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "Dumbbell_Bench_Press_with_Neutral_Grip" to m(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
    "Dumbbell_Flyes" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "Dumbbell_Incline_Row" to m(
        MuscleGroup.UPPER_BACK,
        MuscleGroup.LATS, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.FOREARMS,
    ),
    "Dumbbell_Lunges" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS, MuscleGroup.FOREARMS,
    ),
    "Dumbbell_Lying_Pronation" to m(MuscleGroup.FOREARMS),
    "Dumbbell_Lying_Supination" to m(MuscleGroup.FOREARMS),
    "Dumbbell_Seated_One-Leg_Calf_Raise" to m(MuscleGroup.CALVES),
    "Dumbbell_Shrug" to m(MuscleGroup.TRAPS, MuscleGroup.FOREARMS, MuscleGroup.UPPER_BACK),
    "Dumbbell_Side_Bend" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS, MuscleGroup.FOREARMS),
    "Dumbbell_Squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.FOREARMS, MuscleGroup.ABDOMINALS,
    ),
    "Dumbbell_Step_Ups" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS, MuscleGroup.FOREARMS,
    ),
    "EZ-Bar_Curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "Elliptical_Trainer" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "Exercise_Ball_Crunch" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "Exercise_Ball_Pull-In" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES, MuscleGroup.SHOULDERS),
    "External_Rotation" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK),
    "External_Rotation_with_Band" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK),
    "Flutter_Kicks" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES, MuscleGroup.QUADRICEPS),
    "Front_Barbell_Squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.UPPER_BACK, MuscleGroup.ABDOMINALS,
    ),
    "Front_Dumbbell_Raise" to m(MuscleGroup.SHOULDERS, MuscleGroup.CHEST, MuscleGroup.TRAPS),
    "Front_Squats_With_Two_Kettlebells" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.UPPER_BACK, MuscleGroup.ABDOMINALS,
    ),
    "Glute_Kickback" to m(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK),
    "Good_Morning" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK),
    "Hammer_Grip_Incline_DB_Bench_Press" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
    "Hamstring_Stretch" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK),
    "Hanging_Leg_Raise" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES, MuscleGroup.FOREARMS),
    "High_Knees" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ABDOMINALS),
    "Hip_Extension_with_Bands" to m(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK),
    "Hip_Flexion_with_Band" to m(MuscleGroup.QUADRICEPS, MuscleGroup.ABDOMINALS),
    "Inchworm" to m(
        MuscleGroup.HAMSTRINGS,
        MuscleGroup.ABDOMINALS, MuscleGroup.SHOULDERS, MuscleGroup.CHEST, MuscleGroup.CALVES,
    ),
    "Incline_Dumbbell_Curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "Incline_Dumbbell_Flyes" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "Incline_Dumbbell_Press" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
    "Incline_Hammer_Curls" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "Incline_Push-Up_Close-Grip" to m(MuscleGroup.TRICEPS, MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.ABDOMINALS),
    "Incline_Push-Up_Wide" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "Internal_Rotation_with_Band" to m(MuscleGroup.SHOULDERS, MuscleGroup.CHEST),
    "Jumping_Jacks" to m(
        MuscleGroup.CALVES,
        MuscleGroup.ABDUCTORS, MuscleGroup.ADDUCTORS, MuscleGroup.SHOULDERS, MuscleGroup.QUADRICEPS,
    ),
    "Kettlebell_Halo" to m(
        MuscleGroup.SHOULDERS,
        MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS, MuscleGroup.ABDOMINALS, MuscleGroup.TRICEPS,
    ),
    "Kettlebell_One-Legged_Deadlift" to m(
        MuscleGroup.HAMSTRINGS,
        MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK, MuscleGroup.ABDUCTORS, MuscleGroup.FOREARMS,
    ),
    "Kettlebell_Overhead_Triceps_Extension" to m(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
    "Kettlebell_Sumo_High_Pull" to m(
        MuscleGroup.GLUTES,
        MuscleGroup.HAMSTRINGS, MuscleGroup.QUADRICEPS, MuscleGroup.TRAPS, MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK,
    ),
    "Kettlebell_Thruster" to m(
        setOf(MuscleGroup.QUADRICEPS, MuscleGroup.SHOULDERS),
        MuscleGroup.GLUTES, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS,
    ),
    "Kettlebell_Turkish_Get-Up_Lunge_style" to m(
        MuscleGroup.SHOULDERS,
        MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES, MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS, MuscleGroup.HAMSTRINGS,
    ),
    "Kettlebell_Windmill" to m(
        MuscleGroup.OBLIQUES,
        MuscleGroup.SHOULDERS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK,
    ),
    "Kneeling_Forearm_Stretch" to m(MuscleGroup.FOREARMS),
    "Kneeling_Hip_Flexor" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.ABDOMINALS),
    "Lateral_Raise_-_With_Bands" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRAPS),
    "Lying_Dumbbell_Tricep_Extension" to m(MuscleGroup.TRICEPS, MuscleGroup.FOREARMS),
    "Lying_Glute" to m(MuscleGroup.GLUTES, MuscleGroup.ABDUCTORS, MuscleGroup.LOWER_BACK),
    "Lying_Triceps_Press" to m(MuscleGroup.TRICEPS, MuscleGroup.FOREARMS),
    "Medicine_Ball_Chest_Pass" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "Monster_Walk" to m(MuscleGroup.ABDUCTORS, MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS),
    "Mountain_Climbers" to m(MuscleGroup.ABDOMINALS, MuscleGroup.SHOULDERS, MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
    "Narrow_Stance_Squats" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "On_Your_Side_Quad_Stretch" to m(MuscleGroup.QUADRICEPS),
    "One-Arm_Kettlebell_Floor_Press" to m(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS, MuscleGroup.OBLIQUES),
    "One-Arm_Kettlebell_Row" to m(
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.OBLIQUES, MuscleGroup.FOREARMS,
    ),
    "One-Arm_Kettlebell_Swings" to m(
        MuscleGroup.GLUTES,
        MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.OBLIQUES, MuscleGroup.FOREARMS,
    ),
    "One-Arm_Side_Laterals" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRAPS),
    "One_Arm_Dumbbell_Bench_Press" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.OBLIQUES),
    "One_Knee_To_Chest" to m(MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK, MuscleGroup.HAMSTRINGS),
    "Overhead_Slam" to m(MuscleGroup.LATS, MuscleGroup.ABDOMINALS, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.GLUTES),
    "Physioball_Hip_Bridge" to m(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK, MuscleGroup.ABDOMINALS),
    "Pullups" to m(MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "Push-Up_Wide" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "Push-Ups_-_Close_Triceps_Position" to m(MuscleGroup.TRICEPS, MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    "Push_Up_to_Side_Plank" to m(
        setOf(MuscleGroup.CHEST, MuscleGroup.OBLIQUES),
        MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS,
    ),
    "Recumbent_Bike" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "Reverse_Barbell_Curl" to m(MuscleGroup.FOREARMS, MuscleGroup.BICEPS),
    "Reverse_Crunch" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES),
    "Reverse_Grip_Bent-Over_Rows" to m(
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.LOWER_BACK, MuscleGroup.FOREARMS,
    ),
    "Romanian_Deadlift" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK, MuscleGroup.FOREARMS),
    "Rope_Jumping" to m(
        MuscleGroup.CALVES,
        MuscleGroup.QUADRICEPS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS, MuscleGroup.FOREARMS,
    ),
    "Rowing_Stationary" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.LOWER_BACK,
    ),
    "Running_Treadmill" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "Russian_Twist" to m(MuscleGroup.OBLIQUES, MuscleGroup.ABDOMINALS),
    "Scapular_Pull-Up" to m(MuscleGroup.UPPER_BACK, MuscleGroup.LATS, MuscleGroup.TRAPS, MuscleGroup.FOREARMS),
    "Seated_Band_Hamstring_Curl" to m(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "Seated_Bent-Over_Rear_Delt_Raise" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS),
    "Seated_Dumbbell_Curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
    "Seated_Leg_Tucks" to m(MuscleGroup.ABDOMINALS, MuscleGroup.OBLIQUES, MuscleGroup.QUADRICEPS),
    "Seated_Side_Lateral_Raise" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRAPS),
    "Shadow_Boxing" to m(
        MuscleGroup.SHOULDERS,
        MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.OBLIQUES, MuscleGroup.CALVES,
    ),
    "Shoulder_Press_-_With_Bands" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.TRAPS),
    "Shoulder_Stretch" to m(MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK),
    "Side_Leg_Raises" to m(MuscleGroup.ABDUCTORS, MuscleGroup.GLUTES),
    "Side_Neck_Stretch" to m(MuscleGroup.NECK, MuscleGroup.TRAPS),
    "Split_Squat_with_Dumbbells" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS, MuscleGroup.FOREARMS,
    ),
    "Squats_-_With_Bands" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.ABDOMINALS,
    ),
    "Standing_Biceps_Stretch" to m(MuscleGroup.BICEPS, MuscleGroup.SHOULDERS, MuscleGroup.CHEST),
    "Standing_Hip_Circles" to m(MuscleGroup.ABDUCTORS, MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS),
    "Standing_Lateral_Stretch" to m(MuscleGroup.OBLIQUES, MuscleGroup.LATS),
    "Standing_Military_Press" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.TRAPS, MuscleGroup.ABDOMINALS),
    "Standing_Overhead_Barbell_Triceps_Extension" to m(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS, MuscleGroup.ABDOMINALS),
    "Standing_Palms-In_Dumbbell_Press" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.TRAPS, MuscleGroup.ABDOMINALS),
    "Step-up_with_Knee_Raise" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABDUCTORS, MuscleGroup.ABDOMINALS,
    ),
    "Straight-Arm_Dumbbell_Pullover" to m(MuscleGroup.LATS, MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.ABDOMINALS),
    "Sumo_Deadlift" to m(
        MuscleGroup.GLUTES,
        MuscleGroup.ADDUCTORS, MuscleGroup.HAMSTRINGS, MuscleGroup.QUADRICEPS, MuscleGroup.LOWER_BACK, MuscleGroup.TRAPS, MuscleGroup.FOREARMS,
    ),
    "Tricep_Dumbbell_Kickback" to m(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
    "Triceps_Stretch" to m(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS, MuscleGroup.LATS),
    "Two-Arm_Kettlebell_Military_Press" to m(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.TRAPS, MuscleGroup.ABDOMINALS),
    "Upper_Back_Stretch" to m(MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS, MuscleGroup.SHOULDERS),
    "Walking_Treadmill" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
    "Wide_Stance_Barbell_Squat" to m(
        MuscleGroup.QUADRICEPS,
        MuscleGroup.GLUTES, MuscleGroup.ADDUCTORS, MuscleGroup.HAMSTRINGS, MuscleGroup.LOWER_BACK,
    ),
    "Worlds_Greatest_Stretch" to m(
        MuscleGroup.GLUTES,
        MuscleGroup.HAMSTRINGS, MuscleGroup.QUADRICEPS, MuscleGroup.UPPER_BACK, MuscleGroup.CHEST, MuscleGroup.SHOULDERS,
    ),
    "Wrist_Circles" to m(MuscleGroup.FOREARMS),
    "Zottman_Curl" to m(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
)

/** Gym-only and retired historical IDs from [HomeTraining] so older saved workouts still resolve cleanly. */
private val legacyMuscles: Map<String, MuscleTargets> = mapOf(
    "leg-press" to m(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
    "machine-press" to m(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
    "machine-row" to m(MuscleGroup.UPPER_BACK, MuscleGroup.LATS, MuscleGroup.BICEPS),
    "warmup-rolls" to m(MuscleGroup.TRAPS, MuscleGroup.SHOULDERS),
    "seated-knee" to m(MuscleGroup.QUADRICEPS),
    "seated-heel" to m(MuscleGroup.CALVES),
    "scapular-set" to m(MuscleGroup.UPPER_BACK, MuscleGroup.TRAPS),
    "seated-balance" to m(MuscleGroup.ABDOMINALS, MuscleGroup.LOWER_BACK),
    "ankle-mobility" to m(MuscleGroup.CALVES),
    "hand-mobility" to m(MuscleGroup.FOREARMS),
    "breath" to m(MuscleGroup.ABDOMINALS),
    "seated-march" to m(MuscleGroup.QUADRICEPS, MuscleGroup.ABDOMINALS),
)

/**
 * Primary and secondary muscles for [exerciseId], or null when the ID is unknown.
 * Deliberately returns null instead of guessing so tests catch unmapped exercises.
 */
internal fun musclesFor(exerciseId: String): MuscleTargets? =
    coachedMuscles[exerciseId]
        ?: referenceMuscles[exerciseId]
        ?: coachedMuscles[exercisePreferenceId(exerciseId)]
        ?: legacyMuscles[exerciseId]

internal fun musclesFor(exercise: Exercise): MuscleTargets? = musclesFor(exercise.id)

/**
 * Primary and secondary muscles for a [ReferenceExercise], preferring the curated mapping
 * and falling back to its catalog muscle keys if a new entry is added later.
 */
internal fun musclesFor(exercise: ReferenceExercise): MuscleTargets {
    musclesFor(exercise.id)?.let { return it }
    val primary = exercise.primaryMuscles.mapNotNullTo(linkedSetOf(), MuscleGroup::fromKey)
    val secondary = exercise.secondaryMuscles.mapNotNullTo(linkedSetOf(), MuscleGroup::fromKey)
    secondary.removeAll(primary)
    return MuscleTargets(primary, secondary)
}

private fun isWarmUpOrCoolDown(exerciseId: String): Boolean {
    val role = plannableMovementById(exerciseId)?.role
    return role == MovementRole.WARM_UP || role == MovementRole.COOL_DOWN
}

/**
 * Aggregated muscles for a collection of exercise IDs.
 * Warm-ups and cool-downs are excluded by default unless the list contains only warm-ups/cool-downs.
 */
internal fun musclesForExercises(
    exerciseIds: Iterable<String>,
    includeWarmUpAndCoolDown: Boolean = false,
): MuscleTargets {
    val allIds = exerciseIds.toList()
    val filtered = if (includeWarmUpAndCoolDown) allIds else allIds.filterNot(::isWarmUpOrCoolDown)
    val ids = filtered.ifEmpty { allIds }
    val primary = LinkedHashSet<MuscleGroup>()
    val secondary = LinkedHashSet<MuscleGroup>()
    for (id in ids) {
        val targets = musclesFor(id) ?: continue
        primary += targets.primary
        secondary += targets.secondary
    }
    secondary.removeAll(primary)
    return MuscleTargets(primary, secondary)
}

internal fun SessionPlan.muscles(includeWarmUpAndCoolDown: Boolean = false): MuscleTargets =
    musclesForExercises(exercises.map { it.exercise.id }, includeWarmUpAndCoolDown)

internal fun GuidedQuickWorkout.muscles(includeWarmUpAndCoolDown: Boolean = false): MuscleTargets {
    val ids = if (slots.isNotEmpty()) slots.mapNotNull { it.firstOrNull() } else exerciseIds
    return musclesForExercises(ids, includeWarmUpAndCoolDown)
}

internal fun Workout.muscles(includeWarmUpAndCoolDown: Boolean = false): MuscleTargets {
    val ids = if (sets.isNotEmpty()) {
        sets.map { it.exercise.id }
    } else {
        plan.exercises.filterIndexed { index, _ -> index !in skippedSlots }.map { it.exercise.id }
    }
    return musclesForExercises(ids, includeWarmUpAndCoolDown)
}

/** Body-map intensity values for highlighting a workout's or exercise's primary and secondary muscles. */
internal fun MuscleTargets.toBodyMapIntensity(): Map<String, Float> = buildMap {
    for (muscle in secondary) put(muscle.key, 0.45f)
    for (muscle in primary) put(muscle.key, 1.0f)
}

/** True when [exerciseId] has at least one primary muscle and every primary muscle is in [chosen]. */
internal fun trainsOnlyPrimaryMuscles(exerciseId: String, chosen: Set<MuscleGroup>): Boolean {
    if (chosen.isEmpty()) return false
    val primary = musclesFor(exerciseId)?.primary ?: return false
    return primary.isNotEmpty() && primary.all { it in chosen }
}

/** True when a warm-up or cool-down touches at least one of the [chosen] muscles. */
internal fun matchesWarmUpOrCoolDownMuscles(exerciseId: String, chosen: Set<MuscleGroup>): Boolean {
    if (chosen.isEmpty()) return false
    return musclesFor(exerciseId)?.all?.any { it in chosen } == true
}

private class MutableMuscleAccumulator {
    var primarySets: Int = 0
    var secondarySets: Int = 0
    var volumeGrams: Long = 0L
    var lastTrainedAt: Long? = null
    val primaryExercises = LinkedHashMap<String, Exercise>()
    val secondaryExercises = LinkedHashMap<String, Exercise>()
}

/**
 * Per-muscle weekly statistics from finished workouts in [history].
 * Weekly counts, volume and exercise lists include only sets within [windowDays] ending on [today],
 * while [MuscleWeeklyStats.lastTrainedAt] reflects the most recent finished set across all history.
 * Volume counts direct loaded rep sets (grams * pieces * reps) for primary muscles.
 */
internal fun weeklyMuscleStats(
    history: List<Workout>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    windowDays: Int = 7,
    includeWarmUpAndCoolDown: Boolean = false,
): Map<MuscleGroup, MuscleWeeklyStats> {
    val startDate = today.minusDays((windowDays.coerceAtLeast(1) - 1).toLong())
    val accumulators = MuscleGroup.entries.associateWithTo(LinkedHashMap()) { MutableMuscleAccumulator() }

    val finished = history
        .asSequence()
        .filter { it.finishedAt != null && it.sets.isNotEmpty() }
        .sortedByDescending { it.finishedAt ?: 0L }

    for (workout in finished) {
        val finishedAt = workout.finishedAt ?: continue
        val orderedSets = workout.sets.sortedByDescending { it.loggedAt }
        for (set in orderedSets) {
            if (!includeWarmUpAndCoolDown && isWarmUpOrCoolDown(set.exercise.id)) continue
            val targets = musclesFor(set.exercise.id) ?: continue
            val timestamp = set.loggedAt.takeIf { it > 0L } ?: finishedAt
            for (muscle in targets.all) {
                val acc = accumulators.getValue(muscle)
                acc.lastTrainedAt = maxOf(acc.lastTrainedAt ?: Long.MIN_VALUE, timestamp)
            }
            val setDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
            if (setDate.isBefore(startDate) || setDate.isAfter(today)) continue
            val grams = set.load.grams
            val setVolume = if (
                set.exercise.targetUnit == TargetUnit.REPS &&
                grams != null && grams > 0 &&
                set.amount > 0
            ) {
                grams.toLong() * set.load.pieces.coerceAtLeast(1) * set.amount.toLong()
            } else {
                0L
            }
            for (muscle in targets.primary) {
                val acc = accumulators.getValue(muscle)
                acc.primarySets += 1
                acc.volumeGrams += setVolume
                acc.primaryExercises.putIfAbsent(set.exercise.id, set.exercise)
            }
            for (muscle in targets.secondary) {
                val acc = accumulators.getValue(muscle)
                acc.secondarySets += 1
                acc.secondaryExercises.putIfAbsent(set.exercise.id, set.exercise)
            }
        }
    }

    return accumulators.mapValuesTo(LinkedHashMap()) { (muscle, acc) ->
        val exercises = acc.primaryExercises.values.toList() +
            acc.secondaryExercises.filterKeys { it !in acc.primaryExercises }.values
        MuscleWeeklyStats(
            muscle = muscle,
            primarySets = acc.primarySets,
            secondarySets = acc.secondarySets,
            volumeGrams = acc.volumeGrams,
            lastTrainedAt = acc.lastTrainedAt,
            exercises = exercises,
        )
    }
}

/** Effective weekly sets per muscle (primary = 1.0, secondary = 0.5), omitting untrained muscles. */
internal fun weeklySetsPerMuscle(
    history: List<Workout>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    windowDays: Int = 7,
    includeWarmUpAndCoolDown: Boolean = false,
): Map<MuscleGroup, Double> = weeklyMuscleStats(
    history = history,
    today = today,
    zone = zone,
    windowDays = windowDays,
    includeWarmUpAndCoolDown = includeWarmUpAndCoolDown,
).mapNotNull { (muscle, stats) ->
    stats.effectiveSets.takeIf { it > 0.0 }?.let { muscle to it }
}.toMap(LinkedHashMap())

/** Body-map heat intensity (0..1) keyed by [MuscleGroup.key] for the past [windowDays] days. */
internal fun weeklyMuscleIntensity(
    history: List<Workout>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    windowDays: Int = 7,
    targetWeeklySets: Double = DEFAULT_WEEKLY_SET_TARGET,
    includeWarmUpAndCoolDown: Boolean = false,
): Map<String, Float> {
    val target = if (targetWeeklySets.isFinite() && targetWeeklySets > 0.0) {
        targetWeeklySets
    } else {
        DEFAULT_WEEKLY_SET_TARGET
    }
    return weeklySetsPerMuscle(
        history = history,
        today = today,
        zone = zone,
        windowDays = windowDays,
        includeWarmUpAndCoolDown = includeWarmUpAndCoolDown,
    ).map { (muscle, sets) ->
        muscle.key to (sets / target).toFloat().coerceIn(0f, 1f)
    }.toMap(LinkedHashMap())
}
