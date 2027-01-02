package com.alderrhythm.app.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.MuscleGroup
import com.alderrhythm.app.engine.guidedQuickWorkouts
import com.alderrhythm.app.engine.movements
import com.alderrhythm.app.engine.swapPool
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Uses the app's real database and settings files, the way the screens do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, application = Application::class)
class LocalFitnessRepositoryTest {
    private val engine = AlderPlanEngine()
    private lateinit var repo: LocalFitnessRepository
    private val profile = Profile(experience = Experience.RETURNING, daysPerWeek = 3,
        equipment = Equipment(dumbbells = listOf(4_000, 5_000, 6_000, 8_000).map { WeightStock(it, 2) }, bench = true))

    private fun freshDatabase() {
        val field = FitnessDatabase::class.java.getDeclaredField("instance").apply { isAccessible = true }
        (field.get(null) as FitnessDatabase?)?.close()
        field.set(null, null)
        ApplicationProvider.getApplicationContext<Application>().deleteDatabase("alder.db")
        repo = LocalFitnessRepository(ApplicationProvider.getApplicationContext(), engine)
    }

    @Before fun open() = freshDatabase()
    @After fun close() { FitnessDatabase.open(ApplicationProvider.getApplicationContext()).close() }

    private suspend fun state() = repo.state.first()
    private suspend fun logAll(w: Workout, slots: Iterable<Int> = w.plan.exercises.indices) = slots.forEach { slot ->
        val rx = state().draft!!.plan.exercises[slot]
        repeat(rx.sets) { repo.recordSet(w.id, slot, rx.exercise.id, it, rx.load, rx.target(), null) }
    }
    private suspend fun refuses(what: String, block: suspend () -> Unit) {
        val failed = try { block(); false } catch (_: IllegalStateException) { true } catch (_: IllegalArgumentException) { true }
        assertTrue("$what should be refused", failed)
    }

    @Test fun lightMobilityStartsWithAnyPainfulJoints() = runBlocking {
        for (joints in listOf(setOf(Joint.SHOULDER), setOf(Joint.NECK, Joint.ANKLE), setOf(Joint.NECK, Joint.FOOT))) {
            freshDatabase()
            repo.saveProfile(profile.copy(health = HealthFlags(painfulJoints = joints)))
            val plan = repo.startRestorativeSession().plan
            assertEquals(RESTORATIVE_TITLE, plan.title)
            assertTrue("$joints", plan.exercises.isNotEmpty() && plan.exercises.all { it.sets == 1 })
            val unsafe = (movements + swapPool).filter { m -> m.joints.any { it in joints } }.map { it.exercise.id }
            assertTrue("$joints", plan.exercises.none { it.exercise.id in unsafe })
        }
    }

    @Test fun lightMobilityWithNothingSuitableSaysWhy() = runBlocking {
        repo.saveProfile(profile.copy(health = HealthFlags(painfulJoints = Joint.entries.toSet())))
        val failed = runCatching { repo.startRestorativeSession() }.exceptionOrNull()
        assertTrue(failed?.message.orEmpty().contains("mobility"))
        assertNull(state().draft)
    }

    @Test fun savingASettingKeepsAnOpenMobilitySession() = runBlocking {
        repo.saveProfile(profile)
        val started = repo.startRestorativeSession()
        repo.saveProfile(state().profile!!.copy(health = HealthFlags(painfulJoints = setOf(Joint.SHOULDER))))
        val draft = state().draft!!
        assertEquals(started.id, draft.id)
        assertEquals(RESTORATIVE_TITLE, draft.plan.title)
        assertTrue(draft.plan.exercises.none { it.exercise.id == "arm-circles" })
    }

    @Test fun aWronglyLoggedSetCanBeCorrectedAndRemoved() = runBlocking {
        repo.saveProfile(profile)
        val workout = repo.startWorkout(state().profile!!.let { engine.weekly(it, emptyList()).days.first().dayIndex }, CheckIn())
        val rx = workout.plan.exercises.first()
        repo.recordSet(workout.id, 0, rx.exercise.id, 0, rx.load, rx.target(), null)
        val logged = state().draft!!.sets.single()
        repo.updateSet(workout.id, 0, 0, logged.loggedAt, logged.load, rx.target() + 1)
        assertEquals(rx.target() + 1, state().draft!!.sets.single().amount)
        refuses("a stale removal") { repo.removeSet(workout.id, 0, 0, logged.loggedAt - 1) }
        repo.removeSet(workout.id, 0, 0, logged.loggedAt)
        assertTrue(state().draft!!.sets.isEmpty())
    }

