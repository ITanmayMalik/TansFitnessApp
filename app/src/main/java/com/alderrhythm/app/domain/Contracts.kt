package com.alderrhythm.app.domain

import kotlinx.coroutines.flow.Flow

const val MAX_BACKUP_CHARS = 25_000_000

data class BackupExport(val contents: String, val routeMapsOmitted: Int)

data class BackupImport(val workouts: Int, val routes: Int, val days: Int)

interface PlanEngine {
    fun weekly(profile: Profile, history: List<Workout>): WeeklyPlan

    /** Always provides a readable home-plan preview even when clinician clearance is pending. */
    fun previewWeekly(profile: Profile, history: List<Workout>): WeeklyPlan = weekly(profile, history)

    fun session(profile: Profile, dayIndex: Int, checkIn: CheckIn, history: List<Workout>): SessionPlan?

    fun alternatives(
        profile: Profile,
        workout: Workout,
        slot: Int,
        history: List<Workout>,
    ): List<Prescription>
}

interface FitnessRepository {
    val state: Flow<FitnessState>

    /** Ends an existing session and keeps its logged sets when training inputs change. */
    suspend fun saveProfile(profile: Profile)

    suspend fun updateExercisePreference(exerciseId: String, preference: ExercisePreference)
    suspend fun rateWorkoutExercises(workoutId: String, reaction: ExerciseReaction?)

    /** Hides a guided workout the user dislikes, or brings it back. */
    suspend fun setWorkoutHidden(guidedId: String, hidden: Boolean)

    suspend fun setRestSeconds(seconds: Int)

    suspend fun setReducedMotion(enabled: Boolean)

    suspend fun setThemeMode(mode: String)

    suspend fun setRestDay(isoDate: String?)

    suspend fun startWorkout(dayIndex: Int, checkIn: CheckIn): Workout

    suspend fun startCustomWorkout(plan: SessionPlan): Workout

    suspend fun startRestorativeSession(): Workout

    suspend fun substitute(workoutId: String, slot: Int, exerciseId: String)

    suspend fun skipMovement(workoutId: String, slot: Int)

    suspend fun unskipMovement(workoutId: String, slot: Int)

    /** Adds a finished activity done at [at] (now when null). */
    suspend fun logQuickActivity(title: String, exercise: Exercise, seconds: Int, at: Long? = null)

    /** Saves the user's note for an exercise. A blank note removes it. */
    suspend fun setExerciseNote(exerciseId: String, note: String)

    /** Corrects a logged set of the active workout. [loggedAt] guards against editing a set that has since changed. */
    suspend fun updateSet(workoutId: String, slot: Int, index: Int, loggedAt: Long, load: Load, amount: Int)

    /** Takes a wrongly logged set out of the active workout. */
    suspend fun removeSet(workoutId: String, slot: Int, index: Int, loggedAt: Long)

    suspend fun beginWorkout(workoutId: String)
    suspend fun adjustWorkout(workoutId: String, adjustment: WorkoutAdjustment)
    suspend fun updateWorkoutLoad(workoutId: String, slot: Int, expectedExerciseId: String, load: Load)

    suspend fun recordSet(
        workoutId: String,
        slot: Int,
        expectedExerciseId: String,
        expectedSetsInSlot: Int,
        load: Load,
        amount: Int,
        effort: Int?,
    )

    /** [feedback]: -1 too easy, 0 just right, 1 too hard. It also nudges the difficulty of future plans. */
    suspend fun finishWorkout(workoutId: String, feedback: Int? = null)

    suspend fun saveGpsSession(session: GpsSession)

    suspend fun updateSteps(isoDate: String, steps: Int)

    suspend fun addSteps(isoDate: String, delta: Int)

    suspend fun setStepGoal(goal: Int)

    suspend fun updateCaloriesIntake(isoDate: String, calories: Int)

    suspend fun addCaloriesIntake(isoDate: String, delta: Int)

    suspend fun setFollowersEnabled(enabled: Boolean)

    suspend fun addFollowerBuddy(name: String, role: String)

    suspend fun removeFollowerBuddy(id: String)

    suspend fun toggleBuddyCheer(id: String)

    suspend fun toggleActivityCheer(activityId: String)

    suspend fun exportBackup(): BackupExport

    /** Merges workouts by ID and adopts the backup profile only when no profile exists. */
    suspend fun importBackup(contents: String): BackupImport
}
