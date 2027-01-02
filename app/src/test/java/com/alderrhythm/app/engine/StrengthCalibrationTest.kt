package com.alderrhythm.app.engine

import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.domain.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class StrengthCalibrationTest {
    @Test
    fun tableCoversBothCatalogsWithValidRanges() {
        val assets = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.exists() }
        val reference = File(assets, ReferenceCatalog.ASSET_PATH).inputStream().use(ReferenceCatalog::read)
        assertEquals(152, reference.size)
        assertEquals(reference.browse().flatMap { it.exercises }.map { it.id }.toSet(), ExerciseDifficultyCatalog.reference.keys)
        assertEquals(movements.map { it.exercise.id }.toSet(), ExerciseDifficultyCatalog.coached.keys)
        for (rating in ExerciseDifficultyCatalog.coached.values + ExerciseDifficultyCatalog.reference.values) {
            assertTrue(rating.minimum in 0.0..rating.base)
            assertTrue(rating.maximum in rating.base..10.0)
        }
        assertEquals(ExerciseRating(5.0, 3.5, 8.0, ScalingType.WEIGHTED), ExerciseDifficultyCatalog.find("dumbbell-bench"))
        assertEquals(7.0, ExerciseDifficultyCatalog.find("Barbell_Squat")!!.base, 0.0)
    }

    @Test
    fun modifiersRespectIntensityBoundariesDurationAndTheExerciseRange() {
        val bench = requireNotNull(ExerciseDifficultyCatalog.find("dumbbell-bench"))
        val intensities = listOf(0.49 to 3.5, 0.50 to 4.5, 0.60 to 4.5, 0.61 to 5.0, 0.75 to 5.0,
            0.76 to 6.0, 0.89 to 6.5, 0.90 to 7.0)
        intensities.forEach { (ratio, expected) ->
            assertEquals(expected, bench.effectiveDifficulty(relativeLoad = ratio, target = 8), 0.0)
        }
        assertEquals(3.5, bench.effectiveDifficulty(relativeLoad = 0.3, perceivedEffort = 9.0), 0.0)
        assertEquals(5.0, bench.effectiveDifficulty(perceivedEffort = 7.0, target = 12), 0.0)
        assertEquals(6.5, bench.effectiveDifficulty(perceivedEffort = 8.0, target = 13), 0.0)
        assertEquals(5.0, bench.effectiveDifficulty(target = 59, unit = TargetUnit.SECONDS), 0.0)
        assertEquals(5.5, bench.effectiveDifficulty(target = 60, unit = TargetUnit.SECONDS), 0.0)
        assertEquals(5.5, bench.effectiveDifficulty(slowEccentric = true), 0.0)
        assertEquals(8.0, bench.effectiveDifficulty(relativeLoad = 1.0, intensityTechnique = true, form = ExerciseForm.UNILATERAL), 0.0)
        assertEquals(4.0, bench.effectiveDifficulty(form = ExerciseForm.ASSISTED), 0.0)
        val stretch = requireNotNull(ExerciseDifficultyCatalog.find("cooldown-stretch"))
        assertEquals(2.0, stretch.effectiveDifficulty(perceivedEffort = 10.0, intensityTechnique = true), 0.0)
    }

    @Test
    fun estimatesPreferLiftSpecificReportedValuesOverBodyWeight() {
        val beginner = Profile(personal = PersonalDetails(bodyWeightGrams = 80_000))
        assertEquals(40_000.0, beginner.estimatedMaxGrams("barbell-deadlift")!!, 0.0)
        assertEquals(36_000.0, beginner.estimatedMaxGrams("barbell-bench")!!, 0.0)
        assertEquals(28_000.0, beginner.estimatedMaxGrams("standing-press")!!, 0.0)
        assertEquals(6_000.0, beginner.estimatedMaxGrams("hammer-curl")!!, 0.0)
        assertEquals(56_000.0, beginner.copy(experience = Experience.RETURNING).estimatedMaxGrams("barbell-deadlift")!!, 0.01)
        assertEquals(100_000.0, beginner.copy(experience = Experience.REGULAR).estimatedMaxGrams("barbell-deadlift")!!, 0.0)
        assertNull(Profile().estimatedMaxGrams("barbell-deadlift"))
        val reported = beginner.copy(strength = StrengthProfile(reported = mapOf(
            "barbell-bench" to StrengthEntry(50_000),
            "standing-press" to StrengthEntry(30_000, 8),
        )))
        assertEquals(50_000.0, reported.estimatedMaxGrams("barbell-bench")!!, 0.0)
        assertEquals(38_000.0, reported.estimatedMaxGrams("standing-press")!!, 0.01)
        val pair = Load(LoadKind.DUMBBELL, grams = 10_000, pieces = 2)
        assertEquals(20_000.0 / 38_000, reported.relativeLoad("standing-press", pair)!!, 0.00001)
        assertNull(reported.relativeLoad("standing-press", Load(LoadKind.BAND, band = BandStrength.LIGHT)))
    }

    @Test
    fun oneHandPressesAndRowsStartNoHeavierPerHandThanTwoHandOnes() {
        val pairs = mapOf(
            "dumbbell-floor" to "dumbbell-bench", "overhead-press" to "standing-press",
            "dumbbell-row" to "standing-press", "one-arm-standing-row" to "standing-press",
        )
        for (experience in Experience.entries) {
            val profile = Profile(experience = experience, personal = PersonalDetails(bodyWeightGrams = 70_000))
            for ((single, double) in pairs) {
                val oneHand = profile.estimatedMaxGrams(single)!!
                val perHand = profile.estimatedMaxGrams(double)!! / 2
                assertTrue("$single $experience $oneHand > $perHand", oneHand <= perHand + 0.01)
                // The heaviest bell offered in one hand is no heavier than each of a pair.
                for (grams in 1_000..60_000 step 500) {
                    if (profile.relativeLoadAllowed(single, Load(LoadKind.DUMBBELL, grams), false)) {
                        assertTrue("$single $experience $grams",
                            profile.relativeLoadAllowed(double, Load(LoadKind.DUMBBELL, grams, 2), false))
                    }
                }
            }
        }
    }

    @Test
    fun aReturningUserIsNotHandedATwoHandWeightForAOneArmPress() {
        val profile = Profile(
            experience = Experience.RETURNING,
            personal = PersonalDetails(bodyWeightGrams = 70_000),
            equipment = Equipment(dumbbells = (2..30 step 2).map { WeightStock(it * 1_000, 2) }),
        )
        for (id in listOf("dumbbell-floor", "overhead-press", "one-arm-standing-row")) {
            val load = AlderPlanEngine().suggestedLoad(profile, id)
            assertTrue("$id $load", load == null || load.grams!! <= 14_000)
        }
    }

    @Test
    fun reportedEffortCalibratesTheNextWorkoutWithoutChangingReportedMaxes() {
        val id = "barbell-bench"
        val exercise = requireNotNull(movementById(id)).exercise
        val profile = Profile(strength = StrengthProfile(reported = mapOf(id to StrengthEntry(100_000))))
        val load = Load(LoadKind.BARBELL, 60_000)
        val plan = SessionPlan(0, "Chest", 25, listOf(Prescription(exercise, load, listOf(load), 2, 6, 10)))
        val log = SetLog(0, exercise, load, 8, 9, 100L, effortReported = true, effectiveDifficulty = 4.5)
        val workout = Workout("calibration", 90L, plan, CheckIn(), listOf(log, log))
        assertEquals(4.5, workout.averageRecordedDifficulty()!!, 0.0)
        val calibrated = profile.afterLoggedEffort(workout)
        assertTrue(calibrated.estimatedMaxGrams(id)!! in 92_000.0..99_999.0)
        assertEquals(profile.strength.reported, calibrated.strength.reported)
        assertEquals(profile, profile.afterLoggedEffort(workout.copy(sets = listOf(log.copy(effortReported = false)))))
        val easier = log.copy(load = Load(LoadKind.BARBELL, 80_000), effort = 5)
        assertEquals(104_000.0, profile.afterLoggedEffort(workout.copy(sets = listOf(easier))).estimatedMaxGrams(id)!!, 0.0)
        assertEquals(profile, profile.afterLoggedEffort(workout.copy(plan = plan.copy(lighter = true), sets = listOf(easier))))
        assertTrue(calibrated.strength.withReports(mapOf(id to StrengthEntry(120_000))).estimatedMaxGrams.isEmpty())
    }

    @Test
    fun anOwnedLoadForAReportedLiftIsLimitedByItsRelativeIntensity() {
        val chest = guidedQuickWorkouts.first { it.id == "chest" }
        val profile = Profile(
            experience = Experience.REGULAR,
            difficulty = 3,
            equipment = Equipment(
                bench = true,
                barbellGrams = 20_000,
                plates = listOf(WeightStock(20_000, 2), WeightStock(30_000, 2)),
            ),
            strength = StrengthProfile(reported = mapOf("barbell-bench" to StrengthEntry(100_000))),
        )
        val bench = requireNotNull(AlderPlanEngine().buildGuidedSession(chest, profile, emptyList()))
            .exercises.first { it.exercise.id == "barbell-bench" }
        assertEquals(listOf(20_000, 60_000, 80_000), bench.loadOptions.map(Load::grams))
        assertEquals(80_000, bench.load.grams)
    }

    @Test
    fun recommendationsRespectKnownRelativeLimitsAndOwnedLoads() {
        val workout = guidedQuickWorkouts.first { it.id == "chest" }
        val profile = Profile(
            experience = Experience.REGULAR,
            difficulty = 2,
            equipment = Equipment(bench = true, dumbbells = listOf(WeightStock(5_000, 2), WeightStock(8_000, 2))),
            strength = StrengthProfile(reported = mapOf("dumbbell-bench" to StrengthEntry(16_000))),
        )
        val plan = requireNotNull(AlderPlanEngine().buildGuidedSession(workout, profile, emptyList()))
        val bench = plan.exercises.first { it.exercise.id == "dumbbell-bench" }
        assertEquals(listOf(Load(LoadKind.DUMBBELL, grams = 5_000, pieces = 2)), bench.loadOptions)
    }
}