    @Test fun aPastActivityKeepsItsDayAndNotesSurviveWithoutEndingTheWorkout() = runBlocking {
        repo.saveProfile(profile)
        val then = System.currentTimeMillis() - 2 * 24 * 60 * 60 * 1000L
        val yoga = Exercise(PAST_ACTIVITY_PREFIX + "yoga", "Yoga", Focus.MOBILITY, "Added by hand.", TargetUnit.SECONDS)
        repo.logQuickActivity("Yoga", yoga, 1_800, then)
        assertEquals(then, state().history.single().finishedAt)
        val day = engine.weekly(profile, emptyList()).days.first().dayIndex
        val workout = repo.startWorkout(day, CheckIn())
        repo.setExerciseNote(workout.plan.exercises.first().exercise.id, "Seat on 3")
        assertEquals(listOf("Seat on 3"), state().profile!!.exerciseNotes.values.toList())
        assertEquals(workout.id, state().draft?.id)
    }

    @Test fun customDraftRetainsSelectionCheckInAndAdjustedSetsAcrossReopen() = runBlocking {
        repo.saveProfile(profile)
        val checkIn = CheckIn(sleep = Severity.MILD)
        val planned = requireNotNull(engine.customWorkout(
            profile, setOf(MuscleGroup.CHEST), 25, checkIn = checkIn,
        ).plan)
        val started = repo.startCustomWorkout(planned)
        assertEquals(checkIn, started.checkIn)
        repo.saveProfile(profile.copy(daysPerWeek = 4))
        val refreshed = state().draft!!
        assertEquals(planned.customMuscles, refreshed.plan.customMuscles)
        repo.beginWorkout(started.id)
        logAll(refreshed, listOf(0))
        val logged = state().draft!!
        repo.adjustWorkout(started.id, WorkoutAdjustment.EASIER)
        val adjusted = state().draft!!
        assertEquals(logged.sets, adjusted.sets)
        assertNotEquals(logged.plan.exercises, adjusted.plan.exercises)
        repo = LocalFitnessRepository(ApplicationProvider.getApplicationContext(), engine)
        assertEquals(adjusted, state().draft)
        assertEquals(adjusted, decodeBackup(repo.exportBackup().contents).workouts.single())
    }

    @Test fun aFullWorkoutIsSavedWithPointsAndFeedback() = runBlocking {
        repo.saveProfile(profile)
        val w = repo.startWorkout(0, CheckIn())
        refuses("a second workout") { repo.startWorkout(1, CheckIn()) }
        repo.beginWorkout(w.id)
        logAll(w)
        refuses("an extra set") { val rx = w.plan.exercises[0]; repo.recordSet(w.id, 0, rx.exercise.id, rx.sets, rx.load, rx.target(), null) }
        repo.finishWorkout(w.id, -1)
        val s = state()
        assertNull(s.draft)
        assertEquals(w.plan.exercises.sumOf { it.sets }, s.history.single().sets.size)
        assertFalse(s.history.single().endedEarly)
        assertEquals(60 + 15 * s.history.single().sets.size, GamificationEngine.pointsSummary(s).totalPoints)
        assertTrue(s.profile!!.trainingScore!! > 4.5)
    }

    @Test fun endingWithNothingLoggedDoesNotCountAsAWorkout() = runBlocking {
        repo.saveProfile(profile)
        val w = repo.startWorkout(0, CheckIn())
        repo.skipMovement(w.id, 0)
        repo.finishWorkout(w.id, null)
        assertNull(state().draft)
        assertTrue("an empty workout was saved as done", state().history.isEmpty())
        repo.startWorkout(0, CheckIn()); Unit
    }

    @Test fun endingEarlyKeepsWhatWasDone() = runBlocking {
        repo.saveProfile(profile)
        val w = repo.startWorkout(0, CheckIn())
        logAll(w, listOf(0))
        repo.finishWorkout(w.id, null)
        assertTrue(state().history.single().endedEarly)
        assertEquals(profile.trainingScore, state().profile!!.trainingScore)
    }

    @Test fun swapAndSkipRules() = runBlocking {
        repo.saveProfile(profile)
        val w = repo.startWorkout(0, CheckIn())
        val options = engine.alternatives(profile, w, 3, emptyList())
        assertTrue(options.size in 3..5)
        repo.substitute(w.id, 3, options[0].exercise.id)
        assertEquals(options[0].exercise.id, state().draft!!.plan.exercises[3].exercise.id)
        refuses("a swap to something already in the workout") { repo.substitute(w.id, 3, w.plan.exercises[4].exercise.id) }
        repo.skipMovement(w.id, 4); assertTrue(4 in state().draft!!.skippedSlots)
        repo.unskipMovement(w.id, 4); assertFalse(4 in state().draft!!.skippedSlots)
        logAll(w, listOf(2))
        refuses("swapping a started exercise") { repo.substitute(w.id, 2, options[1].exercise.id) }
        refuses("skipping a started exercise") { repo.skipMovement(w.id, 2) }
    }

