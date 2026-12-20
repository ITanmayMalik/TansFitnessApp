package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import java.util.BitSet

internal const val MAX_PRESCRIPTION_LOAD_OPTIONS = 128
private const val SLOW_TEMPO = "Lower or release for 3 seconds. Keep breathing."

private data class Exposure(val workout: Workout, val sets: List<SetLog>, val target: Prescription)
private data class Candidate(val movement: Movement, val loads: List<Load>, val exposures: List<Exposure>)

internal fun HealthFlags.requiresCardiovascularClearance(): Boolean =
    cardiovascularConcern && !cardiovascularCleared

/** The level the planner uses: the user's own choice. Plans saved before levels existed stay gentle. */
internal fun Profile.level(): Int = (difficulty ?: 0).coerceIn(0, 3)

/** Starting level suggested by experience, used to pre-select the choice in setup. */
internal fun Experience.suggestedLevel(): Int = when (this) {
    Experience.NEW -> 0
    Experience.RETURNING -> 1
    Experience.REGULAR -> 2
}

private val legacyRank = mapOf(
    "goblet-stand" to 1, "dumbbell-stand" to 1, "overhead-press" to 1,
    "dumbbell-bench" to 2, "dumbbell-rdl" to 2, "dumbbell-row" to 1, "one-arm-standing-row" to 1,
    "barbell-curl" to 3, "reverse-lunge" to 1, "incline-push" to 1,
)

private fun Movement.level(): Int = if (added) rank else legacyRank[exercise.id] ?: rank

internal const val MAX_SESSIONS_PER_WEEK = 14

