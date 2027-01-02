package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import org.junit.Assert.*
import org.junit.Test

class AlderPlanEngineTest {
    private val engine = AlderPlanEngine()

    @Test fun gymInventoryCannotEnterHomePlansOrSubstitutions() {
        val homeMachines = setOf(Machine.STATIONARY_BIKE, Machine.HOME_GYM)
        val all = Machine.entries.toSet()
        for (owned in listOf(all, all - Machine.HOME_GYM, all - homeMachines)) {
            val profile = Profile(equipment = Equipment(
                machines = owned,
                machineLoads = Machine.entries.associateWith { setOf(4_000) },
            ))
            val allowed = owned intersect homeMachines
            for (session in engine.weekly(profile, emptyList()).days) {
                val draft = Workout("home", 100, session, CheckIn())
                session.exercises.forEachIndexed { slot, rx ->
                    val options = engine.alternatives(profile, draft, slot, emptyList())
                    for (choice in options + rx) {
                        val machine = choice.load.machine
                        assertTrue(choice.exercise.id, machine == null || machine in allowed)
                    }
                }
            }
        }
    }

    @Test fun bodyweightOnlySuppliesEveryFocusOnThreeDays() {
        val plan = engine.weekly(Profile(daysPerWeek = 3), emptyList())
        assertEquals(3, plan.days.size)
        plan.days.forEach { day ->
            assertEquals(Focus.entries.toSet(), day.exercises.map { it.exercise.focus }.toSet())
            assertTrue(day.exercises.all { it.loadOptions == listOf(Load()) })
        }
        assertNull(engine.session(Profile(), 2, CheckIn(), emptyList()))
    }

    @Test fun strengthUsesActualCountsAndOwnedMachineAndBandLoads() {
        val profile = Profile(equipment = Equipment(
            dumbbells = listOf(WeightStock(3_000, 1)),
            bands = setOf(BandStrength.LIGHT),
            machines = setOf(Machine.CHEST_PRESS, Machine.STATIONARY_BIKE),
            machineLoads = mapOf(Machine.CHEST_PRESS to setOf(7_000, 8_000), Machine.LEG_PRESS to setOf(4_000)),
        ))
        val session = engine.weekly(profile, emptyList()).days.first()
        assertEquals(LoadKind.BODYWEIGHT, session.at(Focus.LOWER_BODY).load.kind)
        assertEquals("dumbbell-floor", session.at(Focus.PUSH).exercise.id)
        assertEquals(listOf(3_000), session.at(Focus.PUSH).loadOptions.mapNotNull { it.grams })
        assertEquals(BandStrength.LIGHT, session.at(Focus.PULL).load.band)
        assertEquals(Machine.STATIONARY_BIKE, session.at(Focus.CARDIO).load.machine)
        val pushSlot = session.exercises.indexOf(session.at(Focus.PUSH))
        val options = engine.alternatives(profile, Workout("workout", 1, session, CheckIn()), pushSlot, emptyList())
        assertEquals(1, session.at(Focus.PUSH).load.pieces)
        assertTrue(options.none { it.load.machine == Machine.CHEST_PRESS })
        assertTrue(options.none { it.exercise.id == "dumbbell-bench" })
    }

    @Test fun barbellRequiresPlatePairsAndNeverRepeatsSinglePlateStock() {
        val profile = Profile(experience = Experience.REGULAR, equipment = Equipment(
            barbellGrams = 10_000,
            plates = listOf(WeightStock(1_000, 1), WeightStock(1_000, 1), WeightStock(2_000, 3), WeightStock(5_000, 1)),
        ))
        val pull = engine.weekly(profile, emptyList()).days.first().at(Focus.PULL)
        assertEquals(LoadKind.BARBELL, pull.load.kind)
        assertEquals(listOf(10_000, 12_000, 14_000, 16_000), pull.loadOptions.mapNotNull { it.grams })
    }

