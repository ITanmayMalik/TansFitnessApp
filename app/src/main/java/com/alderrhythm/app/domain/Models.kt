package com.alderrhythm.app.domain

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class MenopauseStage { PERIMENOPAUSE, POSTMENOPAUSE, UNSURE, PREMENOPAUSE }

@Serializable
enum class AgeRange { UNDER_40, AGE_40_49, AGE_50_59, AGE_60_69, AGE_70_PLUS, PREFER_NOT_TO_SAY }

@Serializable
enum class Experience { NEW, RETURNING, REGULAR }

@Serializable
enum class WeightUnit(val suffix: String, val gramsPerUnit: Double) {
    LB("lb", 453.59237),
    KG("kg", 1000.0);

    fun toGrams(weight: Double): Int = (weight * gramsPerUnit).roundToInt()
    fun fromGrams(grams: Int): Double = grams / gramsPerUnit
}

@Serializable
enum class Joint { NECK, SHOULDER, ELBOW, WRIST, BACK, HIP, KNEE, ANKLE, FOOT }

@Serializable
data class HealthFlags(
    val boneDensityConcern: Boolean = false,
    val boneImpactCleared: Boolean = false,
    val pelvicFloorSymptoms: Boolean = false,
    val painfulJoints: Set<Joint> = emptySet(),
    val cardiovascularConcern: Boolean = false,
    val cardiovascularCleared: Boolean = false,
)

@Serializable
enum class BandStrength { EXTRA_LIGHT, LIGHT, MEDIUM, HEAVY, EXTRA_HEAVY }

@Serializable
enum class Machine { CHEST_PRESS, SEATED_ROW, LEG_PRESS, STATIONARY_BIKE, HOME_GYM }

@Serializable
data class WeightStock(val grams: Int, val quantity: Int)

@Serializable
data class Equipment(
    val dumbbells: List<WeightStock> = emptyList(),
    val kettlebells: List<WeightStock> = emptyList(),
    val barbellGrams: Int? = null,
    val plates: List<WeightStock> = emptyList(),
    val bands: Set<BandStrength> = emptySet(),
    val bench: Boolean = false,
    val machines: Set<Machine> = emptySet(),
    val machineLoads: Map<Machine, Set<Int>> = emptyMap(),
)

@Serializable
data class PersonalDetails(
    val name: String = "",
    val ageYears: Int? = null,
    val bodyWeightGrams: Int? = null,
    val heightCm: Int? = null,
    val gender: String = "",
    val photoJpegBase64: String? = null,
)

/** Total external load, in grams. A null rep count means a previously known one-rep max. */
@Serializable
data class StrengthEntry(val totalGrams: Int, val reps: Int? = null)

@Serializable
data class StrengthProfile(
    val reported: Map<String, StrengthEntry> = emptyMap(),
    val estimatedMaxGrams: Map<String, Int> = emptyMap(),
)

@Serializable
enum class ExerciseReaction { MORE, LESS }

@Serializable
data class ExercisePreference(
    val starred: Boolean = false,
    val reaction: ExerciseReaction? = null,
    val reactionOverride: Boolean = false,
)

@Serializable
enum class WorkoutStyle {
    BALANCED,
    STRENGTH,
    FULL_BODY,
    UPPER_LOWER,
    CORE_MOBILITY,
    CARDIO_CONDITIONING,
}

@Serializable
enum class EquipmentPreference {
    BALANCED,
    MORE_EQUIPMENT,
    MORE_DUMBBELLS,
    MORE_KETTLEBELLS,
    MOSTLY_BODYWEIGHT,
}

@Serializable
data class Profile(
    val stage: MenopauseStage = MenopauseStage.UNSURE,
    val age: AgeRange = AgeRange.PREFER_NOT_TO_SAY,
    val experience: Experience = Experience.NEW,
    /** Sessions per week, 1..14 (more than 7 means two sessions on some days). */
    val daysPerWeek: Int = 2,
    /** Days of the week the user trains, as java.time.DayOfWeek values 1 (Mon) to 7 (Sun). Empty = pick sensible defaults. */
    val trainingDays: Set<Int> = emptySet(),
    /** 0 gentle, 1 steady, 2 challenging, 3 advanced. Null = derived from experience. */
    val difficulty: Int? = null,
    /** Small progress steps between difficulty levels: "too easy" adds one, "too hard" removes one. */
    val tweak: Int = 0,
    val minutesPerSession: Int = 25,
    val unit: WeightUnit = WeightUnit.LB,
    val health: HealthFlags = HealthFlags(),
    val equipment: Equipment = Equipment(),
    val trainingScore: Double? = null,
    val personal: PersonalDetails = PersonalDetails(),
    val strength: StrengthProfile = StrengthProfile(),
    val preferredLoads: Map<String, Load> = emptyMap(),
    val exercisePreferences: Map<String, ExercisePreference> = emptyMap(),
    val workoutStyle: WorkoutStyle = WorkoutStyle.BALANCED,
    val equipmentPreference: EquipmentPreference = EquipmentPreference.BALANCED,
    /** Ids of guided workouts the user disliked. They leave the list until the user brings them back. */
    val hiddenWorkouts: Set<String> = emptySet(),
    /** The user's own note for an exercise, by exercise id. */
    val exerciseNotes: Map<String, String> = emptyMap(),
    /** ISO date the profile was first saved. Days before it show no training status. */
    val setupDate: String? = null,
)

