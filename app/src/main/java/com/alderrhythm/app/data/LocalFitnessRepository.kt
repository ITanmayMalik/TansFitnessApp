package com.alderrhythm.app.data

import com.alderrhythm.app.engine.adjusted
import com.alderrhythm.app.engine.MuscleGroup
import com.alderrhythm.app.engine.withRest
import com.alderrhythm.app.engine.rememberLoad
import com.alderrhythm.app.engine.ratedExerciseIds
import com.alderrhythm.app.engine.exercisePreferenceId
import com.alderrhythm.app.engine.replacingDisliked
import com.alderrhythm.app.engine.withWorkoutHidden
import com.alderrhythm.app.engine.ExerciseDifficultyCatalog
import com.alderrhythm.app.engine.averageDifficulty
import com.alderrhythm.app.engine.sessionTarget
import com.alderrhythm.app.engine.withPreferredLoad

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.averageRecordedDifficulty
import com.alderrhythm.app.engine.afterLoggedEffort
import com.alderrhythm.app.engine.afterTrainingFeedback
import com.alderrhythm.app.engine.exerciseDifficulty
import com.alderrhythm.app.engine.hasSlowEccentric
import com.alderrhythm.app.engine.hasTrainingSets
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.HomeTraining
import com.alderrhythm.app.engine.guidedQuickWorkouts
import com.alderrhythm.app.engine.movements
import com.alderrhythm.app.engine.requiresCardiovascularClearance
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.fitnessPreferences by preferencesDataStore("alder_preferences")
private val restKey = intPreferencesKey("rest_seconds")
private val reducedMotionKey = booleanPreferencesKey("reduced_motion")
private val themeModeKey = stringPreferencesKey("theme_mode")
private val restDayKey = stringPreferencesKey("rest_day_date")
private val followersEnabledKey = booleanPreferencesKey("followers_enabled")
private val stepGoalKey = intPreferencesKey("step_goal")

private const val profileKey = "profile"
private const val followersKey = "followers"
private const val cheersKey = "cheers"
private fun workoutKey(id: String) = "workout/$id"
private fun gpsKey(id: String) = "gps/$id"
private fun dailyKey(isoDate: String) = "daily/$isoDate"

internal val fitnessJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }

@Entity(tableName = "fitness_records")
internal data class FitnessRecord(@PrimaryKey val key: String, val json: String)

@Dao
internal interface FitnessRecords {
    @Query("SELECT * FROM fitness_records")
    fun observe(): Flow<List<FitnessRecord>>

    @Query("SELECT * FROM fitness_records")
    suspend fun snapshot(): List<FitnessRecord>

    @Query("SELECT * FROM fitness_records WHERE `key` = :key")
    suspend fun find(key: String): FitnessRecord?

    @Query("DELETE FROM fitness_records WHERE `key` = :key")
    suspend fun delete(key: String)

    @Upsert
    suspend fun put(record: FitnessRecord)
}

@Database(entities = [FitnessRecord::class], version = 1, exportSchema = true)
internal abstract class FitnessDatabase : RoomDatabase() {
    abstract fun records(): FitnessRecords

    companion object {
        @Volatile private var instance: FitnessDatabase? = null

        fun open(context: Context): FitnessDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, FitnessDatabase::class.java, "alder.db")
                .build().also { instance = it }
        }
    }
}