    @Test fun firstExposureToHeavyOnlyInventoryGetsBodyweightDefaultsAtAnyExperience() {
        val equipment = Equipment(
            dumbbells = listOf(WeightStock(25_000, 2)),
            bands = setOf(BandStrength.EXTRA_HEAVY),
            barbellGrams = 27_000,
            machines = setOf(Machine.CHEST_PRESS),
            machineLoads = mapOf(Machine.CHEST_PRESS to setOf(40_000)),
        )
        Experience.entries.forEach { experience ->
            val plan = engine.weekly(Profile(experience = experience, equipment = equipment), emptyList())
            assertTrue(plan.days.first().exercises.all { it.load.kind == LoadKind.BODYWEIGHT })
        }
    }

    @Test fun progressionUsesAllSetsAndSkipsLargeWeightJumps() {
        val largeGap = strengthProfile(4_000, 9_000)
        val gapHistory = buildHistory(largeGap, 8)
        val current = engine.weekly(largeGap, gapHistory).days.first().at(Focus.LOWER_BODY)
        assertEquals(4_000, current.load.grams)
        assertEquals(12, current.maximum)
        assertEquals(3, current.sets)
        assertNotNull(current.tempo)

        val smallGap = strengthProfile(4_000, 4_400)
        val successfulHistory = buildHistory(smallGap, 3)
        val heavier = engine.weekly(smallGap, successfulHistory).days.first().at(Focus.LOWER_BODY)
        assertEquals(4_400, heavier.load.grams)
        val previous = successfulHistory.last()
        val mixed = previous.copy(sets = previous.sets.mapIndexed { index, set ->
            if (index == 0) set.copy(effort = 9) else set
        })
        val backedOff = engine.weekly(smallGap, successfulHistory.dropLast(1) + mixed).days.first().at(Focus.LOWER_BODY)
        assertEquals(4_000, backedOff.load.grams)
        assertEquals(1, backedOff.sets)
        assertEquals(6, backedOff.maximum)
    }

    @Test fun changedEquipmentDoesNotRewriteHistoryOrPrescribeUnavailableLoad() {
        val original = strengthProfile(4_000, 4_400)
        val history = buildHistory(original, 4)
        val changed = strengthProfile(3_000).copy(unit = WeightUnit.KG)
        val updated = engine.weekly(changed, history).days.first().at(Focus.LOWER_BODY)
        assertEquals(3_000, updated.load.grams)
        assertEquals(listOf(3_000), updated.loadOptions.mapNotNull { it.grams })
        assertEquals(4_400, history.last().sets.first().load.grams)
    }

    @Test fun sessionAndSubstitutionDoNotJumpToTheOnlyHeavierReplacement() {
        val history = buildHistory(strengthProfile(4_000), 1)
        val changed = strengthProfile(9_000)
        val plan = engine.session(changed, 0, CheckIn(), history)!!
        val lower = plan.at(Focus.LOWER_BODY)
        assertEquals(LoadKind.BODYWEIGHT, lower.load.kind)
        val slot = plan.exercises.indexOf(lower)
        val workout = Workout("active", 10, plan, CheckIn())
        val options = engine.alternatives(changed, workout, slot, history)
        assertTrue(options.isNotEmpty())
        assertTrue(options.all { it.load.kind == LoadKind.BODYWEIGHT })
    }

    @Test fun historyCanContinueAnOwnedLoadAboveTheFirstExposureLimit() {
        val previous = buildHistory(strengthProfile(4_000, 14_000), 1).single()
        val heavier = previous.sets.first().load.copy(grams = 14_000)
        val prescriptions = previous.plan.exercises.map { rx ->
            if (rx.exercise.id != previous.sets.first().exercise.id || heavier in rx.loadOptions) rx
            else rx.copy(loadOptions = rx.loadOptions + heavier)
        }
        val history = listOf(previous.copy(
            plan = previous.plan.copy(exercises = prescriptions),
            sets = previous.sets.map { it.copy(load = heavier) },
        ))
        val continuation = engine.weekly(strengthProfile(14_000), history).days.first().at(Focus.LOWER_BODY)
        assertEquals(heavier, continuation.load)
    }