@Serializable
enum class Severity { NONE, MILD, MODERATE, HIGH }

@Serializable
enum class WorkoutAdjustment { EASIER, HARDER, LIGHTER_MORE_REPS, HEAVIER_FEWER_REPS }

@Serializable
data class CheckIn(
    val sleep: Severity = Severity.NONE,
    val lowEnergy: Severity = Severity.NONE,
    val hotFlashes: Severity = Severity.NONE,
    val jointPain: Severity = Severity.NONE,
    val adjustment: WorkoutAdjustment? = null,
)

@Serializable
enum class Focus { LOWER_BODY, PUSH, PULL, BALANCE, MOBILITY, CARDIO, CORE }

@Serializable
enum class SessionPhase(val title: String) {
    WARM_UP("Warm-up"),
    STRENGTH("Strength"),
    CARDIO("Walking & cardio"),
    BALANCE("Balance"),
    MOBILITY("Mobility"),
    COOL_DOWN("Cool-down"),
}

@Serializable
enum class TargetUnit { REPS, SECONDS }

@Serializable
enum class LoadKind { BODYWEIGHT, DUMBBELL, KETTLEBELL, BARBELL, BAND, MACHINE }

@Serializable
data class Load(
    val kind: LoadKind = LoadKind.BODYWEIGHT,
    val grams: Int? = null,
    val pieces: Int = 1,
    val band: BandStrength? = null,
    val machine: Machine? = null,
)

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val focus: Focus,
    val directions: String,
    val targetUnit: TargetUnit = TargetUnit.REPS,
)

@Serializable
data class Prescription(
    val exercise: Exercise,
    val load: Load,
    val loadOptions: List<Load>,
    val sets: Int,
    val minimum: Int,
    val maximum: Int,
    val tempo: String? = null,
    val loadDifficultyAdjustment: Double = 0.0,
    /** Prescribed rest between sets, independent of the fallback timer setting. */
    val restSeconds: Int? = null,
    /** The last time was hard or today is a lighter day: a saved weight may not raise the load above [load]. */
    val easedOff: Boolean = false,
)

@Serializable
data class SessionPlan(
    val dayIndex: Int,
    val title: String,
    val minutes: Int,
    val exercises: List<Prescription>,
    val lighter: Boolean = false,
    val guidedId: String? = null,
    val plannedDifficulty: Double? = null,
    val difficultyTarget: Double? = null,
    /** Stable muscle keys and original inputs for revalidation at start. */
    val customMuscles: Set<String> = emptySet(),
    val initialCheckIn: CheckIn = CheckIn(),
)

data class WeeklyPlan(
    val days: List<SessionPlan>,
    val notices: List<String> = emptyList(),
)

@Serializable
data class SetLog(
    val slot: Int,
    val exercise: Exercise,
    val load: Load,
    val amount: Int,
    val effort: Int,
    val loggedAt: Long,
    val effortReported: Boolean = false,
    val effectiveDifficulty: Double? = null,
)

@Serializable
data class Workout(
    val id: String,
    val startedAt: Long,
    val plan: SessionPlan,
    val checkIn: CheckIn,
    val sets: List<SetLog> = emptyList(),
    val finishedAt: Long? = null,
    val endedEarly: Boolean = false,
    val skippedSlots: Set<Int> = emptySet(),
    /** How it felt: -1 too easy, 0 just right, 1 too hard. */
    val feedback: Int? = null,
    val recordedDifficulty: Double? = null,
    val beganAt: Long? = null,
    val exerciseReaction: ExerciseReaction? = null,
    val exerciseReactionAt: Long? = null,
)

/** The single number shown to the user: the middle of the range (seconds are rounded to 5). */
fun Prescription.target(): Int {
    val mid = (minimum + maximum) / 2
    return if (exercise.targetUnit == TargetUnit.SECONDS) ((mid + 2) / 5 * 5).coerceAtLeast(5) else mid.coerceAtLeast(1)
}

