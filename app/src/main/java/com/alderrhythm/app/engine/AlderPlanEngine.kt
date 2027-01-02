package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import java.util.BitSet

internal const val MAX_PRESCRIPTION_LOAD_OPTIONS = 128

private data class Exposure(val workout: Workout, val sets: List<SetLog>, val target: Prescription)
private data class Candidate(val movement: Movement, val loads: List<Load>, val exposures: List<Exposure>)

internal fun HealthFlags.requiresCardiovascularClearance(): Boolean =
    cardiovascularConcern && !cardiovascularCleared

/** The starting preference shown in Profile. Feedback changes the separate training target. */
internal fun Profile.level(): Int = (difficulty ?: experience.suggestedLevel()).coerceIn(0, 3)

/** Starting level suggested by experience, used to pre-select the choice in setup. */
internal fun Experience.suggestedLevel(): Int = when (this) {
    Experience.NEW -> 0
    Experience.RETURNING -> 1
    Experience.REGULAR -> 2
}

internal const val MAX_SESSIONS_PER_WEEK = 14

class AlderPlanEngine : PlanEngine {
    fun upcoming(profile: Profile, history: List<Workout>, start: java.time.LocalDate): List<ScheduledDay> =
        WeekSchedule.week(profile, weekly(profile, history).days, start)

    /** Null when the lift is unavailable, contraindicated or has no safe owned starting load. */
    fun suggestedLoad(
        profile: Profile, exerciseId: String, history: List<Workout> = emptyList(), checkIn: CheckIn = CheckIn(),
    ): Load? {
        val movement = plannableMovementById(exerciseId) ?: return null
        if (profile.health.requiresCardiovascularClearance() || checkIn.jointPain == Severity.HIGH) return null
        val lighter = checkIn.needsLighterSession(profile)
        val adjusted = profile.forLighterSession(lighter)
        val candidate = candidates(adjusted, movement.exercise.focus, trainingConstraints(profile, lighter),
            history, movement.role, forSwap = true).firstOrNull { it.movement.exercise.id == exerciseId } ?: return null
        val rx = prescribe(adjusted, candidate, lighter).withPreferredLoad(adjusted)
        return SessionPlan(0, movement.exercise.name, profile.minutesPerSession, listOf(rx), lighter)
            .applyCheckIn(adjusted, checkIn).exercises.single().load
    }

    internal fun customWorkout(
        profile: Profile, chosen: Set<MuscleGroup>, minutes: Int,
        history: List<Workout> = emptyList(), checkIn: CheckIn = CheckIn(),
    ): CustomWorkoutResult {
        if (chosen.isEmpty() || profile.health.requiresCardiovascularClearance() || checkIn.jointPain == Severity.HIGH)
            return CustomWorkoutResult(null, chosen)
        val duration = minutes.coerceIn(3, 120)
        val lighter = checkIn.needsLighterSession(profile)
        val adjusted = profile.copy(minutesPerSession = duration).withWorkoutExerciseReactions(history).forLighterSession(lighter)
        val constrained = trainingConstraints(adjusted, lighter)
        val options = Focus.entries.flatMap { candidates(adjusted, it, constrained, history, forSwap = true) }
            .filter { trainsOnlyPrimaryMuscles(it.movement.exercise.id, chosen) }
            .distinctBy { it.movement.exercise.id }
            .sortedBy { distanceToTarget(adjusted, it) }
            .map { prescribe(adjusted, it, lighter).withPreferredLoad(adjusted).withPersonalSetup(adjusted) }
        fun support(role: MovementRole, count: Int): List<Prescription> {
            val pool = rotatingSupport(adjusted, constrained, history, role)
                .filter { matchesWarmUpOrCoolDownMuscles(it.movement.exercise.id, chosen) }
            val exact = pool.filter { trainsOnlyPrimaryMuscles(it.movement.exercise.id, chosen) }
            val fresh = exact.leastRecent(history)
            return (fresh + exact).distinct().take(count).map { adjusted.withRest(prescribeTimedRole(it, 15 to 15)) }
        }
        return fitCustom(adjusted, chosen, duration, checkIn, options,
            support(MovementRole.WARM_UP, Int.MAX_VALUE), support(MovementRole.COOL_DOWN, Int.MAX_VALUE))
    }

    /**
     * The rest-day session: one warm-up move and one stretch that are safe for the user's joints, each done once.
     * Null when nothing suits.
     */
    internal fun restorativeSession(profile: Profile, history: List<Workout> = emptyList()): SessionPlan? {
        if (profile.health.requiresCardiovascularClearance()) return null
        val rated = profile.withWorkoutExerciseReactions(history)
        fun support(role: MovementRole, usual: String, seconds: Pair<Int, Int>): Prescription? =
            rotatingSupport(rated, true, history, role)
                .minByOrNull {
                    val id = it.movement.exercise.id
                    when {
                        rated.exerciseReaction(id) == ExerciseReaction.LESS -> 2
                        id == usual -> 0
                        else -> 1
                    }
                }
                ?.let { prescribeTimedRole(it, seconds) }
        val items = listOfNotNull(
            support(MovementRole.WARM_UP, "arm-circles", 45 to 60),
            support(MovementRole.COOL_DOWN, "cooldown-stretch", 60 to 120),
        )
        if (items.isEmpty()) return null
        return SessionPlan(dayIndex = 0, title = RESTORATIVE_TITLE, minutes = 5, exercises = items, lighter = true)
    }

    override fun weekly(profile: Profile, history: List<Workout>): WeeklyPlan {
        val health = profile.health
        if (health.requiresCardiovascularClearance()) {
            return WeeklyPlan(emptyList(), listOf("Get clinician clearance before starting this plan, then update your profile."))
        }
        val days = (0 until profile.daysPerWeek.coerceIn(1, MAX_SESSIONS_PER_WEEK)).mapNotNull {
            session(profile, it, CheckIn(), history)
        }
        val notices = buildList {
            add("Leave a recovery day between harder strength sessions. Breathe steadily and stop if discomfort increases.")
            add("Gradually build toward 2+ strength days and steady weekly walking or moderate movement at your own pace (WHC/BMS & NHS guidance).")
            if (health.boneDensityConcern) {
                add("Low-impact focus: avoids loaded spinal bending, hinging, and twisting.")
            }
            if (health.pelvicFloorSymptoms) add("Exhale during effort and keep it light. Stop if symptoms increase.")
            if (health.cardiovascularConcern) add("Follow your clinician’s limits. Keep your pace steady and conversational.")
            if (days.any { day -> strength.any { focus -> day.exercises.none { it.exercise.focus == focus } } }) {
                add("Some strength movements are omitted based on your equipment and joint selections.")
            }
        }
        return WeeklyPlan(days, notices)
    }