    @Test fun importedLikePrescriptionCannotSetExcessiveRepsOrInjectTempo() {
        val profile = strengthProfile(4_000)
        val previous = buildHistory(profile, 1).single()
        val lower = previous.plan.at(Focus.LOWER_BODY)
        val slot = previous.plan.exercises.indexOf(lower)
        val unsafeTempo = "Hold your breath and lift as fast as possible."
        val altered = listOf(
            lower.copy(minimum = 200, maximum = 300, tempo = unsafeTempo),
            lower.copy(minimum = 10, maximum = 8, tempo = unsafeTempo),
            lower.copy(tempo = unsafeTempo),
        )
        altered.forEach { prescription ->
            val alteredExercise = prescription.exercise.copy(directions = unsafeTempo)
            val exercises = previous.plan.exercises.toMutableList().apply {
                set(slot, prescription.copy(exercise = alteredExercise))
            }
            val imported = previous.copy(plan = previous.plan.copy(exercises = exercises),
                sets = previous.sets.map { it.copy(exercise = alteredExercise, effort = 7) })
            val next = engine.weekly(profile, listOf(imported)).days.first().at(Focus.LOWER_BODY)
            assertEquals(lower.exercise.directions, next.exercise.directions)
            assertEquals(lower.load, next.load)
            assertEquals(6, next.minimum)
            assertEquals(8, next.maximum)
            assertNull(next.tempo)
        }
    }

    @Test fun malformedPastTargetsCannotAuthorizeAnOtherwiseUnsuitableLoad() {
        val light = Profile(equipment = Equipment(dumbbells = listOf(WeightStock(2_000, 1))))
        val originalPlan = engine.weekly(light, emptyList()).days.first()
        val floorPress = originalPlan.at(Focus.PUSH)
        val slot = originalPlan.exercises.indexOf(floorPress)
        val heavyLoad = floorPress.load.copy(grams = 25_000)
        val invalidTarget = floorPress.copy(load = heavyLoad, loadOptions = listOf(heavyLoad), minimum = 200, maximum = 300)
        val alteredPlan = originalPlan.copy(exercises = originalPlan.exercises.toMutableList().apply { set(slot, invalidTarget) })
        val log = SetLog(slot, floorPress.exercise, heavyLoad, 8, 5, 100)
        val history = listOf(Workout("imported", 90, alteredPlan, CheckIn(), listOf(log), 110))
        val profile = light.copy(equipment = Equipment(dumbbells = listOf(WeightStock(25_000, 1))))

        val session = engine.weekly(profile, history).days.first()
        assertEquals(LoadKind.BODYWEIGHT, session.at(Focus.PUSH).load.kind)
        val draft = Workout("new", 120, session, CheckIn())
        assertTrue(engine.alternatives(profile, draft, slot, history).none { it.load == heavyLoad })
    }

    @Test fun prescriptionLoadChoicesAreBoundedAndOwned() {
        val weights = (4_000..4_150).toList()
        val lower = engine.weekly(strengthProfile(*weights.toIntArray()), emptyList()).days.first().at(Focus.LOWER_BODY)
        assertEquals(MAX_PRESCRIPTION_LOAD_OPTIONS, lower.loadOptions.size)
        assertEquals(weights.take(MAX_PRESCRIPTION_LOAD_OPTIONS), lower.loadOptions.mapNotNull { it.grams })
        assertTrue(lower.load in lower.loadOptions)
    }

    @Test fun highJointPainDefersAndEachOtherSymptomCanMakeASessionLighter() {
        val profile = strengthProfile(4_000, 4_400)
        val history = buildHistory(profile, 4)
        val standard = engine.session(profile, 0, CheckIn(), history)!!
        val checks = listOf(CheckIn(sleep = Severity.MODERATE), CheckIn(lowEnergy = Severity.HIGH),
            CheckIn(hotFlashes = Severity.MODERATE), CheckIn(jointPain = Severity.MODERATE))
        checks.forEach { check ->
            val adjusted = engine.session(profile, 0, check, history)!!
            assertTrue(adjusted.lighter)
            assertTrue(adjusted.minutes < standard.minutes)
            assertEquals(1, adjusted.at(Focus.LOWER_BODY).sets)
            assertEquals(6, adjusted.at(Focus.LOWER_BODY).maximum)
        }
        assertNull(engine.session(profile, 0, CheckIn(jointPain = Severity.HIGH), history))
    }