class LocalFitnessRepository(context: Context, private val engine: AlderPlanEngine) : FitnessRepository {
    private val database = FitnessDatabase.open(context)
    private val records = database.records()
    private val preferences = context.applicationContext.fitnessPreferences
    private val prefsFlow = preferences.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }
    private val restSeconds = prefsFlow.map { it[restKey]?.coerceIn(15, 120) ?: 60 }

    override val state = combine(records.observe(), prefsFlow) { rows, prefs ->
        val goal = prefs[stepGoalKey]?.coerceIn(1_000, 30_000) ?: 7_500
        rows.toFitnessState().copy(
            restSeconds = prefs[restKey]?.coerceIn(15, 120) ?: 60,
            reducedMotion = prefs[reducedMotionKey] ?: false,
            themeMode = prefs[themeModeKey]?.takeIf { it in setOf("LIGHT", "DARK", "SYSTEM") } ?: "LIGHT",
            restDayDate = prefs[restDayKey]?.takeIf(String::isNotBlank),
            followersEnabled = prefs[followersEnabledKey] ?: false,
            stepGoal = goal,
        )
    }.onStart {
        database.withTransaction {
            val draft = records.snapshot().toFitnessState().draft
            if (draft != null) {
                val updated = archiveGymWorkout(draft, System.currentTimeMillis())
                if (updated != draft) putWorkout(updated)
            }
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun saveProfile(profile: Profile) {
        validateProfile(profile)
        database.withTransaction {
            val current = records.snapshot().toFitnessState()
            if (current.profile?.trainingInputs() != profile.trainingInputs()) {
                current.draft?.let { draft ->
                    if (draft.sets.isNotEmpty()) {
                        putWorkout(draft.finish(endedEarly = true))
                    } else {
                        val guided = guidedQuickWorkouts.firstOrNull { it.id == draft.plan.guidedId || it.title == draft.plan.title }
                        val refreshed = when {
                            draft.plan.customMuscles.isNotEmpty() -> engine.customWorkout(
                                profile, draft.plan.customMuscles.mapNotNull(MuscleGroup::fromKey).toSet(),
                                draft.plan.minutes, current.history, draft.checkIn,
                            ).plan
                            guided != null -> engine.buildGuidedSession(guided, profile, current.history, draft.checkIn)
                            else -> engine.session(profile, draft.plan.dayIndex, draft.checkIn, current.history)
                        }
                        if (refreshed != null) putWorkout(draft.copy(plan = refreshed, skippedSlots = emptySet()))
                        else records.delete(workoutKey(draft.id))
                    }
                }
            }
            // Setup run again builds a new profile, so the first setup date is carried over.
            val setupDate = profile.setupDate ?: current.profile?.setupDate
                ?: if (current.profile == null) LocalDate.now().toString() else null
            records.put(FitnessRecord(profileKey, fitnessJson.encodeToString(profile.copy(setupDate = setupDate))))
        }
    }

    override suspend fun updateExercisePreference(exerciseId: String, preference: ExercisePreference) {
        require(ExerciseDifficultyCatalog.find(exerciseId) != null) { "Exercise not found." }
        database.withTransaction {
            val state = records.snapshot().toFitnessState()
            val profile = checkNotNull(state.profile)
            val id = exercisePreferenceId(exerciseId)
            val preferences = if (preference == ExercisePreference()) profile.exercisePreferences - id
                else profile.exercisePreferences + (id to preference)
            val updated = profile.copy(exercisePreferences = preferences)
            records.put(FitnessRecord(profileKey, fitnessJson.encodeToString(updated)))
            val newlyDisliked = preference.reaction == ExerciseReaction.LESS &&
                profile.exercisePreferences[id]?.reaction != ExerciseReaction.LESS
            state.draft?.takeIf { newlyDisliked }?.let { draft ->
                val swapped = draft.replacingDisliked(exerciseId, updated, state.history, engine)
                if (swapped != draft) putWorkout(swapped)
            }
        }
    }

    override suspend fun rateWorkoutExercises(workoutId: String, reaction: ExerciseReaction?) {
        database.withTransaction {
            val state = records.snapshot().toFitnessState()
            val workout = requireNotNull(state.history.find { it.id == workoutId }
                ?: state.draft?.takeIf { it.id == workoutId })
            require(workout.ratedExerciseIds().isNotEmpty()) { "Log a working set before rating the workout." }
            putWorkout(workout.copy(
                exerciseReaction = reaction,
                exerciseReactionAt = reaction?.let { maxOf(System.currentTimeMillis(), workout.finishedAt ?: workout.startedAt) },
            ))
            val guidedId = workout.plan.guidedId
            if (guidedId != null) state.profile?.let { putHidden(it, guidedId, reaction == ExerciseReaction.LESS) }
        }
    }

    override suspend fun setWorkoutHidden(guidedId: String, hidden: Boolean) {
        require(guidedQuickWorkouts.any { it.id == guidedId }) { "Workout not found." }
        database.withTransaction {
            putHidden(checkNotNull(records.snapshot().toFitnessState().profile), guidedId, hidden)
        }
    }

    private suspend fun putHidden(profile: Profile, guidedId: String, hidden: Boolean) {
        val updated = profile.withWorkoutHidden(guidedId, hidden)
        if (updated != profile) records.put(FitnessRecord(profileKey, fitnessJson.encodeToString(updated)))
    }

    override suspend fun setRestSeconds(seconds: Int) {
        require(seconds in 15..120) { "Choose a rest time between 15 and 120 seconds." }
        preferences.edit { it[restKey] = seconds }
    }

    override suspend fun setReducedMotion(enabled: Boolean) {
        preferences.edit { it[reducedMotionKey] = enabled }
    }

    override suspend fun setThemeMode(mode: String) {
        require(mode in setOf("LIGHT", "DARK", "SYSTEM")) { "Unknown theme." }
        preferences.edit { it[themeModeKey] = mode }
    }

    override suspend fun setRestDay(isoDate: String?) {
        preferences.edit { prefs ->
            if (isoDate.isNullOrBlank()) prefs.remove(restDayKey) else prefs[restDayKey] = isoDate
        }
    }

    override suspend fun startWorkout(dayIndex: Int, checkIn: CheckIn): Workout = database.withTransaction {
        val current = records.snapshot().toFitnessState()
        check(current.draft == null) { "Finish the active workout before starting another." }
        val profile = checkNotNull(current.profile) { "Save your profile before starting a workout." }
        val plan = checkNotNull(engine.session(profile, dayIndex, checkIn, current.history)) {
            "This workout is deferred based on your profile or check-in."
        }
        Workout(UUID.randomUUID().toString(), System.currentTimeMillis(), plan, checkIn).also { putWorkout(it) }
    }

    override suspend fun startCustomWorkout(plan: SessionPlan): Workout = database.withTransaction {
        val current = records.snapshot().toFitnessState()
        check(current.draft == null) { "Finish the active workout before starting another." }
        val currentPlan = current.validateGuidedPlan(plan, engine)
        Workout(UUID.randomUUID().toString(), System.currentTimeMillis(), currentPlan, currentPlan.initialCheckIn).also { putWorkout(it) }
    }

    override suspend fun startRestorativeSession(): Workout = database.withTransaction {
        val current = records.snapshot().toFitnessState()
        check(current.draft == null) { "Finish the active workout before starting another." }
        val profile = checkNotNull(current.profile) { "Save your profile before starting a workout." }
        check(!profile.health.requiresCardiovascularClearance())
        val circles = movements.first { it.exercise.id == "arm-circles" }
        val stretch = movements.first { it.exercise.id == "cooldown-stretch" }
        val items = buildList {
            if (circles.joints.none { it in profile.health.painfulJoints }) {
                add(Prescription(circles.exercise, Load(), listOf(Load()), 1, 45, 60))
            }
            if (stretch.joints.none { it in profile.health.painfulJoints }) {
                add(Prescription(stretch.exercise, Load(), listOf(Load()), 1, 60, 120))
            }
            check(isNotEmpty())
        }
        val plan = SessionPlan(
            dayIndex = 0,
            title = RESTORATIVE_TITLE,
            minutes = 5,
            exercises = items,
            lighter = true,
        )
        Workout(UUID.randomUUID().toString(), System.currentTimeMillis(), plan, CheckIn()).also { putWorkout(it) }
    }

    override suspend fun substitute(workoutId: String, slot: Int, exerciseId: String) {
        database.withTransaction {
            val current = records.snapshot().toFitnessState()
            val workout = current.activeWorkout(workoutId)
            check(workout.sets.none { it.slot == slot }) { "This exercise already has a logged set." }
            val profile = checkNotNull(current.profile)
            val replacement = engine.alternatives(profile, workout, slot, current.history)
                .firstOrNull { it.exercise.id == exerciseId }
            requireNotNull(replacement) { "This substitution is no longer available." }
            val exercises = workout.plan.exercises.toMutableList().apply { set(slot, replacement) }
            val plan = workout.plan.copy(exercises = exercises)
            putWorkout(workout.copy(
                plan = plan.copy(plannedDifficulty = plan.averageDifficulty(profile)),
                skippedSlots = workout.skippedSlots - slot,
            ))
        }
    }

    override suspend fun skipMovement(workoutId: String, slot: Int) {
        database.withTransaction {
            val workout = records.snapshot().toFitnessState().activeWorkout(workoutId)
            require(slot in workout.plan.exercises.indices) { "Select a workout exercise." }
            check(workout.sets.none { it.slot == slot }) { "This exercise already has a logged set." }
            putWorkout(workout.copy(skippedSlots = workout.skippedSlots + slot))
        }
    }

    override suspend fun unskipMovement(workoutId: String, slot: Int) {
        database.withTransaction {
            val workout = records.snapshot().toFitnessState().activeWorkout(workoutId)
            putWorkout(workout.copy(skippedSlots = workout.skippedSlots - slot))
        }
    }

    override suspend fun setExerciseNote(exerciseId: String, note: String) {
        require(exerciseId.length in 1..180) { "Exercise not found." }
        database.withTransaction {
            val profile = checkNotNull(records.snapshot().toFitnessState().profile)
            val updated = profile.withExerciseNote(exerciseId, note)
            if (updated != profile) records.put(FitnessRecord(profileKey, fitnessJson.encodeToString(updated)))
        }
    }

    override suspend fun updateSet(workoutId: String, slot: Int, index: Int, loggedAt: Long, load: Load, amount: Int) {
        database.withTransaction {
            val current = records.snapshot().toFitnessState()
            val workout = current.activeWorkout(workoutId)
            val prescription = requireNotNull(workout.plan.exercises.getOrNull(slot)) { "Select a workout exercise." }
            check(workout.loggedSet(slot, index)?.loggedAt == loggedAt) {
                "The workout changed. Review the current set before logging it."
            }
            require(load in prescription.loadOptions) { "Choose a load listed for this exercise." }
            require(validAmount(amount, prescription.exercise.targetUnit)) { "Enter a valid amount and an effort from 1 to 10." }
            putWorkout(workout.withSet(slot, index) {
                it.copy(
                    load = load, amount = amount,
                    effectiveDifficulty = current.profile?.exerciseDifficulty(prescription.copy(load = load, minimum = amount, maximum = amount)),
                )
            })
        }
    }

    override suspend fun removeSet(workoutId: String, slot: Int, index: Int, loggedAt: Long) {
        database.withTransaction {
            val workout = records.snapshot().toFitnessState().activeWorkout(workoutId)
            check(workout.loggedSet(slot, index)?.loggedAt == loggedAt) {
                "The workout changed. Review the current set before logging it."
            }
            putWorkout(workout.withoutSet(slot, index))
        }
    }

    override suspend fun logQuickActivity(title: String, exercise: Exercise, seconds: Int, at: Long?) {
        val clamped = seconds.coerceIn(60, 3600)
        val now = at?.coerceIn(1L, System.currentTimeMillis()) ?: System.currentTimeMillis()
        val rx = Prescription(exercise, Load(), listOf(Load()), 1, clamped, clamped)
        val plan = SessionPlan(
            dayIndex = 0,
            title = title,
            minutes = (clamped / 60).coerceIn(5, 60),
            exercises = listOf(rx),
            lighter = false,
        )
        val log = SetLog(0, exercise, Load(), clamped, 4, now)
        val workout = Workout(
            id = UUID.randomUUID().toString(),
            startedAt = now,
            plan = plan,
            checkIn = CheckIn(),
            sets = listOf(log),
            finishedAt = now,
            endedEarly = false,
        )
        database.withTransaction { putWorkout(workout) }
    }

    override suspend fun beginWorkout(workoutId: String) {
        database.withTransaction {
            val workout = records.snapshot().toFitnessState().activeWorkout(workoutId)
            if (workout.beganAt == null) {
                putWorkout(workout.copy(beganAt = maxOf(workout.startedAt, System.currentTimeMillis())))
            }
        }
    }

    override suspend fun adjustWorkout(workoutId: String, adjustment: WorkoutAdjustment) {
        database.withTransaction {
            val state = records.snapshot().toFitnessState()
            val workout = state.activeWorkout(workoutId)
            putWorkout(workout.adjusted(checkNotNull(state.profile), adjustment))
        }
    }

    override suspend fun updateWorkoutLoad(workoutId: String, slot: Int, expectedExerciseId: String, load: Load) {
        database.withTransaction {
            val current = records.snapshot().toFitnessState()
            val workout = current.activeWorkout(workoutId)
            val rx = requireNotNull(workout.plan.exercises.getOrNull(slot))
            require(rx.exercise.id == expectedExerciseId && load in rx.loadOptions) {
                "Choose one of the available weights for this exercise."
            }
            val profile = requireNotNull(current.profile).rememberLoad(rx.exercise.id, rx.load, load)
            validateProfile(profile)
            // A weight edit must not regenerate the remaining sets or undo a feeling adjustment.
            val revised = workout.plan.exercises.mapIndexed { index, existing ->
                if (index == slot) profile.withRest(existing.copy(easedOff = false).withPreferredLoad(profile)) else existing
            }
            records.put(FitnessRecord(profileKey, fitnessJson.encodeToString(profile)))
            val plan = workout.plan.copy(exercises = revised)
            putWorkout(workout.copy(plan = plan.copy(
                plannedDifficulty = plan.averageDifficulty(profile), difficultyTarget = profile.sessionTarget(),
            )))
        }
    }

    override suspend fun recordSet(
        workoutId: String,
        slot: Int,
        expectedExerciseId: String,
        expectedSetsInSlot: Int,
        load: Load,
        amount: Int,
        effort: Int?,
    ) {
        database.withTransaction {
            val current = records.snapshot().toFitnessState()
            val workout = current.activeWorkout(workoutId)
            val prescription = requireNotNull(workout.plan.exercises.getOrNull(slot)) { "Select a workout exercise." }
            val setsInSlot = workout.sets.count { it.slot == slot }
            check(prescription.exercise.id == expectedExerciseId && setsInSlot == expectedSetsInSlot) {
                "The workout changed. Review the current set before logging it."
            }
            check(setsInSlot < prescription.sets) { "All sets for this exercise are logged." }
            require(load in prescription.loadOptions) { "Choose a load listed for this exercise." }
            require(validAmount(amount, prescription.exercise.targetUnit) && (effort == null || effort in 1..10)) {
                "Enter a valid amount and an effort from 1 to 10."
            }
            val log = SetLog(
                slot, prescription.exercise, load, amount, effort ?: 5,
                maxOf(workout.startedAt, System.currentTimeMillis()),
                effortReported = effort != null,
                effectiveDifficulty = current.profile?.exerciseDifficulty(prescription.copy(load = load, minimum = amount, maximum = amount)),
            )
            putWorkout(workout.copy(sets = workout.sets + log, skippedSlots = workout.skippedSlots - slot))
        }
    }

    override suspend fun finishWorkout(workoutId: String, feedback: Int?) {
        database.withTransaction {
            val current = records.snapshot().toFitnessState()
            if (current.history.any { it.id == workoutId }) return@withTransaction
            val workout = current.activeWorkout(workoutId)
            // Nothing was done, so there is nothing to put in the history or tick off for the day.
            if (workout.sets.isEmpty()) {
                records.delete(workoutKey(workoutId))
                return@withTransaction
            }
            val incomplete = workout.plan.exercises.withIndex().any { (slot, prescription) ->
                slot !in workout.skippedSlots && workout.sets.count { it.slot == slot } < prescription.sets
            }
            putWorkout(workout.finish(endedEarly = incomplete).copy(feedback = feedback))
            val profile = current.profile
            if (profile != null) {
                val calibrated = profile.afterLoggedEffort(workout)
                val updated = if (feedback != null && workout.hasTrainingSets()) {
                    calibrated.afterTrainingFeedback(feedback)
                } else calibrated
                if (updated != profile) records.put(FitnessRecord(profileKey, fitnessJson.encodeToString(updated)))
            }
        }
    }

    override suspend fun saveGpsSession(session: GpsSession) {
        require(session.durationSeconds >= 0 && session.distanceMeters >= 0.0) { "Invalid GPS session values." }
        database.withTransaction {
            records.put(FitnessRecord(gpsKey(session.id), fitnessJson.encodeToString(session)))
        }
    }

    override suspend fun updateSteps(isoDate: String, steps: Int) {
        val safeSteps = steps.coerceIn(0, 200_000)
        val goal = prefsFlow.first()[stepGoalKey]?.coerceIn(1_000, 30_000) ?: 7_500
        database.withTransaction {
            val existing = records.find(dailyKey(isoDate))
                ?.let { runCatching { fitnessJson.decodeFromString<DailyWellnessLog>(it.json) }.getOrNull() }
                ?: DailyWellnessLog(isoDate = isoDate, stepGoal = goal)
            records.put(FitnessRecord(dailyKey(isoDate), fitnessJson.encodeToString(existing.copy(steps = safeSteps, stepGoal = goal))))
        }
    }

    override suspend fun addSteps(isoDate: String, delta: Int) {
        val goal = prefsFlow.first()[stepGoalKey]?.coerceIn(1_000, 30_000) ?: 7_500
        database.withTransaction {
            val existing = records.find(dailyKey(isoDate))
                ?.let { runCatching { fitnessJson.decodeFromString<DailyWellnessLog>(it.json) }.getOrNull() }
                ?: DailyWellnessLog(isoDate = isoDate, stepGoal = goal)
            val updated = existing.copy(steps = (existing.steps + delta).coerceIn(0, 200_000), stepGoal = goal)
            records.put(FitnessRecord(dailyKey(isoDate), fitnessJson.encodeToString(updated)))
        }
    }

    override suspend fun setStepGoal(goal: Int) {
        val safe = goal.coerceIn(1_000, 30_000)
        preferences.edit { it[stepGoalKey] = safe }
    }

    override suspend fun updateCaloriesIntake(isoDate: String, calories: Int) {
        val safe = calories.coerceIn(0, 15_000)
        val goal = prefsFlow.first()[stepGoalKey]?.coerceIn(1_000, 30_000) ?: 7_500
        database.withTransaction {
            val existing = records.find(dailyKey(isoDate))
                ?.let { runCatching { fitnessJson.decodeFromString<DailyWellnessLog>(it.json) }.getOrNull() }
                ?: DailyWellnessLog(isoDate = isoDate, stepGoal = goal)
            records.put(FitnessRecord(dailyKey(isoDate), fitnessJson.encodeToString(existing.copy(caloriesIntake = safe, stepGoal = goal))))
        }
    }

    override suspend fun addCaloriesIntake(isoDate: String, delta: Int) {
        val goal = prefsFlow.first()[stepGoalKey]?.coerceIn(1_000, 30_000) ?: 7_500
        database.withTransaction {
            val existing = records.find(dailyKey(isoDate))
                ?.let { runCatching { fitnessJson.decodeFromString<DailyWellnessLog>(it.json) }.getOrNull() }
                ?: DailyWellnessLog(isoDate = isoDate, stepGoal = goal)
            val updated = existing.copy(caloriesIntake = (existing.caloriesIntake + delta).coerceIn(0, 15_000), stepGoal = goal)
            records.put(FitnessRecord(dailyKey(isoDate), fitnessJson.encodeToString(updated)))
        }
    }

    override suspend fun setFollowersEnabled(enabled: Boolean) {
        preferences.edit { it[followersEnabledKey] = enabled }
        if (enabled) {
            database.withTransaction {
                val hasFollowers = records.snapshot().any { it.key == followersKey }
                if (!hasFollowers) {
                    records.put(FitnessRecord(followersKey, fitnessJson.encodeToString(GamificationEngine.defaultLocalCircle())))
                }
            }
        }
    }

    override suspend fun addFollowerBuddy(name: String, role: String) {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotBlank()) { "Enter a name for your accountability buddy." }
        val cleanRole = role.trim().take(40).ifBlank { "Workout buddy" }
        val initials = cleanName.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifBlank { "FB" }
        database.withTransaction {
            val current = readFollowers()
            val updated = current + FollowerBuddy(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                role = cleanRole,
                avatarInitials = initials,
                weeklyWorkouts = 1,
                weeklyCalories = 180,
                cheeredToday = false,
            )
            records.put(FitnessRecord(followersKey, fitnessJson.encodeToString(updated)))
        }
    }

    override suspend fun removeFollowerBuddy(id: String) {
        database.withTransaction {
            val updated = readFollowers().filterNot { it.id == id }
            records.put(FitnessRecord(followersKey, fitnessJson.encodeToString(updated)))
        }
    }

    override suspend fun toggleBuddyCheer(id: String) {
        database.withTransaction {
            val updated = readFollowers().map { buddy ->
                if (buddy.id == id) buddy.copy(cheeredToday = !buddy.cheeredToday) else buddy
            }
            records.put(FitnessRecord(followersKey, fitnessJson.encodeToString(updated)))
        }
    }

    override suspend fun toggleActivityCheer(activityId: String) {
        database.withTransaction {
            val current = records.snapshot().firstOrNull { it.key == cheersKey }
                ?.let { runCatching { fitnessJson.decodeFromString<Set<String>>(it.json) }.getOrNull() }
                .orEmpty()
            val updated = if (activityId in current) current - activityId else current + activityId
            records.put(FitnessRecord(cheersKey, fitnessJson.encodeToString(updated)))
        }
    }

    override suspend fun exportBackup(): BackupExport = withContext(Dispatchers.Default) {
        val current = records.snapshot().toFitnessState()
        exportWithinLimit(
            FitnessBackup(
                version = 1,
                profile = current.profile,
                workouts = current.history + listOfNotNull(current.draft),
                restSeconds = restSeconds.first(),
                gpsSessions = current.gpsSessions,
                dailyLogs = current.dailyLogs.values.sortedBy { it.isoDate },
            ),
        )
    }

    override suspend fun importBackup(contents: String): BackupImport {
        val backup = withContext(Dispatchers.Default) { decodeBackup(contents) }
        val imported = database.withTransaction {
            val current = records.snapshot().toFitnessState()
            if (current.profile == null && backup.profile != null) {
                records.put(FitnessRecord(profileKey, fitnessJson.encodeToString(backup.profile)))
            }
            val workouts = workoutsToImport(current, backup)
            workouts.forEach { putWorkout(it) }
            val routes = gpsSessionsToImport(current, backup)
            routes.forEach { records.put(FitnessRecord(gpsKey(it.id), fitnessJson.encodeToString(it))) }
            val days = dailyLogsToImport(current, backup)
            days.forEach { records.put(FitnessRecord(dailyKey(it.isoDate), fitnessJson.encodeToString(it))) }
            BackupImport(workouts.size, routes.size, days.size)
        }
        preferences.edit { settings -> if (settings[restKey] == null) settings[restKey] = backup.restSeconds }
        return imported
    }

    private suspend fun putWorkout(workout: Workout) {
        records.put(FitnessRecord(workoutKey(workout.id), fitnessJson.encodeToString(workout)))
    }

    private suspend fun readFollowers(): List<FollowerBuddy> =
        records.snapshot().firstOrNull { it.key == followersKey }
            ?.let { runCatching { fitnessJson.decodeFromString<List<FollowerBuddy>>(it.json) }.getOrNull() }
            ?: GamificationEngine.defaultLocalCircle()
}