    override fun previewWeekly(profile: Profile, history: List<Workout>): WeeklyPlan {
        val regular = weekly(profile, history)
        if (regular.days.isNotEmpty()) return regular
        if (!profile.health.requiresCardiovascularClearance()) return regular
        val clearedCopy = profile.copy(health = profile.health.copy(cardiovascularCleared = true))
        val preview = weekly(clearedCopy, history)
        return preview.copy(
            notices = listOf("Clinician clearance needed before starting. Below is a preview of your tailored home plan. Confirm clearance in Profile when ready.") +
                preview.notices,
        )
    }

    override fun session(profile: Profile, dayIndex: Int, checkIn: CheckIn, history: List<Workout>): SessionPlan? =
        baseSession(profile, dayIndex, checkIn, history)?.applyCheckIn(profile, checkIn)

    private fun baseSession(profile: Profile, dayIndex: Int, checkIn: CheckIn, history: List<Workout>): SessionPlan? {
        if (dayIndex !in 0 until profile.daysPerWeek.coerceIn(1, MAX_SESSIONS_PER_WEEK)) return null
        if (profile.health.requiresCardiovascularClearance()) return null
        if (checkIn.jointPain == Severity.HIGH) return null
        val lighter = checkIn.needsLighterSession(profile)
        val constraints = trainingConstraints(profile, lighter || checkIn.jointPain == Severity.MODERATE)
        val adjusted = profile.withWorkoutExerciseReactions(history).forLighterSession(lighter)
        if ((adjusted.sessionTarget() >= 3.5 && !lighter) || adjusted.workoutStyle != WorkoutStyle.BALANCED) {
            return structuredSession(adjusted, dayIndex, constraints, history, lighter)?.withPersonalSetup(adjusted)
        }
        val minutes = profile.minutesPerSession.coerceIn(5, 120)
        val warmUps = pickRoleMovements(
            adjusted, MovementRole.WARM_UP, ALL_SUPPORT,
            constraints, history, dayIndex, if (lighter) 30 to 45 else 45 to 60,
        )
        val mainExercises = Focus.entries.mapNotNull { focus ->
            val candidates = candidates(adjusted, focus, constraints, history, MovementRole.MAIN)
            val chosen = if (focus in strength && candidates.size > 2) {
                when (dayIndex) {
                    0 -> candidates.first()
                    1 -> candidates[1]
                    else -> candidates[dayIndex % candidates.size]
                }
            } else {
                candidates.firstOrNull()
            }
            pickWithPreferences(adjusted, candidates, chosen, dayIndex + focus.ordinal)
                ?.let { prescribe(adjusted, it, lighter) }
        }
        val coolDowns = pickRoleMovements(
            adjusted, MovementRole.COOL_DOWN, ALL_SUPPORT,
            constraints, history, dayIndex, if (lighter) 20 to 30 else 25 to 35,
        )
        val main = fillMain(adjusted, mainExercises, MIN_MAIN_EXERCISES, anyFocus, constraints, history, lighter)
        val planned = if (lighter) (minutes * 2 / 3).coerceAtLeast(5) else minutes
        val exercises = splitByTime(warmUps, main, coolDowns, planned, adjusted, lighter, cardioFirst = false)
        if (exercises.isEmpty()) return null
        return SessionPlan(
            dayIndex,
            if (lighter) "Lighter session" else "Strength & movement ${dayIndex + 1}",
            planned,
            exercises,
            lighter,
        ).withPersonalSetup(adjusted)
    }

    /** Every workout has 6 main exercises, or 7 when there is time for one more. */
    private fun mainCount(minutes: Int, lighter: Boolean): Int = if (!lighter && minutes >= 40) 7 else MIN_MAIN_EXERCISES

    /** Tops [main] up to [count] with other suitable exercises. Health, joint and equipment limits still win. */
    private fun fillMain(
        profile: Profile,
        main: List<Prescription>,
        count: Int,
        order: List<Focus>,
        constrained: Boolean,
        history: List<Workout>,
        lighter: Boolean,
    ): List<Prescription> {
        val result = main.toMutableList()
        if (result.size >= count) return result
        val pools = order.map { focus ->
            candidates(profile, focus, constrained, history)
                .filterTo(mutableListOf()) { option -> result.none { it.exercise.id == option.movement.exercise.id } }
        }
        fun add(pool: MutableList<Candidate>, pick: Candidate) {
            pool -= pick
            result += prescribe(profile, pick, lighter)
        }
        // A general workout takes one exercise per area in turn. A themed one stays with its own areas first.
        val perTurn = if (order === anyFocus) 1 else count
        do {
            val before = result.size
            for (pool in pools) repeat(perTurn) {
                if (result.size >= count) return result
                pickWithPreferences(profile, pool, pool.minByOrNull { distanceToTarget(profile, it) }, null)?.let { add(pool, it) }
            }
        } while (result.size > before)
        // Only disliked exercises are left. Use as few as possible, and exercises the user voted on directly last.
        for (direct in listOf(false, true)) do {
            val before = result.size
            for (pool in pools) {
                if (result.size >= MIN_MAIN_EXERCISES) return result
                pool.filter { profile.preferenceFor(it.movement.exercise.id).reactionOverride == direct }
                    .minByOrNull { distanceToTarget(profile, it) }?.let { add(pool, it) }
            }
        } while (result.size > before)
        return result
    }

    private fun pickRoleMovements(
        profile: Profile,
        role: MovementRole,
        count: Int,
        constrained: Boolean,
        history: List<Workout>,
        dayIndex: Int,
        range: Pair<Int, Int>,
        preferredFirstId: String? = null,
    ): List<Prescription> {
        val pool = rotatingSupport(profile, constrained, history, role)
        if (pool.isEmpty() || count <= 0) return emptyList()
        val chosenIds = mutableSetOf<String>()
        val result = mutableListOf<Prescription>()
        // A few moves stay out of the workout so each one can still be swapped.
        val most = (pool.size - SPARE_SWAPS).coerceAtLeast(minOf(pool.size, 2))
        repeat(minOf(count, most)) { idx ->
            val available = pool.filter { it.movement.exercise.id !in chosenIds }.leastRecent(history)
            if (available.isEmpty()) return@repeat
            val usual = if (idx == 0 && preferredFirstId != null) {
                available.firstOrNull { it.movement.exercise.id == preferredFirstId } ?: available.first()
            } else {
                available[(dayIndex + idx) % available.size]
            }
            val picked = pickWithPreferences(profile, available, usual, dayIndex + idx) ?: return@repeat
            chosenIds += picked.movement.exercise.id
            result += prescribeTimedRole(picked, range)
        }
        // Every workout needs one, so a disliked move is used only when nothing else suits.
        return result.ifEmpty {
            listOf(prescribeTimedRole(pool.minBy { profile.preferenceFor(it.movement.exercise.id).reactionOverride }, range))
        }
    }

    private fun rotatingSupport(profile: Profile, constrained: Boolean, history: List<Workout>, role: MovementRole) =
        candidates(profile, Focus.MOBILITY, constrained, history, role, forSwap = true)
            .filterNot { it.movement.impact }
            .distinctBy { it.movement.exercise.id }