    @Test fun bonePelvicCardiovascularAndJointFlagsCombineBeforeSelectingMovements() {
        val equipment = Equipment(
            barbellGrams = 10_000,
            bands = setOf(BandStrength.HEAVY),
            machines = setOf(Machine.LEG_PRESS, Machine.STATIONARY_BIKE),
            machineLoads = mapOf(Machine.LEG_PRESS to setOf(8_000)),
        )
        val profile = Profile(experience = Experience.REGULAR, equipment = equipment)
        val normal = engine.weekly(profile, emptyList()).days.first()
        assertTrue(normal.exercises.all { HomeTraining.supports(it.exercise.id) })
        for (cleared in listOf(false, true)) {
            val bone = profile.copy(health = HealthFlags(boneDensityConcern = true, boneImpactCleared = cleared))
            val session = engine.weekly(bone, emptyList()).days.first()
            assertTrue(session.exercises.none { it.exercise.id == "leg-press" || it.load.kind == LoadKind.BARBELL })
        }
        val pelvic = profile.copy(health = HealthFlags(pelvicFloorSymptoms = true))
        assertTrue(engine.weekly(pelvic, emptyList()).days.first().exercises.filter {
            it.exercise.focus != Focus.CARDIO
        }.all { it.load.kind == LoadKind.BODYWEIGHT })

        val blocked = profile.copy(health = HealthFlags(cardiovascularConcern = true))
        assertTrue(engine.weekly(blocked, emptyList()).days.isEmpty())
        assertNull(engine.session(blocked, 0, CheckIn(), emptyList()))
        assertTrue(engine.alternatives(blocked, Workout("workout", 1, normal, CheckIn()), 0, emptyList()).isEmpty())
        val cleared = blocked.copy(health = blocked.health.copy(cardiovascularCleared = true))
        assertEquals("bike", engine.weekly(cleared, emptyList()).days.first().at(Focus.CARDIO).exercise.id)

        val combined = cleared.copy(health = cleared.health.copy(
            boneDensityConcern = true, pelvicFloorSymptoms = true, painfulJoints = Joint.entries.toSet(),
        ))
        assertTrue(engine.weekly(combined, emptyList()).days.isEmpty())
    }

    @Test fun structuredSessionIncludesWarmUpMainPhasesCoolDownAndRoleFilteredSwaps() {
        val profile = Profile(daysPerWeek = 2)
        val day0 = engine.session(profile, 0, CheckIn(), emptyList())!!
        val phases = day0.exercises.map { sessionPhase(it.exercise) }
        assertEquals(SessionPhase.WARM_UP, phases.first())
        assertEquals(SessionPhase.COOL_DOWN, phases.last())
        assertTrue(phases.containsAll(listOf(
            SessionPhase.WARM_UP, SessionPhase.STRENGTH, SessionPhase.CARDIO,
            SessionPhase.BALANCE, SessionPhase.MOBILITY, SessionPhase.COOL_DOWN,
        )))
        val draft = Workout("structured", 100, day0, CheckIn())
        val warmUpSwaps = engine.alternatives(profile, draft, 0, emptyList())
        assertTrue(warmUpSwaps.isNotEmpty())
        assertTrue(warmUpSwaps.all { sessionPhase(it.exercise) == SessionPhase.WARM_UP })
    }