private fun List<FitnessRecord>.toFitnessState(): FitnessState {
    val profile = firstOrNull { it.key == profileKey }?.let {
        runCatching { fitnessJson.decodeFromString<Profile>(it.json) }.getOrNull()
    }
    val workouts = filter { it.key.startsWith("workout/") }.mapNotNull {
        runCatching { fitnessJson.decodeFromString<Workout>(it.json) }.getOrNull()
    }
    val gps = filter { it.key.startsWith("gps/") }.mapNotNull {
        runCatching { fitnessJson.decodeFromString<GpsSession>(it.json) }.getOrNull()
    }.sortedByDescending { it.startedAt }
    val daily = filter { it.key.startsWith("daily/") }.mapNotNull {
        runCatching { fitnessJson.decodeFromString<DailyWellnessLog>(it.json) }.getOrNull()
    }.associateBy { it.isoDate }
    val followers = firstOrNull { it.key == followersKey }?.let {
        runCatching { fitnessJson.decodeFromString<List<FollowerBuddy>>(it.json) }.getOrNull()
    }.orEmpty()
    val cheers = firstOrNull { it.key == cheersKey }?.let {
        runCatching { fitnessJson.decodeFromString<Set<String>>(it.json) }.getOrNull()
    }.orEmpty()
    return FitnessState(
        profile = profile,
        draft = workouts.singleOrNull { it.finishedAt == null },
        history = workouts.filter { it.finishedAt != null }.sortedByDescending { it.finishedAt },
        gpsSessions = gps,
        dailyLogs = daily,
        followers = followers,
        cheeredWorkoutIds = cheers,
    )
}