/**
 * Seconds actually spent: gaps between logged sets, each capped so a paused workout does not count the break.
 * A timed set always counts in full, however long it was.
 */
fun Workout.activeSeconds(): Int {
    val end = finishedAt ?: sets.maxOfOrNull { it.loggedAt } ?: startedAt
    var previous = beganAt ?: startedAt
    var total = 0L
    for (set in sets.sortedBy { it.loggedAt }) {
        val timed = if (set.exercise.targetUnit == TargetUnit.SECONDS) set.amount else 0
        total += ((set.loggedAt - previous) / 1000L).coerceIn(0L, 300L + timed)
        previous = maxOf(previous, set.loggedAt)
    }
    return (total + ((end - previous) / 1000L).coerceIn(0L, 300L)).toInt()
}

fun Workout.activeMinutes(): Int = (activeSeconds() + 59) / 60

@Serializable
enum class GpsActivityKind(val label: String, val met: Double) {
    WALK("Outdoor walk", 3.8),
    BIKE("Bike ride", 6.0),
    INTERVAL_WALK("Brisk interval walk", 4.6),
    CUSTOM("Outdoor activity", 3.8),
}

@Serializable
data class GpsPoint(
    val lat: Double,
    val lon: Double,
    val timestampMs: Long,
    val startsSegment: Boolean = false,
)

@Serializable
data class GpsSession(
    val id: String,
    val kind: GpsActivityKind,
    val title: String,
    val startedAt: Long,
    val durationSeconds: Int,
    val distanceMeters: Double,
    val caloriesBurned: Int,
    val points: List<GpsPoint> = emptyList(),
    val cheers: Int = 0,
    val savedAt: Long? = null,
)

@Serializable
data class DailyWellnessLog(
    val isoDate: String,
    val steps: Int = 0,
    val stepGoal: Int = 7_500,
    val caloriesIntake: Int = 0,
    val manualBurnBonus: Int = 0,
)

@Serializable
data class FollowerBuddy(
    val id: String,
    val name: String,
    val role: String,
    val avatarInitials: String,
    val weeklyWorkouts: Int,
    val weeklyCalories: Int,
    val cheeredToday: Boolean = false,
)

data class FitnessState(
    val profile: Profile? = null,
    val draft: Workout? = null,
    val history: List<Workout> = emptyList(),
    val restSeconds: Int = 60,
    val reducedMotion: Boolean = false,
    val restDayDate: String? = null,
    val gpsSessions: List<GpsSession> = emptyList(),
    val dailyLogs: Map<String, DailyWellnessLog> = emptyMap(),
    val followersEnabled: Boolean = false,
    val followers: List<FollowerBuddy> = emptyList(),
    val cheeredWorkoutIds: Set<String> = emptySet(),
    val stepGoal: Int = 7_500,
    /** LIGHT (default), DARK or SYSTEM. */
    val themeMode: String = "LIGHT",
)

/** The light rest-day session. It never stands in for a planned one. */
const val RESTORATIVE_TITLE = "Gentle mobility & stretch"

/** Longest note kept for one exercise. */
const val MAX_NOTE_CHARS = 500

/** Exercise ids of activities added by hand start with this. They never stand in for a planned session. */
const val PAST_ACTIVITY_PREFIX = "activity-"

fun Profile.withExerciseNote(exerciseId: String, note: String): Profile {
    val clean = note.trim().take(MAX_NOTE_CHARS)
    return copy(exerciseNotes = if (clean.isEmpty()) exerciseNotes - exerciseId else exerciseNotes + (exerciseId to clean))
}

/** Position in [Workout.sets] of the [index]th set logged for [slot], or -1. */
private fun Workout.setPosition(slot: Int, index: Int): Int =
    sets.indices.filter { sets[it].slot == slot }.getOrNull(index) ?: -1

fun Workout.loggedSet(slot: Int, index: Int): SetLog? = sets.getOrNull(setPosition(slot, index))

/** The workout with one logged set corrected. Nothing changes when there is no such set. */
fun Workout.withSet(slot: Int, index: Int, change: (SetLog) -> SetLog): Workout {
    val position = setPosition(slot, index)
    if (position < 0) return this
    return copy(sets = sets.toMutableList().also { it[position] = change(it[position]) })
}

fun Workout.withoutSet(slot: Int, index: Int): Workout {
    val position = setPosition(slot, index)
    return if (position < 0) this else copy(sets = sets.filterIndexed { i, _ -> i != position })
}
