package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

/** Only equivalent equipment and movement variants share a preference. */
internal fun exercisePreferenceId(id: String): String = when (id) {
    "Dumbbell_Bench_Press" -> "dumbbell-bench"
    "Dumbbell_Floor_Press" -> "dumbbell-floor"
    "Bodyweight_Squat" -> "bodyweight-squat"
    "Barbell_Deadlift" -> "barbell-deadlift"
    "Goblet_Squat" -> "kettlebell-goblet-squat"
    "Hammer_Curls" -> "hammer-curl"
    "Plank" -> "plank"
    "Pushups" -> "pushup"
    "Arm_Circles" -> "arm-circles"
    "Bicycling_Stationary" -> "bike"
    "Butt_Lift_Bridge" -> "glute-bridge"
    else -> id
}

internal fun Profile.preferenceFor(id: String): ExercisePreference =
    exercisePreferences[exercisePreferenceId(id)] ?: ExercisePreference()

internal fun Workout.ratedExerciseIds(): Set<String> = sets.asSequence()
    .map { it.exercise.id }
    .filter { plannableMovementById(it)?.role == MovementRole.MAIN && HomeTraining.canPlan(it) }
    .toSet()

/** A direct exercise vote wins over a workout vote. Stars and votes are independent. */
internal fun Profile.withWorkoutExerciseReactions(history: List<Workout>): Profile {
    val preferences = exercisePreferences.toMutableMap()
    history.asSequence()
        .filter { it.finishedAt != null && it.exerciseReaction != null }
        .sortedByDescending { it.exerciseReactionAt ?: it.finishedAt }
        .forEach { workout ->
            workout.ratedExerciseIds().map(::exercisePreferenceId).forEach { id ->
                val current = preferences[id] ?: ExercisePreference()
                if (current.reaction == null && !current.reactionOverride) preferences[id] = current.copy(reaction = workout.exerciseReaction)
            }
        }
    return if (preferences == exercisePreferences) this else copy(exercisePreferences = preferences)
}

internal fun Profile.withWorkoutHidden(guidedId: String, hidden: Boolean): Profile =
    copy(hiddenWorkouts = if (hidden) hiddenWorkouts + guidedId else hiddenWorkouts - guidedId)

/** Puts the best alternative in place of a disliked exercise that has not been started in this workout. */
internal fun Workout.replacingDisliked(exerciseId: String, profile: Profile, history: List<Workout>, engine: AlderPlanEngine): Workout {
    val id = exercisePreferenceId(exerciseId)
    val slot = plan.exercises.indexOfFirst { exercisePreferenceId(it.exercise.id) == id }
    if (slot < 0 || slot in skippedSlots || sets.any { it.slot == slot }) return this
    val replacement = engine.alternatives(profile, this, slot, history)
        .firstOrNull { profile.withWorkoutExerciseReactions(history).exerciseReaction(it.exercise.id) != ExerciseReaction.LESS }
        ?: return this
    val updated = plan.copy(exercises = plan.exercises.toMutableList().apply { set(slot, replacement) })
    return copy(plan = updated.copy(plannedDifficulty = updated.averageDifficulty(profile)))
}

internal fun Profile.exerciseReaction(id: String) = preferenceFor(id).reaction

internal fun Profile.prefersExercise(id: String): Boolean {
    val preference = preferenceFor(id)
    return preference.reaction != ExerciseReaction.LESS &&
        (preference.starred || preference.reaction == ExerciseReaction.MORE)
}