internal fun Profile.trainingInputs() = copy(
    hiddenWorkouts = emptySet(),
    exerciseNotes = emptyMap(),
    unit = WeightUnit.LB,
    setupDate = null,
    personal = personal.copy(name = "", gender = "", photoJpegBase64 = null),
)

private fun FitnessState.activeWorkout(id: String): Workout = checkNotNull(draft?.takeIf { it.id == id }) {
    "This workout is no longer active."
}

internal fun FitnessState.validateGuidedPlan(requested: SessionPlan, engine: AlderPlanEngine): SessionPlan {
    val profile = checkNotNull(profile) { "Save your profile before starting a workout." }
    check(!profile.health.requiresCardiovascularClearance()) {
        "Get clinician clearance before starting a guided workout, then update your profile."
    }
    val checkIn = requested.initialCheckIn
    require(checkIn.jointPain != Severity.HIGH)
    if (requested.customMuscles.isNotEmpty()) {
        val chosen = requested.customMuscles.mapNotNull(MuscleGroup::fromKey).toSet()
        val regenerated = engine.customWorkout(profile, chosen, requested.minutes, history, checkIn).plan
        require(regenerated == requested)
        return requested
    }
    val currentPlan = guidedQuickWorkouts.asSequence()
        .filter { it.title == requested.title }
        .mapNotNull { engine.buildGuidedSession(it, profile, history, checkIn) }
        .firstOrNull { it == requested }
    return requireNotNull(currentPlan) { "This guided workout is no longer available for your current selections." }
}

private fun Workout.finish(endedEarly: Boolean) = copy(
    finishedAt = maxOf(startedAt, System.currentTimeMillis(), sets.maxOfOrNull { it.loggedAt } ?: startedAt),
    endedEarly = endedEarly,
    recordedDifficulty = averageRecordedDifficulty(),
)

internal fun archiveGymWorkout(workout: Workout, now: Long): Workout {
    if (workout.finishedAt != null || workout.plan.exercises.all { HomeTraining.supports(it.exercise.id) }) return workout
    return workout.copy(
        finishedAt = maxOf(now, workout.startedAt, workout.sets.maxOfOrNull { it.loggedAt } ?: workout.startedAt),
        endedEarly = true,
    )
}
