package com.alderrhythm.app.data

import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.ExerciseDifficultyCatalog
import com.alderrhythm.app.engine.MAX_ESTIMATED_MAX_GRAMS
import com.alderrhythm.app.engine.MAX_PRESCRIPTION_LOAD_OPTIONS
import com.alderrhythm.app.engine.MAX_STRENGTH_ENTRY_GRAMS
import com.alderrhythm.app.engine.MAX_STRENGTH_ENTRY_REPS
import com.alderrhythm.app.engine.ScalingType
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString

@Serializable
internal data class FitnessBackup(
    val version: Int,
    val profile: Profile?,
    val workouts: List<Workout>,
    val restSeconds: Int,
    // Added later within version 1: older backups omit them and older builds ignore them.
    val gpsSessions: List<GpsSession> = emptyList(),
    val dailyLogs: List<DailyWellnessLog> = emptyList(),
)

/**
 * Encodes a backup, leaving out the maps of the oldest routes if the file would otherwise be too
 * large to import. Their distance, duration and calories are kept.
 */
internal fun exportWithinLimit(backup: FitnessBackup, maxChars: Int = MAX_BACKUP_CHARS): BackupExport {
    var excess = fitnessJson.encodeToString(backup).length - maxChars
    val trimmed = mutableMapOf<String, GpsSession>()
    for (session in backup.gpsSessions.sortedBy { it.startedAt }) {
        if (excess <= 0) break
        if (session.points.isEmpty()) continue
        val summary = session.copy(points = emptyList())
        excess -= fitnessJson.encodeToString(session).length - fitnessJson.encodeToString(summary).length
        trimmed[session.id] = summary
    }
    val fitted = backup.copy(gpsSessions = backup.gpsSessions.map { trimmed[it.id] ?: it })
    return BackupExport(encodeBackup(fitted, maxChars), trimmed.size)
}

internal fun encodeBackup(backup: FitnessBackup, maxChars: Int = MAX_BACKUP_CHARS): String =
    fitnessJson.encodeToString(backup).also {
        require(it.length <= maxChars) { "Your history exceeds the supported backup size." }
    }

internal fun decodeBackup(contents: String): FitnessBackup {
    require(contents.length in 1..MAX_BACKUP_CHARS) { "The backup is empty or too large." }
    val backup = try {
        fitnessJson.decodeFromString<FitnessBackup>(contents)
    } catch (_: SerializationException) {
        throw IllegalArgumentException("This is not a valid Tan's Fitness App backup.")
    }
    require(backup.version == 1) { "This backup version is unsupported." }
    require(backup.restSeconds in 15..120) { "The backup has an invalid rest time." }
    backup.profile?.let(::validateProfile)
    val workoutIds = mutableSetOf<String>()
    require(backup.workouts.count { it.finishedAt == null } <= 1) { "The backup contains multiple active workouts." }
    for (workout in backup.workouts) {
        require(workoutIds.add(workout.id)) { "The backup contains duplicate workouts." }
        validateWorkout(workout)
    }
    require(backup.gpsSessions.distinctBy { it.id }.size == backup.gpsSessions.size) { "The backup contains duplicate routes." }
    backup.gpsSessions.forEach(::validateGpsSession)
    require(backup.dailyLogs.distinctBy { it.isoDate }.size == backup.dailyLogs.size) { "The backup contains duplicate days." }
    backup.dailyLogs.forEach(::validateDailyLog)
    return backup
}

private fun validateGpsSession(session: GpsSession) {
    require(session.id.matches(Regex("[A-Za-z0-9_-]{1,128}")) && session.title.length <= 256 &&
        session.startedAt > 0 && session.durationSeconds >= 0 && session.distanceMeters.isFinite() &&
        session.distanceMeters >= 0.0 && session.caloriesBurned >= 0 &&
        session.points.all { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }) { "The backup has an invalid route." }
}

private fun validateDailyLog(log: DailyWellnessLog) {
    require(runCatching { LocalDate.parse(log.isoDate) }.isSuccess && log.steps in 0..200_000 &&
        log.stepGoal in 1_000..30_000 && log.caloriesIntake in 0..15_000 && log.manualBurnBonus >= 0) {
        "The backup has an invalid daily log."
    }
}

internal fun gpsSessionsToImport(current: FitnessState, backup: FitnessBackup): List<GpsSession> {
    val existing = current.gpsSessions.mapTo(mutableSetOf()) { it.id }
    return backup.gpsSessions.filter { it.id !in existing }
}