    @Test fun dislikesAndHiddenWorkoutsAreRemembered() = runBlocking {
        repo.saveProfile(profile)
        val w = repo.startWorkout(0, CheckIn())
        val id = w.plan.exercises[3].exercise.id
        repo.updateExercisePreference(id, ExercisePreference(reaction = ExerciseReaction.LESS, reactionOverride = true))
        assertTrue(state().draft!!.plan.exercises.none { it.exercise.id == id })
        val saved = state().profile!!
        assertTrue(engine.weekly(saved, emptyList()).days.none { day -> day.exercises.any { it.exercise.id == id } })
        repo.updateExercisePreference(id, ExercisePreference(starred = true))
        assertTrue(state().profile!!.exercisePreferences.values.single().starred)
        val quick = guidedQuickWorkouts.first().id
        repo.setWorkoutHidden(quick, true); assertEquals(setOf(quick), state().profile!!.hiddenWorkouts)
        repo.setWorkoutHidden(quick, false); assertTrue(state().profile!!.hiddenWorkouts.isEmpty())
    }

    @Test fun chosenWeightIsKeptForTheNextWorkout() = runBlocking {
        repo.saveProfile(profile)
        val w = repo.startWorkout(1, CheckIn())
        val slot = w.plan.exercises.indexOfFirst { it.loadOptions.size > 1 }
        assertTrue(slot >= 0)
        val rx = w.plan.exercises[slot]; val other = rx.loadOptions.first { it != rx.load }
        repo.updateWorkoutLoad(w.id, slot, rx.exercise.id, other)
        assertEquals(other, state().draft!!.plan.exercises[slot].load)
        refuses("a weight the person does not own") { repo.updateWorkoutLoad(w.id, slot, rx.exercise.id, other.copy(grams = 99_000)) }
        logAll(w); repo.finishWorkout(w.id, 0)
        val s = state()
        engine.weekly(s.profile!!, s.history).days.flatMap { it.exercises }.filter { it.exercise.id == rx.exercise.id }
            .forEach { assertEquals(other, it.load) }
    }

    @Test fun changingTheProfileDuringAWorkout() = runBlocking {
        repo.saveProfile(profile)
        val w = repo.startWorkout(0, CheckIn())
        repo.saveProfile(profile.copy(personal = PersonalDetails(name = "A")))
        assertEquals(w.plan, state().draft!!.plan)
        repo.saveProfile(profile.copy(minutesPerSession = 45))
        assertEquals(45, state().draft!!.plan.minutes)
        logAll(w, listOf(0))
        repo.saveProfile(profile.copy(minutesPerSession = 15))
        assertNull(state().draft)
        assertTrue(state().history.single().endedEarly)
    }

    @Test fun guidedWorkoutsAllStartAndFinish() = runBlocking {
        repo.saveProfile(profile)
        for (quick in guidedQuickWorkouts) {
            val s = state()
            val plan = engine.buildGuidedSession(quick, s.profile!!, s.history) ?: error("${quick.title} has no plan")
            val w = repo.startCustomWorkout(plan)
            logAll(w, listOf(0, 3)); repo.finishWorkout(w.id, 0)
        }
        assertEquals(guidedQuickWorkouts.size, state().history.size)
    }

    @Test fun stepsGoalsAndSettings() = runBlocking {
        repo.saveProfile(profile)
        repo.addSteps("2026-12-20", 3_000); repo.addSteps("2026-12-20", 1_500)
        assertEquals(4_500, state().dailyLogs["2026-12-20"]!!.steps)
        repo.updateSteps("2026-12-20", 8_000); repo.addSteps("2026-12-20", 100)
        assertEquals(8_100, state().dailyLogs["2026-12-20"]!!.steps)
        repo.setStepGoal(5_000); assertEquals(5_000, state().stepGoal)
        repo.setRestSeconds(90); assertEquals(90, state().restSeconds)
        refuses("a 5 minute rest") { repo.setRestSeconds(300) }
        repo.setThemeMode("DARK"); assertEquals("DARK", state().themeMode)
        repo.setReducedMotion(true); assertTrue(state().reducedMotion)
        repo.setRestSeconds(60); repo.setThemeMode("LIGHT"); repo.setReducedMotion(false); repo.setStepGoal(7_500)
    }

    @Test fun aBackupRestoresEverythingOnANewPhone() = runBlocking {
        repo.saveProfile(profile)
        val w = repo.startWorkout(0, CheckIn()); logAll(w); repo.finishWorkout(w.id, 1)
        repo.saveGpsSession(GpsSession("route", GpsActivityKind.WALK, "Walk", 1_000, 600, 900.0, 0, listOf(GpsPoint(1.0, 2.0, 3))))
        repo.addSteps("2026-12-21", 6_000)
        val before = state(); val file = repo.exportBackup().contents
        assertEquals(BackupImport(0, 0, 0), repo.importBackup(file))
        freshDatabase()
        assertNull(state().profile)
        assertEquals(BackupImport(1, 1, 1), repo.importBackup(file))
        val after = state()
        assertEquals(before.profile, after.profile); assertEquals(before.history, after.history)
        assertEquals(before.gpsSessions, after.gpsSessions); assertEquals(before.dailyLogs, after.dailyLogs)
        refuses("a broken file") { repo.importBackup("{oops") }
        assertEquals(after.history, state().history)
    }
}