    private fun List<Candidate>.leastRecent(history: List<Workout>): List<Candidate> {
        if (history.isEmpty()) return this
        val recent = history.filter { it.finishedAt != null }.sortedByDescending { it.finishedAt }.take(3)
        val groups = groupBy { candidate ->
            recent.indexOfFirst { workout ->
                workout.plan.exercises.any { it.exercise.id == candidate.movement.exercise.id }
            }.let { if (it < 0) Int.MAX_VALUE else it }
        }
        return groups.maxByOrNull { it.key }?.value.orEmpty()
    }

    private fun styleTemplate(style: WorkoutStyle, dayIndex: Int): Pair<String, List<Focus>> = when (style) {
        WorkoutStyle.BALANCED -> when (dayIndex % 4) {
            0 -> "Lower body & core" to listOf(Focus.LOWER_BODY, Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.LOWER_BODY, Focus.BALANCE)
            1 -> "Upper body & core" to listOf(Focus.PUSH, Focus.PULL, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.PUSH, Focus.PULL)
            2 -> "Full body" to listOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.BALANCE, Focus.LOWER_BODY, Focus.PULL)
            else -> "Back, legs & core" to listOf(Focus.PULL, Focus.LOWER_BODY, Focus.CORE, Focus.PUSH, Focus.BALANCE, Focus.PULL, Focus.LOWER_BODY)
        }
        WorkoutStyle.STRENGTH -> when (dayIndex % 4) {
            0 -> "Lower body strength" to listOf(Focus.LOWER_BODY, Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.LOWER_BODY, Focus.PULL)
            1 -> "Upper body strength" to listOf(Focus.PUSH, Focus.PULL, Focus.PUSH, Focus.PULL, Focus.LOWER_BODY, Focus.PUSH, Focus.PULL)
            2 -> "Full body strength" to listOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.LOWER_BODY, Focus.CORE, Focus.PUSH, Focus.PULL)
            else -> "Pull & legs strength" to listOf(Focus.PULL, Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.LOWER_BODY, Focus.PUSH, Focus.CORE)
        }
        WorkoutStyle.FULL_BODY -> when (dayIndex % 4) {
            0 -> "Full body A" to listOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.LOWER_BODY, Focus.PUSH, Focus.PULL)
            1 -> "Full body B" to listOf(Focus.PUSH, Focus.LOWER_BODY, Focus.PULL, Focus.CORE, Focus.BALANCE, Focus.LOWER_BODY, Focus.PULL)
            2 -> "Full body C" to listOf(Focus.PULL, Focus.LOWER_BODY, Focus.PUSH, Focus.CORE, Focus.MOBILITY, Focus.LOWER_BODY, Focus.PUSH)
            else -> "Full body D" to listOf(Focus.LOWER_BODY, Focus.PULL, Focus.PUSH, Focus.CORE, Focus.CARDIO, Focus.PULL, Focus.LOWER_BODY)
        }
        WorkoutStyle.UPPER_LOWER -> if (dayIndex % 2 == 0) {
            "Upper body" to listOf(Focus.PUSH, Focus.PULL, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.PULL, Focus.PUSH)
        } else {
            "Lower body" to listOf(Focus.LOWER_BODY, Focus.LOWER_BODY, Focus.LOWER_BODY, Focus.CORE, Focus.BALANCE, Focus.LOWER_BODY, Focus.CORE)
        }
        WorkoutStyle.CORE_MOBILITY -> when (dayIndex % 3) {
            0 -> "Core & stability" to listOf(Focus.CORE, Focus.BALANCE, Focus.MOBILITY, Focus.LOWER_BODY, Focus.CORE, Focus.BALANCE, Focus.PULL)
            1 -> "Mobility & posture" to listOf(Focus.MOBILITY, Focus.PULL, Focus.CORE, Focus.BALANCE, Focus.PUSH, Focus.PULL, Focus.CORE)
            else -> "Core, balance & flow" to listOf(Focus.CORE, Focus.BALANCE, Focus.PULL, Focus.MOBILITY, Focus.LOWER_BODY, Focus.CORE, Focus.BALANCE)
        }
        WorkoutStyle.CARDIO_CONDITIONING -> when (dayIndex % 3) {
            0 -> "Cardio & full body" to listOf(Focus.CARDIO, Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.LOWER_BODY, Focus.BALANCE)
            1 -> "Endurance & legs" to listOf(Focus.CARDIO, Focus.LOWER_BODY, Focus.CORE, Focus.LOWER_BODY, Focus.BALANCE, Focus.LOWER_BODY, Focus.CORE)
            else -> "Conditioning mix" to listOf(Focus.CARDIO, Focus.PUSH, Focus.PULL, Focus.LOWER_BODY, Focus.CORE, Focus.LOWER_BODY, Focus.PULL)
        }
    }

    /** Structured session: 1-2 warm-ups, 6-7 main exercises, and 1 cool-down. */
    private fun structuredSession(
        profile: Profile,
        dayIndex: Int,
        constrained: Boolean,
        history: List<Workout>,
        lighter: Boolean,
    ): SessionPlan? {
        val minutes = profile.minutesPerSession.coerceIn(5, 120)
        val (baseTitle, template) = styleTemplate(profile.workoutStyle, dayIndex)
        val title = if (lighter) "Lighter $baseTitle" else baseTitle
        val targetMain = mainCount(minutes, lighter)
        val slots = template.take(targetMain)
        val warmUps = pickRoleMovements(
            profile, MovementRole.WARM_UP, ALL_SUPPORT,
            constrained, history, dayIndex, if (lighter) 30 to 45 else 45 to 60,
        )
        val used = mutableSetOf<String>()
        val round = dayIndex / 4
        var main = mutableListOf<Prescription>()
        for ((slotIndex, focus) in slots.withIndex()) {
            val chosenFocusOptions = candidates(profile, focus, constrained, history, MovementRole.MAIN)
                .filter { it.movement.exercise.id !in used }
            val options = if (chosenFocusOptions.isNotEmpty()) chosenFocusOptions else {
                anyFocus.asSequence()
                    .flatMap { fb -> candidates(profile, fb, constrained, history, MovementRole.MAIN).asSequence() }
                    .filter { it.movement.exercise.id !in used }
                    .toList()
            }
            if (options.isEmpty()) continue
            val ranked = options.sortedBy { distanceToTarget(profile, it) }
            val top = ranked.takeWhile { distanceToTarget(profile, it) <= distanceToTarget(profile, ranked.first()) + 0.35 }
            val rotation = round + slotIndex + dayIndex
            val pick = pickWithPreferences(profile, options, top[rotation % top.size], rotation) ?: continue
            used += pick.movement.exercise.id
            main += prescribe(profile, pick, lighter)
        }
        if (profile.health.cardiovascularConcern && main.none { it.exercise.focus == Focus.CARDIO } && minutes >= 20) {
            val cardio = candidates(profile, Focus.CARDIO, constrained, history, MovementRole.MAIN)
                .firstOrNull {
                    it.movement.exercise.id !in used && profile.exerciseReaction(it.movement.exercise.id) != ExerciseReaction.LESS
                }
                ?.let { prescribe(profile, it, lighter) }
            if (cardio != null) {
                if (main.size >= targetMain && main.isNotEmpty()) {
                    main[main.lastIndex] = cardio
                } else {
                    main += cardio
                }
            }
        }
        main = fillMain(profile, main, targetMain, anyFocus, constrained, history, lighter).toMutableList()
        val coolDowns = pickRoleMovements(
            profile, MovementRole.COOL_DOWN, ALL_SUPPORT,
            constrained, history, dayIndex, if (lighter) 20 to 30 else 25 to 35,
        )
        val planned = if (lighter) (minutes * 2 / 3).coerceAtLeast(5) else minutes
        val exercises = splitByTime(warmUps, main, coolDowns, planned, profile, lighter,
            cardioFirst = profile.workoutStyle == WorkoutStyle.CARDIO_CONDITIONING)
        if (exercises.isEmpty()) return null
        return SessionPlan(
            dayIndex,
            title,
            planned,
            exercises,
            lighter = lighter,
        )
    }

    override fun alternatives(profile: Profile, workout: Workout, slot: Int, history: List<Workout>): List<Prescription> {
        if (profile.health.requiresCardiovascularClearance()) return emptyList()
        if (workout.checkIn.jointPain == Severity.HIGH) return emptyList()
        val current = workout.plan.exercises.getOrNull(slot) ?: return emptyList()
        val lighter = workout.plan.lighter || workout.checkIn.needsLighterSession(profile)
        val role = plannableMovementById(current.exercise.id)?.role ?: MovementRole.MAIN
        val adjusted = profile.withWorkoutExerciseReactions(history).forLighterSession(lighter)
        val currentDifficulty = profile.exerciseDifficulty(current)
        val inWorkout = workout.plan.exercises.map { it.exercise.id }.toSet()
        val chosen = workout.plan.customMuscles.mapNotNull(MuscleGroup::fromKey).toSet()
        // Preserve coverage this slot actually provided. An unreachable selection must not block every swap.
        val required = if (chosen.isEmpty() || role != MovementRole.MAIN) emptySet() else {
            val elsewhere = workout.plan.exercises.filterIndexed { i, _ -> i != slot && i !in workout.skippedSlots }
                .filter { plannableMovementById(it.exercise.id)?.role == MovementRole.MAIN }
                .flatMap { musclesFor(it.exercise)?.primary.orEmpty() }.toSet()
            musclesFor(current.exercise)?.primary.orEmpty() - elsewhere
        }
        fun options(focus: Focus) = candidates(adjusted, focus, trainingConstraints(profile, lighter), history, role, forSwap = true)
            .filter { candidate ->
                val id = candidate.movement.exercise.id
                id !in inWorkout && when {
                    role != MovementRole.MAIN -> !candidate.movement.impact &&
                        (chosen.isEmpty() || trainsOnlyPrimaryMuscles(id, chosen))
                    chosen.isEmpty() -> true
                    else -> trainsOnlyPrimaryMuscles(id, chosen) && musclesFor(id)?.primary.orEmpty().containsAll(required)
                }
            }
        fun Candidate.disliked() = adjusted.exerciseReaction(movement.exercise.id) == ExerciseReaction.LESS
        fun List<Candidate>.prescribed() = map { candidate ->
                when (role) {
                    MovementRole.WARM_UP -> prescribeTimedRole(candidate, if (lighter) 30 to 45 else 45 to 60)
                    MovementRole.COOL_DOWN -> prescribeTimedRole(candidate, if (lighter) 20 to 30 else 25 to 35)
                    MovementRole.MAIN -> prescribe(adjusted, candidate, lighter)
                }.withTimeOf(current).withPreferredLoad(adjusted).withPersonalSetup(profile).let(adjusted::withRest)
        }.sortedBy {
            kotlin.math.abs(adjusted.exerciseDifficulty(it) - currentDifficulty) -
                if (adjusted.prefersExercise(it.exercise.id)) 0.5 else 0.0
        }
        val (disliked, same) = options(current.exercise.focus).partition { it.disliked() }
        val best = same.prescribed().take(MAX_ALTERNATIVES)
        if (best.size >= MIN_ALTERNATIVES) return best
        // Too few for this area: add other areas, then disliked exercises, so there is always a real choice.
        // Keep support swaps in their original phase.
        val others = when (role) {
            MovementRole.MAIN -> (anyFocus - current.exercise.focus - Focus.CARDIO).flatMap { options(it) }
            MovementRole.WARM_UP, MovementRole.COOL_DOWN -> emptyList()
        }.filterNot { it.disliked() }
        return (best + others.prescribed() + disliked.prescribed()).take(MIN_ALTERNATIVES)
    }

    /** A swap takes over the time planned for the exercise it replaces, so the workout keeps its length. */
    private fun Prescription.withTimeOf(current: Prescription): Prescription = when {
        exercise.focus == current.exercise.focus && exercise.focus !in strength && exercise.targetUnit == current.exercise.targetUnit ->
            copy(sets = current.sets, minimum = current.minimum, maximum = current.maximum)
        else -> copy(sets = if (exercise.focus in strength) minOf(sets, current.sets) else current.sets)
    }

    /** Builds a guided workout using the same load, health and training limits as the weekly plan. */
    internal fun buildGuidedSession(
        quick: GuidedQuickWorkout, profile: Profile, history: List<Workout>, checkIn: CheckIn = CheckIn(),
    ): SessionPlan? {
        if (profile.health.requiresCardiovascularClearance() || checkIn.jointPain == Severity.HIGH) return null
        val lighter = checkIn.needsLighterSession(profile)
        val planning = profile.withWorkoutExerciseReactions(history).forLighterSession(lighter)
        val plan = guidedPlan(quick, planning, history, trainingConstraints(profile, lighter)) ?: return null
        val ready = if (!lighter) plan else plan.copy(lighter = true).let {
            it.revised(planning, it.exercises.map { rx ->
                if (plannableMovementById(rx.exercise.id)?.role != MovementRole.MAIN) rx
                else planning.withRest(rx.copy(sets = 1, minimum = minOf(rx.minimum, if (rx.exercise.targetUnit == TargetUnit.REPS) 4 else 30),
                    maximum = minOf(rx.maximum, if (rx.exercise.targetUnit == TargetUnit.REPS) 6 else 45)))
            })
        }
        return ready.applyCheckIn(planning, checkIn)
    }

    private fun guidedPlan(
        quick: GuidedQuickWorkout, planningProfile: Profile, history: List<Workout>, constrained: Boolean,
    ): SessionPlan? {
        if (quick.slots.isNotEmpty()) return buildTargetedSession(quick, planningProfile, history, constrained)
        val short = quick.gentle
        val used = mutableSetOf<String>()
        val built = quick.exerciseIds.mapNotNull { id ->
            val movement = movementById(id) ?: return@mapNotNull null
            if (!HomeTraining.canPlan(id)) return@mapNotNull null
            val options = candidates(planningProfile, movement.exercise.focus, constrained, history, movement.role)
                .filter { it.movement.exercise.id !in used }
            val usual = options.firstOrNull { it.movement.exercise.id == id }
                ?: options.minByOrNull { distanceToTarget(planningProfile, it) }
            val chosen = pickWithPreferences(planningProfile, options, usual, rotation = null)
                ?: return@mapNotNull null
            used += chosen.movement.exercise.id
            when (chosen.movement.role) {
                MovementRole.WARM_UP -> prescribeTimedRole(chosen, 30 to 45)
                MovementRole.COOL_DOWN -> prescribeTimedRole(chosen, 25 to 45)
                MovementRole.MAIN -> {
                    val work = prescribe(planningProfile, chosen, false)
                    when {
                        work.exercise.focus == Focus.CARDIO ->
                            work.copy(minimum = 60, maximum = (quick.minutes * 12).coerceIn(60, 240))
                        short -> work.copy(sets = 1)
                        else -> work
                    }
                }
            }
        }
        fun withRole(role: MovementRole) = built.filter { plannableMovementById(it.exercise.id)?.role == role }
        // The listed moves come first; others follow so each one runs a single round.
        val warmUps = (withRole(MovementRole.WARM_UP).take(2).filterUnlessRecent(history) +
            pickRoleMovements(planningProfile, MovementRole.WARM_UP, ALL_SUPPORT, constrained, history, dayIndex = 0, range = 30 to 45))
            .distinctBy { it.exercise.id }
        val coolDowns = (withRole(MovementRole.COOL_DOWN).take(1).filterUnlessRecent(history) +
            pickRoleMovements(planningProfile, MovementRole.COOL_DOWN, ALL_SUPPORT, constrained, history, dayIndex = 0, range = 25 to 45))
            .distinctBy { it.exercise.id }
        val main = fillMain(planningProfile, withRole(MovementRole.MAIN), mainCount(quick.minutes, false),
            quick.fillOrder(), constrained, history, lighter = false)
            .map { if (short) it.copy(sets = 1) else it }
        if (main.isEmpty()) return null
        return SessionPlan(0, quick.title, quick.minutes.coerceIn(5, 60),
            splitByTime(warmUps, main, coolDowns, quick.minutes, planningProfile, short, cardioFirst = quick.category == "Cardio"),
            lighter = short, guidedId = quick.id)
            .withPersonalSetup(planningProfile)
    }

    private fun List<Prescription>.filterUnlessRecent(history: List<Workout>): List<Prescription> {
        val recent = history.filter { it.finishedAt != null }.sortedByDescending { it.finishedAt }.take(3)
            .flatMap { it.plan.exercises }.map { it.exercise.id }.toSet()
        return filterNot { it.exercise.id in recent }
    }

    private fun buildTargetedSession(
        quick: GuidedQuickWorkout,
        profile: Profile,
        history: List<Workout>,
        constrained: Boolean,
    ): SessionPlan? {
        val allowed = Focus.entries.flatMap { candidates(profile, it, constrained, history) }
            .associateBy { it.movement.exercise.id }
        val used = mutableSetOf<String>()
        val main = quick.slots.mapIndexedNotNull { index, slot ->
            val options = slot.mapNotNull(allowed::get).filter { it.movement.exercise.id !in used }
            val usual = options.minByOrNull { distanceToTarget(profile, it) + if (it.movement.gear == Gear.NONE) 0.15 else 0.0 }
            val selected = pickWithPreferences(profile, options, usual, index)
            if (options.isEmpty() && index == 0) return null
            selected?.let {
                used.add(it.movement.exercise.id)
                prescribe(profile, it, false)
            }
        }
        val full = fillMain(profile, main, mainCount(quick.minutes, false), quick.fillOrder(), constrained, history, lighter = false)
        if (full.isEmpty()) return null
        val warmupId = if (quick.category == "Legs") "glute-bridge" else "arm-circles"
        val warmUps = pickRoleMovements(
            profile, MovementRole.WARM_UP, ALL_SUPPORT,
            constrained, history, dayIndex = 0, range = 35 to 45, preferredFirstId = warmupId,
        )
        val coolDowns = pickRoleMovements(
            profile, MovementRole.COOL_DOWN, ALL_SUPPORT,
            constrained, history, dayIndex = 0, range = 25 to 35,
        )
        return SessionPlan(0, quick.title, quick.minutes,
            splitByTime(warmUps, full, coolDowns, quick.minutes, profile, lighter = false, cardioFirst = false), guidedId = quick.id)
            .withPersonalSetup(profile)
    }

    /**
     * Preference ranks exercises only after the slot, equipment and safety filters have run.
     * Returns null when every option is disliked, so the slot goes to something else.
     */
    private fun pickWithPreferences(
        profile: Profile,
        options: List<Candidate>,
        usual: Candidate?,
        rotation: Int?,
    ): Candidate? {
        if (usual == null || profile.exercisePreferences.isEmpty()) return usual
        val usualId = usual.movement.exercise.id
        val liked = options.filter { profile.prefersExercise(it.movement.exercise.id) }
        if (profile.exerciseReaction(usualId) == ExerciseReaction.LESS) {
            return liked.minByOrNull { distanceToTarget(profile, it) }
                ?: options.filter { profile.exerciseReaction(it.movement.exercise.id) != ExerciseReaction.LESS }
                    .minByOrNull { distanceToTarget(profile, it) }
        }
        // Keep ordinary variety. On some slots, a similarly difficult favorite wins the tie.
        if (rotation == null || rotation % 3 != 0 || profile.prefersExercise(usualId)) return usual
        val acceptableDistance = distanceToTarget(profile, usual) + 0.75
        return liked.filter { distanceToTarget(profile, it) <= acceptableDistance }
            .minByOrNull { distanceToTarget(profile, it) } ?: usual
    }

    private fun equipmentPreferenceRank(pref: EquipmentPreference, gear: Gear): Int = when (pref) {
        EquipmentPreference.BALANCED -> 0
        EquipmentPreference.MORE_DUMBBELLS -> when {
            gear == Gear.DUMBBELL -> 0
            gear != Gear.NONE -> 1
            else -> 2
        }
        EquipmentPreference.MORE_KETTLEBELLS -> when {
            gear == Gear.KETTLEBELL -> 0
            gear != Gear.NONE -> 1
            else -> 2
        }
        EquipmentPreference.MORE_EQUIPMENT -> if (gear != Gear.NONE) 0 else 1
        EquipmentPreference.MOSTLY_BODYWEIGHT -> when (gear) {
            Gear.NONE -> 0
            Gear.BAND -> 1
            else -> 2
        }
    }

    private fun distanceToTarget(profile: Profile, candidate: Candidate): Double {
        val score = profile.planningDifficulty(candidate.movement.exercise.id, preferredLoad(profile, candidate))
        val target = profile.sessionTarget()
        val base = kotlin.math.abs(score - target) + (score - target).coerceAtLeast(0.0) * 0.5
        if (profile.equipmentPreference == EquipmentPreference.BALANCED || trainingConstraints(profile, false)) return base
        val bonus = when (equipmentPreferenceRank(profile.equipmentPreference, candidate.movement.gear)) {
            0 -> 1.2
            1 -> 0.4
            else -> 0.0
        }
        return base - bonus
    }

    private fun preferredLoad(profile: Profile, candidate: Candidate): Load {
        val target = profile.sessionTarget()
        val id = candidate.movement.exercise.id
        val estimate = profile.estimatedMaxGrams(id)
        val known = id in profile.strength.reported || id in profile.strength.estimatedMaxGrams
        val fraction = when {
            profile.experience == Experience.NEW -> 0.40
            profile.experience == Experience.RETURNING -> 0.50
            known && target >= 8.0 -> 0.80
            else -> 0.60
        } - profile.startingAgeAdjustment() * 0.1
        if (estimate == null && (target < 3.5 || profile.experience == Experience.NEW ||
                candidate.movement.machine == Machine.HOME_GYM && candidate.movement.exercise.isIsolation()))
            return candidate.loads.first()
        return candidate.loads.lastOrNull {
            (estimate == null || (it.grams ?: 0) * it.pieces <= estimate * fraction) &&
                profile.planningDifficulty(id, it) <= target + 0.25
        } ?: candidate.loads.first()
    }

    private fun SessionPlan.withPersonalSetup(profile: Profile): SessionPlan {
        val plan = copy(exercises = exercises.map { it.withPreferredLoad(profile).withPersonalSetup(profile) })
        return plan.copy(plannedDifficulty = plan.averageDifficulty(profile), difficultyTarget = profile.sessionTarget())
    }

    private fun Prescription.withPersonalSetup(profile: Profile): Prescription {
        val height = profile.personal.heightCm ?: return this
        if (exercise.id != "incline-push") return this
        val supportHeight = (height * 0.55).toInt()
        return copy(exercise = exercise.copy(
            directions = exercise.directions + " A fixed support around $supportHeight cm is a starting point for your height.",
        ))
    }

    private fun prescribeTimedRole(candidate: Candidate, range: Pair<Int, Int>): Prescription =
        Prescription(candidate.movement.exercise, candidate.loads.first(), candidate.loads, 1, range.first, range.second)

    private fun candidates(
        profile: Profile,
        focus: Focus,
        constrained: Boolean,
        history: List<Workout>,
        role: MovementRole = MovementRole.MAIN,
        forSwap: Boolean = false,
    ): List<Candidate> {
        val finished = history.filter { it.finishedAt != null }.sortedByDescending { it.finishedAt }
        val lastFocusLoad = if (focus in strength) {
            finished.asSequence()
                .flatMap { it.sets.asSequence() }
                .firstOrNull { it.exercise.focus == focus && it.load.kind != LoadKind.BODYWEIGHT }
                ?.load
        } else null
        val pool = when {
            role == MovementRole.COOL_DOWN -> planPool + extraCoolDownMovements
            role == MovementRole.MAIN && profile.equipmentPreference in setOf(EquipmentPreference.MORE_KETTLEBELLS, EquipmentPreference.MORE_EQUIPMENT) ->
                planPool + extraEquipmentMovements
            else -> planPool
        }.let { usual ->
            fun Movement.sameKind() = this.role == role && exercise.focus == focus
            // A dislike in this area opens up every other exercise for it, and a liked one is always welcome.
            val wide = forSwap || usual.any { it.sameKind() && profile.exerciseReaction(it.exercise.id) == ExerciseReaction.LESS }
            usual + swapPool.filter { it !in usual && it.sameKind() && (wide || profile.prefersExercise(it.exercise.id)) }
        }
        return pool.asSequence()
            .filter { it.role == role }
            .filter { HomeTraining.canPlan(it.exercise.id) }
            .filter { it.exercise.focus == focus }
            .filter { movement ->
                val ceiling = if (constrained) minOf(profile.sessionTarget() + 1.5, 5.0) else profile.sessionTarget() + 1.5
                requireNotNull(ExerciseDifficultyCatalog.find(movement.exercise.id)).minimum <= ceiling
            }
            .filter { !it.spinalBending || !profile.health.boneDensityConcern }
            // Crunches and twists push down on the pelvic floor.
            .filter { !(it.spinalBending && focus == Focus.CORE && profile.health.pelvicFloorSymptoms) }
            .filter { !it.impact || !constrained }
            .filter { !it.impact || (!profile.health.pelvicFloorSymptoms && (!profile.health.boneDensityConcern || profile.health.boneImpactCleared)) }
            .filter { movement -> movement.joints.none { it in profile.health.painfulJoints } }
            .filter { !it.requiresBench || profile.equipment.bench }
            .filter { !profile.health.boneDensityConcern || (it.machine != Machine.LEG_PRESS && it.exercise.id !in boneExcludedIds) }
            .filter { movement ->
                movement.gear != Gear.BARBELL ||
                    (!constrained && !profile.health.boneDensityConcern &&
                        (profile.experience == Experience.REGULAR || profile.sessionTarget() >= 6.5))
            }
            .mapNotNull { movement ->
                val ceiling = profile.sessionTarget() + 1.5
                val id = movement.exercise.id
                val owned = availableLoads(movement, profile.equipment, constrained)
                    .filter { profile.relativeLoadAllowed(id, it, constrained) }
                val first = owned.firstOrNull() ?: return@mapNotNull null
                val exposures = if (focus in strength) recentExposures(movement, first, finished) else emptyList()
                val lastLoad = exposures.firstOrNull()?.sets?.last()?.load
                val loads = owned.filter {
                    profile.planningDifficulty(id, it) <= ceiling ||
                        (profile.trainingScore == null && lastLoad != null && loadRank(it) <= loadRank(lastLoad))
                }.take(MAX_PRESCRIPTION_LOAD_OPTIONS)
                if (loads.isEmpty()) return@mapNotNull null
                val hasRelativeBaseline = profile.relativeLoad(id, first) != null
                val known = id in profile.strength.reported || id in profile.strength.estimatedMaxGrams
                val capFirstLoad = !known && (profile.experience == Experience.NEW || movement.machine == Machine.HOME_GYM)
                val canStart = if (lastLoad == null) {
                    val withinFocusHistory = hasRelativeBaseline || lastFocusLoad == null ||
                        first.kind != lastFocusLoad.kind ||
                        loadRank(first) <= loadRank(lastFocusLoad)
                    withinFocusHistory && ((hasRelativeBaseline && !capFirstLoad) || conservativeStartingLoad(first, profile, id))
                } else {
                    loads.any { loadRank(it) <= loadRank(lastLoad) }
                }
                if (!canStart) return@mapNotNull null
                val filteredLoads = if (lastLoad == null) {
                    loads.filter { load ->
                        (!capFirstLoad && hasRelativeBaseline) ||
                            (profile.sessionTarget() < 3.5 && !hasRelativeBaseline && movement.machine != Machine.HOME_GYM) ||
                            conservativeStartingLoad(load, profile, id)
                    }
                } else loads
                if (filteredLoads.isEmpty()) null else Candidate(movement, filteredLoads, exposures)
            }
            .sortedBy { (movement, _, _) ->
                when {
                    constrained && focus in strength && movement.gear != Gear.NONE -> 1
                    !constrained && focus in strength && profile.equipmentPreference != EquipmentPreference.BALANCED ->
                        equipmentPreferenceRank(profile.equipmentPreference, movement.gear)
                    else -> 0
                }
            }
            .toList()
    }

    private fun recentExposures(movement: Movement, first: Load, finished: List<Workout>): List<Exposure> = finished.asSequence()
        .mapNotNull { workout ->
            val exercise = movement.exercise
            val sets = workout.sets.filter { it.exercise.id == exercise.id }
            val slot = sets.firstOrNull()?.slot ?: return@mapNotNull null
            val target = workout.plan.exercises.getOrNull(slot) ?: return@mapNotNull null
            if (!target.exercise.matches(exercise) || target.sets !in 1..4 ||
                target.minimum !in 4..12 || target.maximum !in target.minimum..minOf(15, target.minimum + 4) || sets.size > target.sets
            ) return@mapNotNull null
            if (sets.any { log ->
                    log.slot != slot || !log.exercise.matches(exercise) || log.load !in target.loadOptions ||
                        log.load.kind != first.kind || log.load.pieces != first.pieces || log.load.machine != first.machine
                }
            ) return@mapNotNull null
            Exposure(workout, sets, target)
        }
        .take(2)
        .toList()

    private fun Exercise.matches(other: Exercise) =
        id == other.id && focus == other.focus && targetUnit == other.targetUnit

    private fun prescribe(
        profile: Profile,
        candidate: Candidate,
        lighter: Boolean,
    ): Prescription {
        val (movement, loads, exposures) = candidate
        val exercise = movement.exercise
        if (exercise.focus !in strength) {
            val (minimum, maximum) = when (exercise.focus) {
                Focus.CARDIO -> if (lighter) 45 to 90 else 90 to (profile.minutesPerSession * 6).coerceIn(90, 300)
                Focus.BALANCE -> if (lighter) 10 to 15 else 15 to 25
                else -> if (exercise.targetUnit == TargetUnit.SECONDS) 15 to 25 else 5 to 8
            }
            return Prescription(exercise, preferredLoad(profile, candidate), loads, 1, minimum, maximum,
                easedOff = lighter)
        }

        val target = profile.sessionTarget()
        val shortSession = profile.minutesPerSession < 20
        val setCount = when {
            profile.startingAgeAdjustment() > 0.0 && exposures.isEmpty() -> if (target >= 5.5 && !shortSession) 2 else 1
            lighter || target < 3.0 && profile.experience == Experience.NEW -> 1
            target < 5.5 || shortSession -> 2
            target < 8.0 -> 3
            else -> 4
        }
        val (low, high) = when {
            lighter -> 4 to 6
            target < 3.0 -> 6 to 8
            target < 5.5 -> 8 to 10
            target < 8.0 -> 8 to 12
            else -> 6 to 10
        }
        val feedbackBoost = ((target - difficultyPreset(profile.level())) * 2.0).toInt().coerceIn(-2, 3)
        val base = Prescription(exercise, preferredLoad(profile, candidate), loads, setCount,
            (low + feedbackBoost).coerceAtLeast(4), (high + feedbackBoost).coerceAtLeast(6))
        if (lighter) return base.copy(minimum = 4, maximum = 6, easedOff = true)

        val (lastWorkout, sets, previousTarget) = exposures.firstOrNull() ?: return base
        val last = sets.last()
        val targetWasLowered = lastWorkout.plan.difficultyTarget?.let { target < it - 0.001 } == true
        val struggled = lastWorkout.feedback == 1 || sets.any {
            it.effort >= 8 || it.amount < previousTarget.minimum
        }
        if (targetWasLowered && lastWorkout.feedback != 1) return base.copy(easedOff = struggled)
        val priorIndex = loads.indexOf(last.load)
        if (priorIndex < 0) {
            val nearestLower = loads.lastOrNull { it.kind == last.load.kind && loadRank(it) <= loadRank(last.load) }
            val adjusted = base.copy(load = nearestLower ?: base.load)
            return if (struggled) adjusted.copy(sets = 1, minimum = 4, maximum = 6, easedOff = true) else adjusted
        }
        if (struggled) return base.copy(load = loads[(priorIndex - 1).coerceAtLeast(0)], sets = 1, minimum = 4,
            maximum = 6, easedOff = true)
        val steady = base.copy(
            load = last.load,
            sets = maxOf(base.sets, previousTarget.sets),
            minimum = maxOf(base.minimum, previousTarget.minimum),
            maximum = maxOf(base.maximum, previousTarget.maximum),
            tempo = previousTarget.tempo?.takeIf { it == SLOW_TEMPO },
        )
        if (lastWorkout.feedback == 0 && lastWorkout.plan.difficultyTarget?.let { target <= it + 0.001 } != false)
            return steady
        if (lastWorkout.endedEarly || lastWorkout.plan.lighter || lastWorkout.checkIn.jointPain >= Severity.MODERATE ||
            sets.size < previousTarget.sets ||
            sets.any { it.load != last.load || it.effort > 6 || it.amount < previousTarget.target() }
        ) return steady

        val next = loads.getOrNull(priorIndex + 1)
        val relaxed = !trainingConstraints(profile, false)
        val repeatedSuccess = exposures.getOrNull(1)?.let { (workout, priorSets) ->
            !workout.endedEarly && !workout.plan.lighter && priorSets.all {
                it.load == last.load && it.effort <= 6 && it.amount >= 8
            }
        } == true
        if (relaxed && repeatedSuccess && next != null && steady.maximum >= 10 && smallIncrease(last.load, next, profile.maxUnconfirmedLoadIncrease())) {
            return base.copy(load = next)
        }
        if (steady.maximum < 12) return steady.copy(minimum = steady.minimum + 1, maximum = steady.maximum + 1)
        if (relaxed && steady.sets < 3 && profile.minutesPerSession >= 20) return steady.copy(sets = steady.sets + 1)
        return steady.copy(tempo = SLOW_TEMPO)
    }

    private fun smallIncrease(current: Load, next: Load, maxIncrease: Double): Boolean =
        if (current.grams == null) current.band != null && next.band?.ordinal == current.band.ordinal + 1
        else next.grams != null && next.grams - current.grams <= current.grams * maxIncrease

    private fun trainingConstraints(profile: Profile, lighter: Boolean): Boolean =
        lighter || profile.health.pelvicFloorSymptoms || profile.health.cardiovascularConcern

    private fun Profile.forLighterSession(lighter: Boolean): Profile =
        if (lighter) copy(trainingScore = minOf(trainingTarget(), 3.0 + startingAgeAdjustment())) else this

    private companion object {
        const val MIN_MAIN_EXERCISES = 6
        const val ALL_SUPPORT = Int.MAX_VALUE
        const val SPARE_SWAPS = 3
        const val MIN_ALTERNATIVES = 3
        const val MAX_ALTERNATIVES = 5
        val strength = setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL)
        val anyFocus = listOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.BALANCE, Focus.CARDIO, Focus.MOBILITY)
        val boneExcludedIds = setOf("Bent_Over_Two-Dumbbell_Row", "Tricep_Dumbbell_Kickback", "One-Arm_Kettlebell_Row",
            "dumbbell-row", "dumbbell-rdl", "one-arm-standing-row", "home-gym-cable-rdl", "home-gym-pull-through")
    }
}