class AlderPlanEngine : PlanEngine {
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
            notices = listOf("Clinician clearance needed before starting. Below is a preview of your tailored home plan — confirm clearance in Profile when ready.") +
                preview.notices,
        )
    }

    override fun session(profile: Profile, dayIndex: Int, checkIn: CheckIn, history: List<Workout>): SessionPlan? {
        if (dayIndex !in 0 until profile.daysPerWeek.coerceIn(1, MAX_SESSIONS_PER_WEEK)) return null
        if (profile.health.requiresCardiovascularClearance()) return null
        if (checkIn.jointPain == Severity.HIGH) return null
        val lighter = checkIn.needsLighterSession()
        val constraints = trainingConstraints(profile, lighter || checkIn.jointPain == Severity.MODERATE)
        if (profile.level() >= 1 && !lighter) {
            return progressiveSession(profile, dayIndex, constraints, history)
        }
        val warmUp = candidates(profile, Focus.MOBILITY, constraints, history, MovementRole.WARM_UP)
            .let { list -> if (list.isEmpty()) null else if (dayIndex % 2 == 1 && list.size > 1) list[1] else list.first() }
            ?.let { prescribeTimedRole(it, if (lighter) 30 to 45 else 45 to 60) }
        val mainExercises = Focus.entries.mapNotNull { focus ->
            val candidates = candidates(profile, focus, constraints, history, MovementRole.MAIN)
            val chosen = if (focus in strength && candidates.size > 2) {
                when (dayIndex) {
                    0 -> candidates.first()
                    1 -> candidates[1]
                    else -> candidates[dayIndex % candidates.size]
                }
            } else {
                candidates.firstOrNull()
            }
            chosen?.let { prescribe(profile, it, lighter) }
        }
        val coolDownStretch = candidates(profile, Focus.MOBILITY, constraints, history, MovementRole.COOL_DOWN)
            .firstOrNull()
            ?.let { prescribeTimedRole(it, if (lighter) 20 to 30 else 25 to 35) }
        val breathCoolDown = if (mainExercises.isNotEmpty() && mainExercises.none { it.exercise.id == "breath" }) {
            movementById("breath")?.let { breath ->
                Prescription(breath.exercise, Load(), listOf(Load()), 1, if (lighter) 30 else 45, if (lighter) 45 else 60)
            }
        } else null
        val exercises = buildList {
            warmUp?.let(::add)
            addAll(mainExercises)
            coolDownStretch?.let(::add)
            breathCoolDown?.let(::add)
        }
        if (exercises.isEmpty()) return null
        val minutes = profile.minutesPerSession.coerceIn(5, 120)
        return SessionPlan(
            dayIndex,
            if (lighter) "Lighter session" else "Strength & movement ${dayIndex + 1}",
            if (lighter) (minutes * 2 / 3).coerceAtLeast(5) else minutes,
            exercises,
            lighter,
        )
    }

    /** A proper gym-style session: a split by day, several strength movements, core work and a finisher. */
    private fun progressiveSession(profile: Profile, dayIndex: Int, constrained: Boolean, history: List<Workout>): SessionPlan? {
        val level = profile.level()
        val minutes = profile.minutesPerSession.coerceIn(5, 120)
        val (title, template) = when (dayIndex % 3) {
            0 -> "Lower body & core" to listOf(Focus.LOWER_BODY, Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.CORE)
            1 -> "Upper body & core" to listOf(Focus.PUSH, Focus.PULL, Focus.PUSH, Focus.PULL, Focus.CORE, Focus.LOWER_BODY)
            else -> "Full body" to listOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.LOWER_BODY, Focus.CORE, Focus.PUSH)
        }
        val slots = template.take(if (minutes <= 15) 3 else if (minutes <= 25) 4 else if (minutes <= 40) 5 else 6)
        val warmUp = candidates(profile, Focus.MOBILITY, constrained, history, MovementRole.WARM_UP)
            .let { list -> if (list.isEmpty()) null else list[dayIndex % list.size] }
            ?.let { prescribeTimedRole(it, 45 to 60) }
        val used = mutableSetOf<String>()
        val round = dayIndex / 3
        val main = slots.mapIndexedNotNull { slotIndex, focus ->
            val options = candidates(profile, focus, constrained, history, MovementRole.MAIN)
                .filter { it.movement.exercise.id !in used }
            if (options.isEmpty()) return@mapIndexedNotNull null
            // Hardest first, then rotate so each day and week brings different movements.
            val ranked = options.sortedWith(compareByDescending<Candidate> { it.movement.level() }.thenBy { it.movement.exercise.id })
            val top = ranked.filter { it.movement.level() == ranked.first().movement.level() }
            val pick = top[(round + slotIndex + dayIndex) % top.size]
            used += pick.movement.exercise.id
            prescribe(profile, pick, false)
        }
        if (main.isEmpty()) return null
        val finisher = if (minutes >= 30) candidates(profile, Focus.CARDIO, constrained, history, MovementRole.MAIN)
            .let { list -> list.getOrNull(dayIndex % list.size.coerceAtLeast(1)) }
            ?.let { prescribe(profile, it, false) } else null
        val coolDown = candidates(profile, Focus.MOBILITY, constrained, history, MovementRole.COOL_DOWN)
            .firstOrNull()?.let { prescribeTimedRole(it, 25 to 35) }
        val exercises = listOfNotNull(warmUp) + main + listOfNotNull(finisher, coolDown)
        return SessionPlan(dayIndex, title, minutes, exercises, lighter = false)
    }

    override fun alternatives(profile: Profile, workout: Workout, slot: Int, history: List<Workout>): List<Prescription> {
        if (profile.health.requiresCardiovascularClearance()) return emptyList()
        if (workout.checkIn.jointPain == Severity.HIGH) return emptyList()
        val current = workout.plan.exercises.getOrNull(slot) ?: return emptyList()
        val lighter = workout.plan.lighter || workout.checkIn.needsLighterSession()
        val role = movementById(current.exercise.id)?.role ?: MovementRole.MAIN
        return candidates(profile, current.exercise.focus, trainingConstraints(profile, lighter), history, role)
            .filter { it.movement.exercise.id != current.exercise.id }
            .take(5)
            .map { candidate ->
                when (role) {
                    MovementRole.WARM_UP -> prescribeTimedRole(candidate, if (lighter) 30 to 45 else 45 to 60)
                    MovementRole.COOL_DOWN -> prescribeTimedRole(candidate, if (lighter) 20 to 30 else 25 to 35)
                    MovementRole.MAIN -> prescribe(profile, candidate, lighter)
                }
            }
    }

    /** Builds a playable guided quick workout filtered strictly to the user's owned weights and health flags. */
    internal fun buildGuidedSession(quick: GuidedQuickWorkout, profile: Profile, history: List<Workout>): SessionPlan? {
        if (profile.health.requiresCardiovascularClearance()) return null
        val constrained = trainingConstraints(profile, false)
        val built = quick.exerciseIds.mapNotNull { id ->
            val movement = movementById(id) ?: return@mapNotNull null
            if (!HomeTraining.supports(id)) return@mapNotNull null
            if (movement.joints.any { it in profile.health.painfulJoints }) return@mapNotNull null
            if (profile.health.boneDensityConcern && id in boneExcludedIds) return@mapNotNull null
            val loads = availableLoads(movement, profile.equipment, constrained)
            val chosenMovement = if (loads.isNotEmpty() && (!movement.requiresBench || profile.equipment.bench)) {
                movement
            } else {
                // Safe bodyweight fallback in the exact same focus/role when user doesn't own the equipment
                candidates(profile, movement.exercise.focus, constrained, history, movement.role)
                    .firstOrNull()?.movement ?: return@mapNotNull null
            }
            val safeLoads = availableLoads(chosenMovement, profile.equipment, constrained).take(MAX_PRESCRIPTION_LOAD_OPTIONS)
            val first = safeLoads.firstOrNull() ?: return@mapNotNull null
            val candidate = Candidate(chosenMovement, safeLoads, emptyList())
            when (chosenMovement.role) {
                MovementRole.WARM_UP -> prescribeTimedRole(candidate, 30 to 45)
                MovementRole.COOL_DOWN -> prescribeTimedRole(candidate, 25 to 45)
                MovementRole.MAIN -> if (chosenMovement.exercise.focus in strength) {
                    Prescription(
                        chosenMovement.exercise,
                        first,
                        safeLoads,
                        sets = if (quick.minutes <= 8 || profile.experience == Experience.NEW) 1 else 2,
                        minimum = 6,
                        maximum = 10,
                    )
                } else if (chosenMovement.exercise.focus == Focus.CARDIO) {
                    Prescription(chosenMovement.exercise, first, safeLoads, 1, 60, (quick.minutes * 12).coerceIn(60, 240))
                } else {
                    Prescription(chosenMovement.exercise, first, safeLoads, 1, 20, 40)
                }
            }
        }.distinctBy { it.exercise.id }
        if (built.isEmpty()) return null
        return SessionPlan(0, quick.title, quick.minutes.coerceIn(5, 60), built, lighter = quick.minutes <= 8)
    }

    private fun prescribeTimedRole(candidate: Candidate, range: Pair<Int, Int>): Prescription =
        Prescription(candidate.movement.exercise, candidate.loads.first(), candidate.loads, 1, range.first, range.second)

    private fun candidates(
        profile: Profile,
        focus: Focus,
        constrained: Boolean,
        history: List<Workout>,
        role: MovementRole = MovementRole.MAIN,
    ): List<Candidate> {
        val finished = history.filter { it.finishedAt != null }.sortedByDescending { it.finishedAt }
        val lastFocusLoad = if (focus in strength) {
            finished.asSequence()
                .flatMap { it.sets.asSequence() }
                .firstOrNull { it.exercise.focus == focus && it.load.kind != LoadKind.BODYWEIGHT }
                ?.load
        } else null
        return movements.asSequence()
            .filter { it.role == role }
            .filter { HomeTraining.supports(it.exercise.id) }
            .filter { it.exercise.focus == focus }
            .filter { movement ->
                val level = profile.level()
                if (level == 0) !movement.added else movement.level() <= level
            }
            .filter { !it.spinalBending || !profile.health.boneDensityConcern }
            .filter { !it.impact || (!profile.health.pelvicFloorSymptoms && (!profile.health.boneDensityConcern || profile.health.boneImpactCleared)) }
            .filter { movement -> movement.joints.none { it in profile.health.painfulJoints } }
            .filter { !it.requiresBench || profile.equipment.bench }
            .filter { !profile.health.boneDensityConcern || (it.machine != Machine.LEG_PRESS && it.exercise.id !in boneExcludedIds) }
            .filter { movement ->
                movement.gear != Gear.BARBELL ||
                    (!constrained && !profile.health.boneDensityConcern &&
                        (profile.experience == Experience.REGULAR || profile.level() >= 2))
            }
            .mapNotNull { movement ->
                val loads = availableLoads(movement, profile.equipment, constrained).take(MAX_PRESCRIPTION_LOAD_OPTIONS)
                val first = loads.firstOrNull() ?: return@mapNotNull null
                val exposures = if (focus in strength) recentExposures(movement, first, finished) else emptyList()
                val lastLoad = exposures.firstOrNull()?.sets?.last()?.load
                val canStart = if (lastLoad == null) {
                    val withinFocusHistory = lastFocusLoad == null ||
                        first.kind != lastFocusLoad.kind ||
                        loadRank(first) <= loadRank(lastFocusLoad)
                    withinFocusHistory && conservativeStartingLoad(first, profile.experience, profile.level())
                } else {
                    loads.any { loadRank(it) <= loadRank(lastLoad) }
                }
                if (canStart) Candidate(movement, loads, exposures) else null
            }
            .sortedBy { (movement, _, _) ->
                if (constrained && focus in strength && movement.gear != Gear.NONE) 1 else 0
            }
            .toList()
    }

    private fun recentExposures(movement: Movement, first: Load, finished: List<Workout>): List<Exposure> = finished.asSequence()
        .mapNotNull { workout ->
            val exercise = movement.exercise
            val sets = workout.sets.filter { it.exercise.id == exercise.id }
            val slot = sets.firstOrNull()?.slot ?: return@mapNotNull null
            val target = workout.plan.exercises.getOrNull(slot) ?: return@mapNotNull null
            if (!target.exercise.matches(exercise) || target.sets !in 1..3 ||
                target.minimum !in 4..10 || target.maximum != target.minimum + 2 || sets.size > target.sets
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
            return Prescription(exercise, loads.first(), loads, 1, minimum, maximum)
        }

        val level = profile.level()
        val rawBase = if (level == 0) Prescription(
            exercise,
            loads.first(),
            loads,
            if (lighter || profile.experience == Experience.NEW || profile.minutesPerSession < 20) 1 else 2,
            6,
            8,
        ) else {
            val shortSession = profile.minutesPerSession < 20
            val sets = when (level) { 1 -> 2; 2 -> if (shortSession) 2 else 3; else -> if (shortSession) 3 else 4 }
            val (low, high) = when (level) { 1 -> 8 to 10; 2 -> 8 to 12; else -> 5 to 8 }
            Prescription(exercise, startLoad(loads, level), loads, sets, low, high)
        }
        if (lighter) return rawBase.copy(minimum = 4, maximum = 6)
        val step = if (exercise.targetUnit == TargetUnit.SECONDS) 5 else 1
        val tweak = profile.tweak.coerceIn(-2, 2)
        val base = if (tweak == 0) rawBase else rawBase.copy(
            minimum = (rawBase.minimum + tweak * step).coerceAtLeast(3),
            maximum = (rawBase.maximum + tweak * step).coerceAtLeast(5),
        )

        val (lastWorkout, sets, previousTarget) = exposures.firstOrNull() ?: return base
        val last = sets.last()
        val struggled = sets.any { it.effort >= 8 || it.amount < previousTarget.minimum }
        val priorIndex = loads.indexOf(last.load)
        if (priorIndex < 0) {
            val nearestLower = loads.lastOrNull { it.kind == last.load.kind && loadRank(it) <= loadRank(last.load) }
            val adjusted = base.copy(load = nearestLower ?: base.load)
            return if (struggled) adjusted.copy(sets = 1, minimum = 4, maximum = 6) else adjusted
        }
        if (struggled) return base.copy(load = loads[(priorIndex - 1).coerceAtLeast(0)], sets = 1, minimum = 4, maximum = 6)
        val steady = base.copy(
            load = last.load,
            sets = maxOf(base.sets, previousTarget.sets),
            minimum = previousTarget.minimum.coerceAtLeast(6),
            maximum = previousTarget.maximum.coerceAtLeast(8),
            tempo = previousTarget.tempo?.takeIf { it == SLOW_TEMPO },
        )
        if (lastWorkout.endedEarly || lastWorkout.plan.lighter || lastWorkout.checkIn.jointPain >= Severity.MODERATE ||
            sets.size < previousTarget.sets ||
            sets.any { it.load != last.load || it.effort > 6 || it.amount < previousTarget.maximum }
        ) return steady

        val next = loads.getOrNull(priorIndex + 1)
        val relaxed = !trainingConstraints(profile, false)
        val repeatedSuccess = exposures.getOrNull(1)?.let { (workout, priorSets) ->
            !workout.endedEarly && !workout.plan.lighter && priorSets.all {
                it.load == last.load && it.effort <= 6 && it.amount >= 8
            }
        } == true
        if (relaxed && repeatedSuccess && next != null && steady.maximum >= 10 && smallIncrease(last.load, next)) {
            return base.copy(load = next)
        }
        if (steady.maximum < 12) return steady.copy(minimum = steady.minimum + 1, maximum = steady.maximum + 1)
        if (relaxed && steady.sets < 3 && profile.minutesPerSession >= 20) return steady.copy(sets = steady.sets + 1)
        return steady.copy(tempo = SLOW_TEMPO)
    }

    private fun smallIncrease(current: Load, next: Load): Boolean =
        if (current.grams == null) current.band != null && next.band?.ordinal == current.band.ordinal + 1
        else next.grams != null && next.grams - current.grams <= current.grams / 10

    private fun trainingConstraints(profile: Profile, lighter: Boolean): Boolean =
        lighter || profile.health.pelvicFloorSymptoms || profile.health.cardiovascularConcern

    private fun startLoad(loads: List<Load>, level: Int): Load {
        val within = loads.filter { load ->
            val grams = ((load.grams ?: 0).toLong() * load.pieces)
            when (load.kind) {
                LoadKind.BODYWEIGHT -> true
                LoadKind.BAND -> (load.band?.ordinal ?: 0) <= level + 1
                LoadKind.DUMBBELL, LoadKind.KETTLEBELL -> grams <= when (level) { 1 -> 12_000; 2 -> 24_000; else -> 40_000 }
                LoadKind.BARBELL -> grams <= when (level) { 1 -> 30_000; 2 -> 50_000; else -> 90_000 }
                LoadKind.MACHINE -> true
            }
        }
        return within.lastOrNull() ?: loads.first()
    }

    private fun CheckIn.needsLighterSession(): Boolean =
        jointPain >= Severity.MODERATE || listOf(sleep, lowEnergy, hotFlashes).any { it >= Severity.MODERATE }

    private companion object {
        val strength = setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL)
        val boneExcludedIds = setOf("dumbbell-row", "dumbbell-rdl", "one-arm-standing-row")
    }
}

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
            else equipment.machineLoads[machine].orEmpty().filter { it > 0 }.sorted()
                .map { Load(LoadKind.MACHINE, grams = it, machine = machine) }
        }
    }
    if (!constrained || movement.exercise.focus == Focus.CARDIO) return all
    return all.filter { load ->
        when (load.kind) {
            LoadKind.BODYWEIGHT -> true
            LoadKind.BAND -> load.band == BandStrength.EXTRA_LIGHT || load.band == BandStrength.LIGHT
            LoadKind.DUMBBELL, LoadKind.KETTLEBELL -> (load.grams ?: 0).toLong() * load.pieces <= 4_000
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

private fun conservativeStartingLoad(load: Load, experience: Experience, level: Int): Boolean {
    val grams = load.grams ?: 0
    // Higher levels allow heavier first loads; the plain gentle plan keeps its original caps.
    if (level >= 1) return true
    return when (load.kind) {
        LoadKind.DUMBBELL -> grams <= when (experience) {
            Experience.NEW -> 5_000
            Experience.RETURNING -> 8_000
            Experience.REGULAR -> 12_000
        }
        LoadKind.KETTLEBELL -> grams <= if (experience == Experience.NEW) 8_000 else 16_000
        LoadKind.MACHINE -> grams <= if (experience == Experience.NEW) 15_000 else 30_000
        LoadKind.BARBELL -> grams <= 20_000
        LoadKind.BAND -> load.band?.ordinal?.let { it <= if (experience == Experience.NEW) 1 else 2 } == true
        LoadKind.BODYWEIGHT -> true
    }
}
