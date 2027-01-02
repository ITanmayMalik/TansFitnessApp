package com.alderrhythm.app.engine

import com.alderrhythm.app.catalog.CuratedExerciseLibrary
import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.domain.BandStrength
import com.alderrhythm.app.domain.CheckIn
import com.alderrhythm.app.domain.Exercise
import com.alderrhythm.app.domain.Load
import com.alderrhythm.app.domain.LoadKind
import com.alderrhythm.app.domain.Prescription
import com.alderrhythm.app.domain.SessionPlan
import com.alderrhythm.app.domain.SetLog
import com.alderrhythm.app.domain.Workout
import com.alderrhythm.app.ui.BodyRegion
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusclesTest {
    private val catalog by lazy {
        val asset = "src/main/assets/${ReferenceCatalog.ASSET_PATH}"
        val file = listOf(File(asset), File("app", asset)).first(File::isFile)
        ReferenceCatalog.read(file.inputStream())
    }

    private fun rx(id: String, sets: Int = 3, load: Load = Load()): Prescription {
        val exercise = requireNotNull(plannableMovementById(id)) { "Missing movement: $id" }.exercise
        return Prescription(exercise, load, listOf(load), sets, 8, 10)
    }

    @Test
    fun muscleGroupMatchesBodyRegionOneToOne() {
        assertEquals(BodyRegion.entries.map { it.name }, MuscleGroup.entries.map { it.name })
        assertEquals(BodyRegion.entries.map { it.key }, MuscleGroup.entries.map { it.key })
        assertEquals(BodyRegion.entries.map { it.label }, MuscleGroup.entries.map { it.label })

        MuscleGroup.entries.forEach { muscle ->
            assertEquals(muscle.name, BodyRegion.fromKey(muscle.key)?.name)
        }
        BodyRegion.entries.forEach { region ->
            assertEquals(region.name, MuscleGroup.fromKey(region.key)?.name)
        }

        val expectedAliases = mapOf(
            "delts" to MuscleGroup.SHOULDERS,
            "deltoids" to MuscleGroup.SHOULDERS,
            "abs" to MuscleGroup.ABDOMINALS,
            "core" to MuscleGroup.ABDOMINALS,
            "quads" to MuscleGroup.QUADRICEPS,
            "upper back" to MuscleGroup.UPPER_BACK,
            "rhomboids" to MuscleGroup.UPPER_BACK,
            "hips" to MuscleGroup.ABDUCTORS,
            "trapezius" to MuscleGroup.TRAPS,
            "pecs" to MuscleGroup.CHEST,
            "pectorals" to MuscleGroup.CHEST,
            "hams" to MuscleGroup.HAMSTRINGS,
            "latissimus dorsi" to MuscleGroup.LATS,
            "obliques" to MuscleGroup.OBLIQUES,
            "UPPER_BACK" to MuscleGroup.UPPER_BACK,
            "middle_back" to MuscleGroup.UPPER_BACK,
        )
        expectedAliases.forEach { (alias, expected) ->
            assertEquals("Alias $alias", expected, MuscleGroup.fromKey(alias))
        }
        assertNull(MuscleGroup.fromKey("not-a-muscle"))
    }

    @Test
    fun everyMovementInLibraryPoolsAndGuidedWorkoutsHasPrimaryMuscle() {
        val allIds = linkedSetOf<String>()
        listOf(
            movements,
            planPool,
            swapPool,
            homeGymMovements,
            extraCoolDownMovements,
            extraEquipmentMovements,
            extraSwapMovements,
        ).forEach { list ->
            list.forEach { allIds += it.exercise.id }
        }
        guidedQuickWorkouts.forEach { workout ->
            allIds += workout.exerciseIds
            workout.slots.forEach { slot -> allIds += slot }
        }

        assertTrue(allIds.isNotEmpty())
        allIds.forEach { id ->
            val targets = musclesFor(id)
            assertNotNull("Missing muscle mapping for $id", targets)
            val resolved = requireNotNull(targets)
            // Toe raises work the shins, which have no muscle group.
            assertTrue("Exercise has no primary muscle: $id", resolved.primary.isNotEmpty() || id == "toe-raise")
            assertTrue(
                "Muscle overlaps between primary and secondary for $id",
                (resolved.primary intersect resolved.secondary).isEmpty(),
            )
        }

        guidedQuickWorkouts.forEach { workout ->
            val targets = workout.muscles()
            assertTrue("Guided workout has no primary muscle: ${workout.id}", targets.primary.isNotEmpty())
            assertTrue((targets.primary intersect targets.secondary).isEmpty())
        }
    }

    @Test
    fun everyReferenceCatalogEntryAndMuscleKeyIsCovered() {
        val entries = catalog.browse().flatMap { it.exercises }
        assertEquals(catalog.size, entries.size)
        entries.forEach { entry ->
            val mapped = musclesFor(entry.id)
            assertNotNull("Missing explicit mapping for reference entry: ${entry.id}", mapped)
            // Toe raises work the shins, which have no muscle group.
            if (entry.id != "toe-raise") {
                assertTrue("No primary muscle for reference entry: ${entry.id}", requireNotNull(mapped).primary.isNotEmpty())
                assertTrue("No primary muscle from overload for: ${entry.id}", musclesFor(entry).primary.isNotEmpty())
            }
        }

        catalog.muscles.forEach { key ->
            assertNotNull("Catalog muscle key did not resolve: $key", MuscleGroup.fromKey(key))
        }

        val curated = CuratedExerciseLibrary.guidedIds +
            CuratedExerciseLibrary.referenceIds +
            CuratedExerciseLibrary.variations.values.flatten()
        curated.forEach { id ->
            val mapped = musclesFor(id)
            assertNotNull("Missing muscle mapping for curated entry: $id", mapped)
            assertTrue("No primary muscle for curated entry: $id", requireNotNull(mapped).primary.isNotEmpty() || id == "toe-raise")
        }
    }

    @Test
    fun anatomySpotChecksMatchKeyMovements() {
        assertEquals(
            MuscleTargets(setOf(MuscleGroup.CHEST), setOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS)),
            musclesFor("dumbbell-bench"),
        )
        assertEquals(
            MuscleGroup.LATS,
            requireNotNull(musclesFor("home-gym-lat-pulldown")).primary.single(),
        )
        assertTrue(
            requireNotNull(musclesFor("home-gym-lat-pulldown")).secondary.containsAll(
                listOf(MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS),
            ),
        )
        assertEquals(
            MuscleGroup.UPPER_BACK,
            requireNotNull(musclesFor("home-gym-seated-row")).primary.single(),
        )
        assertTrue(
            requireNotNull(musclesFor("home-gym-seated-row")).secondary.containsAll(
                listOf(MuscleGroup.LATS, MuscleGroup.BICEPS),
            ),
        )
        assertEquals(setOf(MuscleGroup.FOREARMS), requireNotNull(musclesFor("home-gym-preacher-reverse-curl")).primary)
        assertEquals(setOf(MuscleGroup.FOREARMS), requireNotNull(musclesFor("home-gym-wrist-curl")).primary)
        assertEquals(setOf(MuscleGroup.QUADRICEPS), requireNotNull(musclesFor("home-gym-leg-extension")).primary)
        assertEquals(setOf(MuscleGroup.HAMSTRINGS), requireNotNull(musclesFor("home-gym-leg-curl")).primary)
        assertEquals(setOf(MuscleGroup.GLUTES), requireNotNull(musclesFor("home-gym-pull-through")).primary)
        assertEquals(setOf(MuscleGroup.OBLIQUES), requireNotNull(musclesFor("home-gym-pallof-press")).primary)
        assertEquals(setOf(MuscleGroup.OBLIQUES), requireNotNull(musclesFor("home-gym-wood-chop")).primary)
        assertEquals(setOf(MuscleGroup.OBLIQUES), requireNotNull(musclesFor("side-plank")).primary)
        assertEquals(setOf(MuscleGroup.ABDUCTORS), requireNotNull(musclesFor("clamshell")).primary)
        assertEquals(setOf(MuscleGroup.ABDUCTORS), requireNotNull(musclesFor("Side_Leg_Raises")).primary)
        assertEquals(setOf(MuscleGroup.CALVES, MuscleGroup.CHEST), requireNotNull(musclesFor("cooldown-stretch")).primary)
        assertEquals(setOf(MuscleGroup.NECK), requireNotNull(musclesFor("neck-turn")).primary)
        assertEquals(setOf(MuscleGroup.TRAPS), requireNotNull(musclesFor("shoulder-roll")).primary)
        assertEquals(setOf(MuscleGroup.LOWER_BACK), requireNotNull(musclesFor("pelvic-tilt")).primary)

        listOf("barbell-deadlift", "dumbbell-rdl").forEach { id ->
            val targets = requireNotNull(musclesFor(id))
            assertEquals(setOf(MuscleGroup.HAMSTRINGS), targets.primary)
            assertTrue(targets.secondary.containsAll(listOf(MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK)))
        }

        // Alias resolution via exercisePreferenceId
        assertEquals(setOf(MuscleGroup.CHEST), requireNotNull(musclesFor("Dumbbell_Bench_Press")).primary)
        // Unknown ID returns null instead of inventing muscles
        assertNull(musclesFor("unknown-exercise-id"))
    }

    @Test
    fun workoutMusclesAggregatesMainMovementsAndHandlesPureMobilityAndGuided() {
        val chestPlan = SessionPlan(
            dayIndex = 0,
            title = "Chest Day",
            minutes = 20,
            exercises = listOf(rx("warmup-march", sets = 1), rx("dumbbell-bench"), rx("cooldown-stretch", sets = 1)),
        )
        val mainOnly = chestPlan.muscles()
        assertEquals(setOf(MuscleGroup.CHEST), mainOnly.primary)
        assertEquals(setOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS), mainOnly.secondary)
        assertFalse(MuscleGroup.QUADRICEPS in mainOnly.all)
        assertFalse(MuscleGroup.CALVES in mainOnly.all)

        val withPrep = chestPlan.muscles(includeWarmUpAndCoolDown = true)
        assertTrue(withPrep.primary.containsAll(listOf(MuscleGroup.CHEST, MuscleGroup.QUADRICEPS, MuscleGroup.CALVES)))

        val intensity = mainOnly.toBodyMapIntensity()
        assertEquals(1.0f, intensity.getValue(MuscleGroup.CHEST.key), 0.0001f)
        assertEquals(0.45f, intensity.getValue(MuscleGroup.SHOULDERS.key), 0.0001f)
        assertEquals(0.45f, intensity.getValue(MuscleGroup.TRICEPS.key), 0.0001f)

        val mobilityOnly = SessionPlan(
            dayIndex = 0,
            title = "Mobility",
            minutes = 10,
            exercises = listOf(rx("warmup-march", sets = 1), rx("cooldown-stretch", sets = 1)),
        )
        assertTrue(mobilityOnly.muscles().primary.containsAll(listOf(MuscleGroup.QUADRICEPS, MuscleGroup.CALVES, MuscleGroup.CHEST)))

        val draftWithSkipped = Workout(
            id = "w-skip",
            startedAt = 1_000L,
            plan = SessionPlan(0, "Mix", 20, listOf(rx("dumbbell-bench"), rx("barbell-curl"))),
            checkIn = CheckIn(),
            sets = emptyList(),
            skippedSlots = setOf(1),
        )
        assertEquals(setOf(MuscleGroup.CHEST), draftWithSkipped.muscles().primary)

        val benchExercise = requireNotNull(plannableMovementById("dumbbell-bench")).exercise
        val workoutWithSets = draftWithSkipped.copy(
            sets = listOf(SetLog(0, benchExercise, Load(), 8, 5, 2_000L)),
            skippedSlots = emptySet(),
        )
        assertEquals(setOf(MuscleGroup.CHEST), workoutWithSets.muscles().primary)
        assertFalse(MuscleGroup.BICEPS in workoutWithSets.muscles().all)

        // Custom-workout muscle matching helpers
        assertFalse(trainsOnlyPrimaryMuscles("dumbbell-bench", emptySet()))
        assertFalse(matchesWarmUpOrCoolDownMuscles("warmup-march", emptySet()))
        assertTrue(trainsOnlyPrimaryMuscles("dumbbell-bench", setOf(MuscleGroup.CHEST)))
        assertFalse(trainsOnlyPrimaryMuscles("cooldown-stretch", setOf(MuscleGroup.CALVES)))
        assertTrue(trainsOnlyPrimaryMuscles("cooldown-stretch", setOf(MuscleGroup.CALVES, MuscleGroup.CHEST)))
        assertTrue(matchesWarmUpOrCoolDownMuscles("cooldown-stretch", setOf(MuscleGroup.CHEST)))
        assertTrue(matchesWarmUpOrCoolDownMuscles("arm-circles", setOf(MuscleGroup.UPPER_BACK)))
        assertFalse(matchesWarmUpOrCoolDownMuscles("arm-circles", setOf(MuscleGroup.CALVES)))
    }

    @Test
    fun weeklySetsStatsAndIntensityHandleWindowSecondaryVolumeAndEdgeCases() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2027, 1, 10)
        fun epoch(date: LocalDate, hour: Long): Long =
            date.atStartOfDay(zone).plusHours(hour).toInstant().toEpochMilli()

        // Empty history
        assertTrue(weeklySetsPerMuscle(emptyList(), today, zone).isEmpty())
        assertTrue(weeklyMuscleIntensity(emptyList(), today, zone).isEmpty())
        val emptyStats = weeklyMuscleStats(emptyList(), today, zone)
        assertEquals(MuscleGroup.entries.size, emptyStats.size)
        emptyStats.values.forEach { stat ->
            assertEquals(0, stat.primarySets)
            assertEquals(0, stat.secondarySets)
            assertEquals(0L, stat.volumeGrams)
            assertNull(stat.lastTrainedAt)
            assertTrue(stat.exercises.isEmpty())
        }

        val benchRx = rx("dumbbell-bench", load = Load(LoadKind.DUMBBELL, grams = 8_000, pieces = 2))
        val pushupRx = rx("pushup")
        val bandRowRx = rx("band-row", load = Load(LoadKind.BAND, band = BandStrength.MEDIUM))
        val plankRx = rx("plank", sets = 1)
        val warmupRx = rx("warmup-march", sets = 1)
        val curlRx = rx("dumbbell-curl", load = Load(LoadKind.DUMBBELL, grams = 5_000, pieces = 2))
        val plan = SessionPlan(0, "Test", 30, listOf(warmupRx, benchRx, pushupRx, bandRowRx, plankRx, curlRx))

        // Inside 7-day window boundary: today - 6 days
        val insideTime = epoch(today.minusDays(6), 10)
        val insideWorkout = Workout(
            id = "w-in",
            startedAt = insideTime - 60_000L,
            plan = plan,
            checkIn = CheckIn(),
            sets = listOf(
                SetLog(0, warmupRx.exercise, Load(), 45, 2, insideTime),
                SetLog(1, benchRx.exercise, benchRx.load, 10, 5, insideTime + 1_000L),
                SetLog(1, benchRx.exercise, benchRx.load, 8, 5, insideTime + 2_000L),
                SetLog(2, pushupRx.exercise, Load(), 10, 5, insideTime + 3_000L),
                SetLog(3, bandRowRx.exercise, bandRowRx.load, 12, 4, insideTime + 4_000L),
                SetLog(4, plankRx.exercise, Load(), 45, 4, insideTime + 5_000L),
            ),
            finishedAt = insideTime + 10_000L,
        )

        // Outside 7-day window boundary: today - 7 days (should only update lastTrainedAt)
        val outsideTime = epoch(today.minusDays(7), 9)
        val outsideWorkout = Workout(
            id = "w-out",
            startedAt = outsideTime - 60_000L,
            plan = plan,
            checkIn = CheckIn(),
            sets = listOf(
                SetLog(5, curlRx.exercise, curlRx.load, 10, 5, outsideTime),
            ),
            finishedAt = outsideTime + 10_000L,
        )

        // Unfinished draft: must be ignored completely
        val draftTime = epoch(today, 12)
        val draftWorkout = Workout(
            id = "w-draft",
            startedAt = draftTime,
            plan = plan,
            checkIn = CheckIn(),
            sets = listOf(SetLog(5, curlRx.exercise, curlRx.load, 12, 5, draftTime)),
            finishedAt = null,
        )

        val history = listOf(draftWorkout, insideWorkout, outsideWorkout)
        val stats = weeklyMuscleStats(history, today, zone)

        // Chest: 2 dumbbell-bench sets (8000*2*10 + 8000*2*8 = 288000 g) + 1 bodyweight pushup
        val chest = stats.getValue(MuscleGroup.CHEST)
        assertEquals(3, chest.primarySets)
        assertEquals(0, chest.secondarySets)
        assertEquals(3.0, chest.effectiveSets, 0.0001)
        assertEquals(288_000L, chest.volumeGrams)
        assertEquals(insideTime + 3_000L, chest.lastTrainedAt)
        assertEquals(listOf("pushup", "dumbbell-bench"), chest.exercises.map(Exercise::id))

        // Shoulders: secondary on bench (2), pushup (1), band-row (1), plank (1) => 5 secondary = 2.5 effective, 0 volume
        val shoulders = stats.getValue(MuscleGroup.SHOULDERS)
        assertEquals(0, shoulders.primarySets)
        assertEquals(5, shoulders.secondarySets)
        assertEquals(2.5, shoulders.effectiveSets, 0.0001)
        assertEquals(0L, shoulders.volumeGrams)

        // Biceps: secondary on band-row inside window; outside-window curl is older and adds no weekly sets
        val biceps = stats.getValue(MuscleGroup.BICEPS)
        assertEquals(0, biceps.primarySets)
        assertEquals(1, biceps.secondarySets)
        assertEquals(0.5, biceps.effectiveSets, 0.0001)
        assertEquals(0L, biceps.volumeGrams)
        assertEquals(insideTime + 4_000L, biceps.lastTrainedAt)
        assertEquals(listOf("band-row"), biceps.exercises.map(Exercise::id))

        // Check a muscle trained ONLY outside window (e.g., with only outsideWorkout)
        val outsideOnlyStats = weeklyMuscleStats(listOf(outsideWorkout, draftWorkout), today, zone)
        assertEquals(0, outsideOnlyStats.getValue(MuscleGroup.BICEPS).totalSets)
        assertEquals(outsideTime, outsideOnlyStats.getValue(MuscleGroup.BICEPS).lastTrainedAt)
        assertTrue(outsideOnlyStats.getValue(MuscleGroup.BICEPS).exercises.isEmpty())

        // Warm-up excluded by default, included when requested
        assertEquals(0, stats.getValue(MuscleGroup.QUADRICEPS).totalSets)
        val withWarmUp = weeklyMuscleStats(history, today, zone, includeWarmUpAndCoolDown = true)
        assertEquals(1, withWarmUp.getValue(MuscleGroup.QUADRICEPS).primarySets)

        // Primary exercises listed before secondary exercises even when the secondary set is newer
        val mixedWorkout = Workout(
            id = "w-mix",
            startedAt = epoch(today, 8),
            plan = SessionPlan(0, "Mix", 20, listOf(rx("dumbbell-bench"), rx("dumbbell-triceps-extension"))),
            checkIn = CheckIn(),
            sets = listOf(
                SetLog(1, rx("dumbbell-triceps-extension").exercise, Load(), 10, 5, epoch(today, 8)),
                SetLog(0, benchRx.exercise, Load(), 10, 5, epoch(today, 8) + 1_000L),
                SetLog(0, benchRx.exercise, Load(), 8, 5, epoch(today, 8) + 2_000L),
            ),
            finishedAt = epoch(today, 8) + 3_000L,
        )
        val tricepsExercises = weeklyMuscleStats(listOf(mixedWorkout), today, zone)
            .getValue(MuscleGroup.TRICEPS)
            .exercises
            .map(Exercise::id)
        assertEquals(listOf("dumbbell-triceps-extension", "dumbbell-bench"), tricepsExercises)

        // Intensity clamping and invalid target guards
        val intensity = weeklyMuscleIntensity(history, today, zone, targetWeeklySets = 2.0)
        assertEquals(1.0f, intensity.getValue(MuscleGroup.CHEST.key), 0.0001f)
        assertEquals(0.25f, intensity.getValue(MuscleGroup.BICEPS.key), 0.0001f)
        val guarded = weeklyMuscleIntensity(history, today, zone, targetWeeklySets = Double.NaN)
        assertEquals(0.3f, guarded.getValue(MuscleGroup.CHEST.key), 0.0001f)
        val guardedZero = weeklyMuscleIntensity(history, today, zone, targetWeeklySets = 0.0)
        assertEquals(0.3f, guardedZero.getValue(MuscleGroup.CHEST.key), 0.0001f)
    }
}