/** Weight stack assumed until the user enters their own: 10 lb steps up to 150 lb. */
internal val defaultHomeGymStack: List<Int> = (1..15).map { WeightUnit.LB.toGrams(it * 10.0) }

private fun availableLoads(movement: Movement, equipment: Equipment, constrained: Boolean): List<Load> {
    val all = when (movement.gear) {
        Gear.NONE -> listOf(Load())
        Gear.DUMBBELL -> equipment.dumbbells.asLoads(LoadKind.DUMBBELL, movement.pieces)
        Gear.KETTLEBELL -> equipment.kettlebells.asLoads(LoadKind.KETTLEBELL, movement.pieces)
        Gear.BARBELL -> equipment.barbellLoads()
        Gear.BAND -> equipment.bands.sortedBy { it.ordinal }.map { Load(LoadKind.BAND, band = it) }
        Gear.MACHINE -> {
            val machine = requireNotNull(movement.machine)
            if (machine !in equipment.machines) emptyList()
            else if (machine == Machine.STATIONARY_BIKE) listOf(Load(LoadKind.MACHINE, machine = machine))
            else equipment.machineLoads[machine].orEmpty().filter { it > 0 }
                .ifEmpty { if (machine == Machine.HOME_GYM) defaultHomeGymStack else emptyList() }
                .sorted()
                .map { Load(LoadKind.MACHINE, grams = it, machine = machine) }
        }
    }
    if (!constrained || movement.exercise.focus == Focus.CARDIO) return all
    return all.filter { load ->
        when (load.kind) {
            LoadKind.BODYWEIGHT -> true
            LoadKind.BAND -> load.band == BandStrength.EXTRA_LIGHT || load.band == BandStrength.LIGHT
            LoadKind.DUMBBELL, LoadKind.KETTLEBELL -> (load.grams ?: 0).toLong() * load.pieces <= 4_000
            // The lightest plates of the home gym stay available; other machines do not.
            LoadKind.MACHINE -> load.machine == Machine.HOME_GYM && (load.grams ?: Int.MAX_VALUE) <= 9_100
            else -> false
        }
    }.take(1)
}