    @Test fun newHomeMovementsRespectJointAndEquipmentFilters() {
        val bands = Profile(equipment = Equipment(bands = setOf(BandStrength.LIGHT)))
        val session = engine.session(bands, 0, CheckIn(), emptyList())!!
        val pullSlot = session.exercises.indexOfFirst { it.exercise.focus == Focus.PULL }
        val pullSwaps = engine.alternatives(bands, Workout("b", 10, session, CheckIn()), pullSlot, emptyList())
        assertTrue(pullSwaps.any { it.exercise.id == "band-row" })

        val noBand = Profile()
        val bwSession = engine.session(noBand, 0, CheckIn(), emptyList())!!
        val bwPullSlot = bwSession.exercises.indexOfFirst { it.exercise.focus == Focus.PULL }
        val bwPullSwaps = engine.alternatives(noBand, Workout("bw", 10, bwSession, CheckIn()), bwPullSlot, emptyList())
        assertTrue(bwPullSwaps.none { it.exercise.id == "band-row" })

        val hipKneePain = Profile(health = HealthFlags(painfulJoints = setOf(Joint.HIP, Joint.KNEE)))
        val gentleSession = engine.session(hipKneePain, 0, CheckIn(), emptyList())!!
        assertTrue(gentleSession.exercises.none { it.exercise.id == "glute-bridge" || it.exercise.id == "warmup-march" })
        assertTrue(gentleSession.exercises.any { it.exercise.id == "arm-circles" })
    }

    @Test fun newPlansAndQuickWorkoutsSkipRetiredDrills() {
        val retired = setOf("breath", "seated-balance", "scapular-set", "seated-march", "warmup-rolls",
            "seated-knee", "seated-heel", "hand-mobility", "ankle-mobility")
        for (level in 0..3) {
            val profile = Profile(daysPerWeek = 7, difficulty = level)
            val plans = engine.weekly(profile, emptyList()).days +
                guidedQuickWorkouts.mapNotNull { engine.buildGuidedSession(it, profile, emptyList()) }
            assertTrue(plans.isNotEmpty())
            assertTrue(plans.flatMap { it.exercises }.none { it.exercise.id in retired })
        }
        assertTrue(retired.all { HomeTraining.supports(it) })
    }

    @Test fun expandedScheduleSupports1To7Days5To120MinPreviewAndTop5Alternatives() {
        val fiveMin = Profile(daysPerWeek = 5, minutesPerSession = 5)
        val fiveDayPlan = engine.weekly(fiveMin, emptyList())
        assertEquals(5, fiveDayPlan.days.size)
        assertTrue(fiveDayPlan.days.all { it.minutes == 5 })

        val oneDay = engine.weekly(Profile(daysPerWeek = 1, minutesPerSession = 90), emptyList())
        assertEquals(1, oneDay.days.size)
        assertEquals(90, oneDay.days.single().minutes)

        val blocked = Profile(daysPerWeek = 3, health = HealthFlags(cardiovascularConcern = true, cardiovascularCleared = false))
        assertTrue(engine.weekly(blocked, emptyList()).days.isEmpty())
        val preview = engine.previewWeekly(blocked, emptyList())
        assertEquals(3, preview.days.size)
        assertTrue(preview.notices.first().contains("clearance", ignoreCase = true))

        val loaded = Profile(equipment = Equipment(dumbbells = listOf(WeightStock(3_000, 2)), bands = setOf(BandStrength.LIGHT)))
        val bone = loaded.copy(health = HealthFlags(boneDensityConcern = true))
        val boneSession = engine.weekly(bone, emptyList()).days.first()
        assertTrue(boneSession.exercises.none { it.exercise.id == "dumbbell-rdl" || it.exercise.id == "one-arm-standing-row" })
        val lowerSlot = boneSession.exercises.indexOfFirst { it.exercise.focus == Focus.LOWER_BODY }
        val alts = engine.alternatives(bone, Workout("alt", 10, boneSession, CheckIn()), lowerSlot, emptyList())
        assertTrue(alts.size in 1..5)
        assertTrue(alts.none { it.exercise.id == "dumbbell-rdl" })
    }

