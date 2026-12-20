package com.alderrhythm.app.domain

import kotlinx.coroutines.flow.Flow

const val MAX_BACKUP_CHARS = 25_000_000

interface PlanEngine {
    fun weekly(profile: Profile, history: List<Workout>): WeeklyPlan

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

    suspend fun setRestSeconds(seconds: Int)

    suspend fun startWorkout(dayIndex: Int, checkIn: CheckIn): Workout

    suspend fun substitute(workoutId: String, slot: Int, exerciseId: String)

    suspend fun recordSet(
        workoutId: String,
        slot: Int,
        expectedExerciseId: String,
        expectedSetsInSlot: Int,
        load: Load,
        amount: Int,
        effort: Int,
    )

    suspend fun finishWorkout(workoutId: String)

    suspend fun exportBackup(): String

    /** Merges workouts by ID and adopts the backup profile only when no profile exists. */
    suspend fun importBackup(contents: String): Int
}