private fun List<WeightStock>.asLoads(kind: LoadKind, pieces: Int) = groupBy { it.grams }.asSequence()
    .filter { (grams, stock) -> grams > 0 && stock.sumOf { it.quantity.toLong().coerceAtLeast(0) } >= pieces }
    .map { (grams, _) -> Load(kind, grams, pieces) }
    .sortedBy(::loadRank)
    .toList()

private fun Equipment.barbellLoads(): List<Load> {
    val bar = barbellGrams?.takeIf { it in 1..500_000 } ?: return emptyList()
    val totalLimit = minOf(bar + 100_000, 500_000)
    val totals = BitSet(totalLimit + 1).apply { set(bar) }
    val pairStocks = plates.filter { it.grams in 1..250_000 }.groupBy { it.grams }.toSortedMap()
    for ((grams, stock) in pairStocks) {
        val increment = grams * 2
        if (bar + increment > totalLimit) break
        val pairs = stock.sumOf { it.quantity.toLong().coerceAtLeast(0) } / 2
        var pairsLeft = minOf(pairs, ((totalLimit - bar) / increment).toLong()).toInt()
        var batch = 1
        while (pairsLeft > 0) {
            val chunk = minOf(batch, pairsLeft)
            val increase = chunk * increment
            var total = totals.previousSetBit(totalLimit - increase)
            while (total >= 0) {
                totals.set(total + increase)
                total = totals.previousSetBit(total - 1)
            }
            pairsLeft -= chunk
            batch *= 2
        }
    }
    return totals.stream().limit(64).toArray().map { Load(LoadKind.BARBELL, it) }
}

