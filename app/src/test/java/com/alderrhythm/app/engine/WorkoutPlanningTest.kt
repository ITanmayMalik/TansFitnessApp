package com.alderrhythm.app.engine

import com.alderrhythm.app.data.*
import com.alderrhythm.app.domain.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WorkoutPlanningTest {
    private val engine = AlderPlanEngine()
    private val profile = Profile(experience = Experience.REGULAR, difficulty = 3,
        personal = PersonalDetails(bodyWeightGrams = 70000),
        equipment = Equipment(bench = true, machines = setOf(Machine.HOME_GYM),
            bands = BandStrength.entries.toSet(), dumbbells = (1..15).map { WeightStock(it * 1000, 2) }))
    private val chosen = setOf(MuscleGroup.CHEST, MuscleGroup.BICEPS, MuscleGroup.CALVES)

    @Test fun newChestDayRunsEveryWarmUpAndCoolDownMoveOnce() {
        val quick = guidedQuickWorkouts.first { it.title == "Chest Day" }
        val plan = requireNotNull(engine.buildGuidedSession(quick, profile, emptyList()))
        val support = plan.exercises.filter { plannableMovementById(it.exercise.id)!!.role != MovementRole.MAIN }
        assertTrue(support.isNotEmpty())
        assertEquals(emptyList<String>(), support.filter { it.sets != 1 }.map { it.exercise.id })
    }

    @Test fun startingWeightsRespectAgeKnownLiftsPairsAndHomeGymSettings() {
        val p = profile.copy(experience = Experience.NEW, difficulty = 1,
            personal = PersonalDetails(bodyWeightGrams = 50000, ageYears = 40))
        val older = p.copy(personal = p.personal.copy(ageYears = 78))
        val lift = "dumbbell-bench"
        val youngLoad = requireNotNull(engine.suggestedLoad(p, lift))
        val olderLoad = requireNotNull(engine.suggestedLoad(older, lift))
        assertEquals(2, youngLoad.pieces)
        assertTrue(olderLoad.grams!! < youngLoad.grams!!)
        val known = p.copy(strength = StrengthProfile(reported = mapOf(lift to StrengthEntry(10000))))
        assertEquals(2000, engine.suggestedLoad(known, lift)?.grams)
        val stack = setOf(1000, 2000, 3000, 4000, 5000, 6000, 7000)
        val gym = p.copy(equipment = Equipment(machines = setOf(Machine.HOME_GYM),
            machineLoads = mapOf(Machine.HOME_GYM to stack)))
        val wrist = requireNotNull(engine.suggestedLoad(gym, "home-gym-wrist-curl"))
        assertTrue(wrist.grams in stack)
        assertTrue(wrist.grams!! < engine.suggestedLoad(gym, "home-gym-chest-press")!!.grams!!)
        assertNull(engine.suggestedLoad(Profile(), "home-gym-chest-press"))
        val heavy = p.copy(personal = p.personal.copy(bodyWeightGrams = 150000),
            equipment = Equipment(bench = true, dumbbells = listOf(WeightStock(20000, 2))))
        assertNull(engine.suggestedLoad(heavy, lift))
    }

    @Test fun customCoversChosenOnlyAndRevalidatesBeforeStart() {
        val result = engine.customWorkout(profile, chosen, 25)
        val plan = requireNotNull(result.plan)
        assertEquals(emptySet<MuscleGroup>(), result.uncoverable + result.outOfTime)
        assertEquals(chosen, plan.muscles().primary)
        assertEquals(SessionPhase.WARM_UP, sessionPhase(plan.exercises.first().exercise))
        assertEquals(SessionPhase.COOL_DOWN, sessionPhase(plan.exercises.last().exercise))
        val workout = Workout("custom", 1, plan, CheckIn())
        plan.exercises.forEachIndexed { index, rx ->
            val main = plannableMovementById(rx.exercise.id)!!.role == MovementRole.MAIN
            for (option in listOf(rx) + engine.alternatives(profile, workout, index, emptyList())) {
                if (main) assertTrue(trainsOnlyPrimaryMuscles(option.exercise.id, chosen))
                else assertTrue(matchesWarmUpOrCoolDownMuscles(option.exercise.id, chosen))
            }
        }
        val state = FitnessState(profile)
        assertEquals(plan, state.validateGuidedPlan(plan, engine))
        assertThrows(IllegalArgumentException::class.java) {
            state.validateGuidedPlan(plan.copy(exercises = plan.exercises.drop(1)), engine)
        }
    }

    @Test fun emptyUnsafeAndTimeLimitedSelectionsAreExplicit() {
        assertNull(engine.customWorkout(profile, emptySet(), 10).plan)
        val blocked = profile.copy(health = HealthFlags(cardiovascularConcern = true))
        assertEquals(chosen, engine.customWorkout(blocked, chosen, 20).uncoverable)
        assertNull(engine.customWorkout(profile, chosen, 20, checkIn = CheckIn(jointPain = Severity.HIGH)).plan)
        val painful = Profile(health = HealthFlags(painfulJoints = Joint.entries.toSet()))
        assertNull(engine.customWorkout(painful, setOf(MuscleGroup.CHEST), 20).plan)
        val all = MuscleGroup.entries.toSet()
        for (p in listOf(profile, Profile())) {
            for (minutes in listOf(3, 5, 15, 60, 120)) {
                val result = engine.customWorkout(p, all, minutes)
                val plan = requireNotNull(result.plan)
                assertTrue(plan.exercises.plannedSeconds() <= minutes * 60)
                assertEquals(all, plan.muscles().primary + result.uncoverable + result.outOfTime)
                if (minutes == 3) assertTrue(result.outOfTime.isNotEmpty())
                if (minutes >= 60) assertTrue(result.outOfTime.isEmpty())
                val backup = FitnessBackup(1, p, listOf(Workout("custom", 1, plan, CheckIn())), 60)
                assertEquals(backup, decodeBackup(exportWithinLimit(backup).contents))
            }
        }
    }

    @Test fun calendarAndSupportRotationAreStableUntilHistoryChanges() {
        val monday = LocalDate.of(2026, 12, 28)
        val p = Profile(daysPerWeek = 3, trainingDays = setOf(1, 5))
        val week = engine.upcoming(p, emptyList(), monday)
        assertEquals(listOf(2, 0, 0, 0, 1, 0, 0), week.map { it.sessions.size })
        assertEquals(monday.plusDays(6), week.last().date)
        val first = week.first().sessions.first()
        assertEquals(first, engine.session(p, 0, CheckIn(), emptyList()))
        val history = listOf(Workout("done", 1, first, CheckIn(), finishedAt = 10))
        val next = engine.session(p, 0, CheckIn(), history)!!
        assertNotEquals(first.exercises.first().exercise.id, next.exercises.first().exercise.id)
        assertNotEquals(first.exercises.last().exercise.id, next.exercises.last().exercise.id)
    }

    private fun rx(id: String, load: Load, choices: List<Load> = listOf(load)) =
        Prescription(plannableMovementById(id)!!.exercise, load, choices, 3, 8, 10)

    @Test fun preparationUsesRealPlatePairsAndKeepsEveryPinAndBand() {
        val gear = Equipment(barbellGrams = 10000, plates = listOf(WeightStock(5000, 2), WeightStock(3000, 4)))
        val items = listOf(
            rx("barbell-bench", Load(LoadKind.BARBELL, 22000)),
            rx("barbell-bench", Load(LoadKind.BARBELL, 20000)),
            rx("home-gym-face-pull", Load(LoadKind.MACHINE, 4536, machine = Machine.HOME_GYM)),
            rx("home-gym-lat-pulldown", Load(LoadKind.MACHINE, 9072, machine = Machine.HOME_GYM)),
            rx("band-row", Load(LoadKind.BAND, band = BandStrength.LIGHT)),
            rx("dumbbell-row", Load(LoadKind.DUMBBELL, 3000)),
            rx("dumbbell-bench", Load(LoadKind.DUMBBELL, 3000, 2)),
            rx("goblet-stand", Load(LoadKind.KETTLEBELL, 4000)),
        )
        val ready = SessionPlan(0, "Prep", 30, items).getReady(gear)
        assertEquals(listOf(WeightStock(3000, 4)), ready.platesByTotal[22000])
        assertEquals(listOf(WeightStock(5000, 2)), ready.platesByTotal[20000])
        assertTrue(ready.assumesHomeGymStack)
        assertEquals(7, ready.loads.size)
        assertEquals(2, ready.loads.single { it.kind == LoadKind.DUMBBELL }.pieces)
        assertTrue(ready.supports.containsAll(listOf(SupportItem.ROPE, SupportItem.WIDE_BAR, SupportItem.BENCH)))
    }

    @Test fun adjustmentsRespectLoggedAndSkippedSetsAndStayWithinAvailableLoads() {
        val weights = listOf(9500, 10000, 10500).map { Load(LoadKind.DUMBBELL, it, 2) }
        val lift = rx("dumbbell-bench", weights[1], weights)
        val plan = SessionPlan(0, "Press", 25, listOf(lift, lift, lift))
        fun log(slot: Int) = SetLog(slot, lift.exercise, lift.load, 9, 6, 2)
        val draft = Workout("active", 1, plan, CheckIn(), List(3) { log(0) } + log(1), skippedSlots = setOf(2))
        val easier = draft.adjusted(profile, WorkoutAdjustment.EASIER)
        assertEquals(draft.sets, easier.sets)
        assertEquals(lift, easier.plan.exercises[0])
        assertEquals(lift, easier.plan.exercises[2])
        assertEquals(2, easier.plan.exercises[1].sets)
        assertEquals(8, easier.plan.exercises[1].target())
        fun adjusted(change: WorkoutAdjustment) = draft.adjusted(profile, change).plan.exercises[1]
        assertEquals(4, adjusted(WorkoutAdjustment.HARDER).sets)
        assertEquals(weights.first(), adjusted(WorkoutAdjustment.LIGHTER_MORE_REPS).load)
        assertEquals(10, adjusted(WorkoutAdjustment.LIGHTER_MORE_REPS).target())
        assertEquals(weights.last(), adjusted(WorkoutAdjustment.HEAVIER_FEWER_REPS).load)
        assertEquals(8, adjusted(WorkoutAdjustment.HEAVIER_FEWER_REPS).target())
        val tired = draft.copy(checkIn = CheckIn(lowEnergy = Severity.MODERATE))
        assertEquals(tired, tired.adjusted(profile, WorkoutAdjustment.HARDER))
        val check = CheckIn(adjustment = WorkoutAdjustment.EASIER)
        val normal = engine.session(profile, 0, CheckIn(), emptyList())!!
        val before = engine.session(profile, 0, check, emptyList())!!
        assertTrue(before.exercises.sumOf { it.sets } < normal.exercises.sumOf { it.sets })
    }

    @Test fun stackAndLongRestRoundTripWithoutSpreadingAPressPinToCurls() {
        val pins = defaultHomeGymStack.map { Load(LoadKind.MACHINE, it, machine = Machine.HOME_GYM) }
        val p = profile.rememberLoad("home-gym-chest-press", pins.first(), pins[5])
        val curl = rx("home-gym-wrist-curl", pins.first(), pins).copy(restSeconds = 120)
        assertEquals(curl, curl.withPreferredLoad(p))
        val plan = SessionPlan(0, "Stack", 20, listOf(curl))
        val backup = FitnessBackup(1, p, listOf(Workout("stack", 1, plan, CheckIn())), 60)
        assertEquals(backup, decodeBackup(exportWithinLimit(backup).contents))
    }
}