/** Days on this phone win. The backup only fills values that are still empty. */
internal fun dailyLogsToImport(current: FitnessState, backup: FitnessBackup): List<DailyWellnessLog> =
    backup.dailyLogs.mapNotNull { saved ->
        val local = current.dailyLogs[saved.isoDate] ?: return@mapNotNull saved
        local.copy(
            steps = local.steps.takeIf { it > 0 } ?: saved.steps,
            caloriesIntake = local.caloriesIntake.takeIf { it > 0 } ?: saved.caloriesIntake,
            manualBurnBonus = local.manualBurnBonus.takeIf { it > 0 } ?: saved.manualBurnBonus,
        ).takeIf { it != local }
    }

internal fun validateProfile(profile: Profile) {
    require(profile.daysPerWeek in 1..14 && profile.minutesPerSession in 5..120) {
        "Choose 1 to 14 workouts a week and 5 to 120 minutes per session."
    }
    val personal = profile.personal
    require(personal.name.length <= 80 && personal.gender.length <= 40 &&
        (personal.ageYears == null || personal.ageYears in 18..110) &&
        (personal.heightCm == null || personal.heightCm in 90..250) &&
        (personal.bodyWeightGrams == null || personal.bodyWeightGrams in 25_000..400_000) &&
        (personal.photoJpegBase64?.length ?: 0) <= 350_000 &&
        (profile.trainingScore == null || profile.trainingScore in 0.0..10.0)) {
        "Check the profile details and try again."
    }
    require(profile.preferredLoads.size <= 256 && profile.preferredLoads.all { (key, load) ->
        key.length in 1..180 && validLoad(load)
    }) { "The profile has an invalid saved weight." }
    require(profile.exercisePreferences.size <= 1_000 &&
        profile.exercisePreferences.keys.all { ExerciseDifficultyCatalog.find(it) != null }) {
        "The profile has an invalid exercise preference."
    }
    require(profile.hiddenWorkouts.size <= 100 && profile.hiddenWorkouts.all { it.length in 1..128 }) {
        "The profile has an invalid workout preference."
    }
    require(profile.exerciseNotes.size <= 1_000 &&
        profile.exerciseNotes.all { (id, note) -> id.length in 1..180 && note.length <= MAX_NOTE_CHARS }) {
        "The profile has an invalid exercise note."
    }
    val (reported, estimated) = profile.strength
    require(reported.all { (id, entry) ->
        ExerciseDifficultyCatalog.find(id)?.type == ScalingType.WEIGHTED &&
            entry.totalGrams in 1..MAX_STRENGTH_ENTRY_GRAMS &&
            (entry.reps == null || entry.reps in 1..MAX_STRENGTH_ENTRY_REPS)
    } && estimated.all { (id, grams) ->
        ExerciseDifficultyCatalog.find(id)?.type == ScalingType.WEIGHTED && grams in 1..MAX_ESTIMATED_MAX_GRAMS
    }) { "The profile has an invalid strength estimate." }
    val equipment = profile.equipment
    require(listOf(equipment.dumbbells, equipment.kettlebells, equipment.plates).all { it.size <= 128 } &&
        equipment.machineLoads.values.all { it.size <= 128 }) { "Enter up to 128 weight entries per equipment type." }
    require((equipment.dumbbells + equipment.kettlebells + equipment.plates).all {
        it.grams in 1..500_000 && it.quantity > 0
    }) { "Enter positive equipment counts and weights up to 500 kg." }
    require(equipment.barbellGrams == null || equipment.barbellGrams in 1..500_000) { "Enter a valid bar weight up to 500 kg." }
    require(equipment.machineLoads.values.all { weights -> weights.all { it in 1..500_000 } }) { "Enter valid machine loads up to 500 kg." }
}

internal fun workoutsToImport(current: FitnessState, backup: FitnessBackup): List<Workout> {
    val existing = current.history.associateBy { it.id }
    return backup.workouts.mapNotNull { workout ->
        if (workout.id == current.draft?.id) return@mapNotNull null
        val archived = when {
            workout.finishedAt != null -> workout
            workout.sets.isEmpty() -> return@mapNotNull null
            else -> workout.copy(
                finishedAt = workout.sets.maxOf { it.loggedAt },
                endedEarly = true,
            )
        }
        val local = existing[workout.id]
        archived.takeIf {
            local == null || (local.endedEarly && local.startedAt == archived.startedAt && local.checkIn == archived.checkIn &&
                (archived.sets.size > local.sets.size || !archived.endedEarly) &&
                archived.sets.take(local.sets.size) == local.sets)
        }
    }
}