private fun loadRank(load: Load): Int = load.grams ?: load.band?.ordinal ?: 0

/** Raises to the side use small shoulder muscles, so they start at half the weight of presses and rows. */
private val smallMuscleIds = setOf(
    "dumbbell-lateral-raise", "dumbbell-reverse-fly", "Front_Dumbbell_Raise", "Tricep_Dumbbell_Kickback", "Dumbbell_Flyes",
    "Kettlebell_Overhead_Triceps_Extension",
)

private fun conservativeStartingLoad(load: Load, profile: Profile, exerciseId: String): Boolean {
    val lightStation = load.machine == Machine.HOME_GYM && (plannableMovementById(exerciseId)?.exercise?.isIsolation() == true ||
        "single-arm" in exerciseId || "single-leg" in exerciseId)
    val grams = (load.grams ?: 0) * (if (exerciseId in smallMuscleIds || lightStation) 2 else 1)
    val experience = profile.experience
    val experiencedHeavy = experience == Experience.REGULAR && profile.sessionTarget() >= 8.5
    return when (load.kind) {
        LoadKind.DUMBBELL -> grams <= when (experience) {
            Experience.NEW -> 5_000
            Experience.RETURNING -> 8_000
            Experience.REGULAR -> if (experiencedHeavy) 17_500 else 12_000
        }
        LoadKind.KETTLEBELL -> grams <= if (experience == Experience.NEW) 8_000 else 16_000
        LoadKind.MACHINE -> grams <= if (experience == Experience.NEW) 15_000 else 30_000
        LoadKind.BARBELL -> grams <= if (experiencedHeavy) 25_000 else 20_000
        LoadKind.BAND -> load.band?.ordinal?.let { it <= if (experience == Experience.NEW) 1 else 2 } == true
        LoadKind.BODYWEIGHT -> true
    }
}