    @Test fun everyGuidedWorkoutRequiresCardiovascularClearanceWhenFlagged() {
        val ordinary = Profile(experience = Experience.REGULAR, equipment = Equipment(
            dumbbells = listOf(WeightStock(2_000, 2)), bands = setOf(BandStrength.LIGHT), bench = true,
        ))
        val pending = ordinary.copy(health = HealthFlags(cardiovascularConcern = true))
        val cleared = pending.copy(health = pending.health.copy(cardiovascularCleared = true))

        for (quick in guidedQuickWorkouts) {
            assertNull(quick.id, engine.buildGuidedSession(quick, pending, emptyList()))
            assertNotNull(quick.id, engine.buildGuidedSession(quick, ordinary, emptyList()))
            assertNotNull(quick.id, engine.buildGuidedSession(quick, cleared, emptyList()))
        }
    }

    @Test fun hiddenTargetsTrackExperienceAndFeedbackAcrossPlans() {
        assertEquals(movements.map { it.exercise.id }.toSet(), ExerciseDifficultyCatalog.coached.keys)
        assertTrue(ExerciseDifficultyCatalog.coached.values.all { it.base in 0.0..10.0 })
        assertEquals(2.5, Profile().trainingTarget(), 0.0)
        assertEquals(7.0, Profile(experience = Experience.REGULAR).trainingTarget(), 0.0)
        val equipment = Equipment(dumbbells = listOf(WeightStock(4_000, 2), WeightStock(12_000, 2)), bench = true)
        val profile = Profile(equipment = equipment, difficulty = 0, experience = Experience.REGULAR)
        val easy = engine.weekly(profile, emptyList()).days.first()
        val progressed = profile.afterTrainingFeedback(-1)
        assertEquals(3.25, progressed.trainingTarget(), 0.0)
        val next = engine.weekly(progressed, emptyList()).days.first()
        assertTrue(next != easy)
        assertEquals(2.25, progressed.afterTrainingFeedback(1).trainingTarget(), 0.0)
        val hard = engine.weekly(profile.copy(difficulty = 2), emptyList()).days.first()
        assertTrue(hard.averageDifficulty() > easy.averageDifficulty())
    }

    @Test fun guidedTemplatesKeepTheirMovementFocusAndOwnedLoads() {
        val profile = Profile(experience = Experience.REGULAR, equipment =
            Equipment(dumbbells = listOf(WeightStock(6_000, 2)), bench = true))
        val chest = guidedQuickWorkouts.first { it.id == "chest" }
        val plan = requireNotNull(engine.buildGuidedSession(chest, profile, emptyList()))
        val work = plan.exercises.filter { sessionPhase(it.exercise) == SessionPhase.STRENGTH }
        assertTrue(work.size >= 2)
        assertTrue(work.all { it.exercise.focus == Focus.PUSH })
        assertTrue(work.flatMap { it.loadOptions }.all { it.grams == null || it.grams == 6_000 })
        val arms = guidedQuickWorkouts.first { it.id == "arms" }
        assertNull(engine.buildGuidedSession(arms, Profile(), emptyList()))
    }

    @Test fun quickRoutinesApplyOwnedLoadLimitsAndTrainingFeedback() {
        val heavyOnly = Profile(equipment = Equipment(dumbbells = listOf(WeightStock(24_000, 2))))
        val strength = guidedQuickWorkouts.first { it.id == "quick-10-bone" }
        val safe = requireNotNull(engine.buildGuidedSession(strength, heavyOnly, emptyList()))
        assertTrue(safe.exercises.flatMap { it.loadOptions }.all { it.kind == LoadKind.BODYWEIGHT })

        val spark = guidedQuickWorkouts.first { it.id == "quick-5-spark" }
        val beginner = Profile()
        val first = requireNotNull(engine.buildGuidedSession(spark, beginner, emptyList()))
        val next = requireNotNull(engine.buildGuidedSession(spark, beginner.afterTrainingFeedback(-1), emptyList()))
        val push = first.at(Focus.PUSH)
        val nextPush = next.at(Focus.PUSH)
        assertTrue(nextPush.target() > push.target())
        val workout = Workout("quick-test", 1L, first, CheckIn())
        val warmup = first.exercises.first()
        val warmupSet = SetLog(0, warmup.exercise, warmup.load, warmup.target(), 5, 1L)
        assertFalse(workout.copy(sets = listOf(warmupSet)).hasTrainingSets())
        val workSet = SetLog(first.exercises.indexOf(push), push.exercise, push.load, push.target(), 5, 2L)
        assertTrue(workout.copy(sets = listOf(warmupSet, workSet)).hasTrainingSets())
    }