internal fun validAmount(amount: Int, unit: TargetUnit): Boolean = when (unit) {
    TargetUnit.REPS -> amount in 1..1_000
    TargetUnit.SECONDS -> amount in 1..3_600
}

private fun validateWorkout(workout: Workout) {
    require(workout.id.matches(Regex("[A-Za-z0-9_-]{1,128}")) && workout.startedAt > 0) { "The backup has an invalid workout identifier or date." }
    require(workout.finishedAt == null || workout.finishedAt >= workout.startedAt) { "The backup has an invalid workout end date." }
    require(workout.beganAt == null || workout.beganAt >= workout.startedAt) {
        "The backup has an invalid workout start time."
    }
    require(workout.exerciseReactionAt == null || workout.exerciseReactionAt >= workout.startedAt) {
        "The backup has an invalid exercise preference date."
    }
    require(workout.recordedDifficulty == null || workout.recordedDifficulty in 0.0..10.0) {
        "The backup has an invalid workout difficulty."
    }
    val plan = workout.plan
    require(listOfNotNull(plan.plannedDifficulty, plan.difficultyTarget).all { it in 0.0..10.0 }) {
        "The backup has an invalid planned difficulty."
    }
    require(plan.dayIndex in 0..13 && plan.title.isNotBlank() && plan.title.length <= 256 &&
        plan.minutes in 3..120 && plan.exercises.size in 1..(if (plan.customMuscles.isEmpty()) 12 else 24) &&
        plan.customMuscles.size <= 24 && plan.customMuscles.all { it.length in 1..64 }) { "The backup has an invalid workout plan." }
    require(workout.skippedSlots.all { it in plan.exercises.indices }) { "The backup has an invalid skipped movement." }
    for (prescription in plan.exercises) {
        val (exercise, load, loads, sets, minimum, maximum, tempo) = prescription
        require(exercise.id.isNotBlank() && exercise.id.length <= 128 && exercise.name.isNotBlank() &&
            exercise.name.length <= 256 && exercise.directions.length <= 2_000 && (tempo?.length ?: 0) <= 256 &&
            sets in 1..12 && minimum <= maximum && validAmount(minimum, exercise.targetUnit) &&
            validAmount(maximum, exercise.targetUnit) && loads.size in 1..MAX_PRESCRIPTION_LOAD_OPTIONS &&
            load in loads && loads.all(::validLoad) &&
            (prescription.restSeconds == null || prescription.restSeconds in 5..120) &&
            prescription.loadDifficultyAdjustment.isFinite() && prescription.loadDifficultyAdjustment in -3.0..3.0) {
            "The backup has an invalid exercise or load."
        }
    }
    for ((slot, logs) in workout.sets.groupBy { it.slot }) {
        val prescription = plan.exercises.getOrNull(slot)
        require(prescription != null && logs.size <= prescription.sets && logs.all {
            it.exercise == prescription.exercise && it.load in prescription.loadOptions &&
                validAmount(it.amount, it.exercise.targetUnit) && it.effort in 1..10 &&
                (it.effectiveDifficulty == null || it.effectiveDifficulty in 0.0..10.0) &&
                it.loggedAt >= workout.startedAt && (workout.finishedAt == null || it.loggedAt <= workout.finishedAt)
        }) { "The backup has an invalid set log." }
    }
}

private fun validLoad(load: Load): Boolean {
    val (kind, grams, pieces, band, machine) = load
    return when (kind) {
        LoadKind.BODYWEIGHT -> grams == null && pieces == 1 && band == null && machine == null
        LoadKind.BAND -> grams == null && pieces == 1 && band != null && machine == null
        LoadKind.MACHINE -> pieces == 1 && band == null && machine != null &&
            (if (machine == Machine.STATIONARY_BIKE) grams == null else (grams ?: 0) in 1..500_000)
        LoadKind.DUMBBELL, LoadKind.KETTLEBELL -> (grams ?: 0) in 1..500_000 && pieces in 1..2 && band == null && machine == null
        LoadKind.BARBELL -> (grams ?: 0) in 1..500_000 && pieces == 1 && band == null && machine == null
    }
}