    @Test fun olderBeginnerStartsWithAnAdjustedRealPlanAndCanProgress() {
        val beginner = Profile(experience = Experience.NEW, difficulty = 2)
        val older = beginner.copy(personal = PersonalDetails(ageYears = 76))
        val youngerPlan = engine.weekly(beginner, emptyList()).days.first()
        val olderPlan = engine.weekly(older, emptyList()).days.first()
        assertTrue(olderPlan.difficultyTarget!! < youngerPlan.difficultyTarget!!)
        assertTrue(olderPlan.at(Focus.LOWER_BODY).sets < youngerPlan.at(Focus.LOWER_BODY).sets)
        assertEquals(olderPlan.averageDifficulty(older), requireNotNull(olderPlan.plannedDifficulty), 0.0001)
        assertTrue(older.afterTrainingFeedback(-1).sessionTarget() > older.sessionTarget())
        val experienced = older.copy(experience = Experience.REGULAR)
        assertEquals(experienced.trainingTarget(), experienced.sessionTarget(), 0.0)
    }

    @Test fun tooHardFeedbackAndLowerProfileTargetAreNotOverriddenByTrainingHistory() {
        val profile = Profile(experience = Experience.REGULAR, difficulty = 2)
        val push = guidedQuickWorkouts.first { it.id == "chest" }
        val prior = requireNotNull(engine.buildGuidedSession(push, profile, emptyList()))
        val movement = prior.at(Focus.PUSH)
        val slot = prior.exercises.indexOf(movement)
        val done = List(movement.sets) { SetLog(slot, movement.exercise, movement.load, movement.maximum, 5, 1L) }
        val workout = Workout("prior", 1L, prior, CheckIn(), done, 2L)
        val right = requireNotNull(engine.buildGuidedSession(push, profile, listOf(workout.copy(feedback = 0))))
        assertEquals(movement.target(), right.at(Focus.PUSH).target())
        val easierProfile = profile.afterTrainingFeedback(1)
        val easier = requireNotNull(engine.buildGuidedSession(push, easierProfile, listOf(workout.copy(feedback = 1))))
        assertTrue(easier.at(Focus.PUSH).sets < movement.sets || easier.at(Focus.PUSH).target() < movement.target())
        val changedProfile = profile.copy(difficulty = 0)
        val afterProfileEdit = requireNotNull(engine.buildGuidedSession(push, changedProfile, listOf(workout)))
        assertTrue(afterProfileEdit.at(Focus.PUSH).sets < movement.sets ||
            afterProfileEdit.at(Focus.PUSH).target() < movement.target())
    }

    private fun buildHistory(profile: Profile, sessions: Int): List<Workout> {
        val history = mutableListOf<Workout>()
        repeat(sessions) { i ->
            val plan = engine.weekly(profile, history).days.first()
            val time = (i + 1).toLong()
            val lower = plan.at(Focus.LOWER_BODY)
            val slot = plan.exercises.indexOf(lower)
            val sets = List(lower.sets) { SetLog(slot, lower.exercise, lower.load, lower.maximum, 5, time) }
            history += Workout("session-$i", time, plan, CheckIn(), sets, time)
        }
        return history
    }

    private fun strengthProfile(vararg grams: Int) = Profile(experience = Experience.REGULAR, difficulty = 0,
        equipment = Equipment(dumbbells = grams.map { WeightStock(it, 2) }))

    private fun SessionPlan.at(focus: Focus) = exercises.first { it.exercise.focus == focus }
}
