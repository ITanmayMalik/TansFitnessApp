package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPreferencesTest {
    private val engine = AlderPlanEngine()

    @Test
    fun structuredSessionScalesWarmUpsMainAndCoolDownsByDuration() {
        val base = Profile(
            experience = Experience.REGULAR,
            daysPerWeek = 3,
            workoutStyle = WorkoutStyle.FULL_BODY,
        )

        val short20 = requireNotNull(engine.session(base.copy(minutesPerSession = 20), 0, CheckIn(), emptyList()))
        assertEquals(1, short20.exercises.count { sessionPhase(it.exercise) == SessionPhase.WARM_UP })
        assertEquals(1, short20.exercises.count { sessionPhase(it.exercise) == SessionPhase.COOL_DOWN })
        assertEquals(4, short20.exercises.count { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) })

        val mid30 = requireNotNull(engine.session(base.copy(minutesPerSession = 30), 0, CheckIn(), emptyList()))
        val midWarmUps = mid30.exercises.filter { sessionPhase(it.exercise) == SessionPhase.WARM_UP }
        val midCoolDowns = mid30.exercises.filter { sessionPhase(it.exercise) == SessionPhase.COOL_DOWN }
        val midMain = mid30.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        assertEquals(2, midWarmUps.size)
        assertEquals(2, midWarmUps.map { it.exercise.id }.toSet().size)
        assertEquals(4, midMain.size)
        assertEquals(2, midCoolDowns.size)
        assertEquals(2, midCoolDowns.map { it.exercise.id }.toSet().size)

        val long45 = requireNotNull(engine.session(base.copy(minutesPerSession = 45), 0, CheckIn(), emptyList()))
        val longWarmUps = long45.exercises.filter { sessionPhase(it.exercise) == SessionPhase.WARM_UP }
        val longCoolDowns = long45.exercises.filter { sessionPhase(it.exercise) == SessionPhase.COOL_DOWN }
        val longMain = long45.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        assertEquals(2, longWarmUps.size)
        assertEquals(5, longMain.size)
        assertEquals(2, longCoolDowns.size)
        assertEquals(SessionPhase.WARM_UP, sessionPhase(long45.exercises.first().exercise))
        assertEquals(SessionPhase.COOL_DOWN, sessionPhase(long45.exercises.last().exercise))
    }

    @Test
    fun workoutStylesShapeFocusDistributions() {
        val equipment = Equipment(
            dumbbells = listOf(WeightStock(5_000, 2), WeightStock(8_000, 2)),
            bench = true,
        )
        val base = Profile(
            experience = Experience.REGULAR,
            daysPerWeek = 4,
            minutesPerSession = 35,
            equipment = equipment,
        )

        val upperLower = engine.weekly(base.copy(workoutStyle = WorkoutStyle.UPPER_LOWER), emptyList()).days
        val day0Main = upperLower[0].exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        val day1Main = upperLower[1].exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        assertTrue(day0Main.count { it.exercise.focus == Focus.PUSH || it.exercise.focus == Focus.PULL } >= 3)
        assertTrue(day1Main.count { it.exercise.focus == Focus.LOWER_BODY } >= 3)

        val coreMob = requireNotNull(engine.session(base.copy(workoutStyle = WorkoutStyle.CORE_MOBILITY), 0, CheckIn(), emptyList()))
        val coreMain = coreMob.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        assertTrue(coreMain.count { it.exercise.focus in setOf(Focus.CORE, Focus.BALANCE, Focus.MOBILITY) } >= 3)

        val cardio = requireNotNull(engine.session(base.copy(workoutStyle = WorkoutStyle.CARDIO_CONDITIONING), 0, CheckIn(), emptyList()))
        assertTrue(cardio.exercises.any { it.exercise.focus == Focus.CARDIO })

        val strengthPlan = requireNotNull(engine.session(base.copy(workoutStyle = WorkoutStyle.STRENGTH), 0, CheckIn(), emptyList()))
        val strengthMain = strengthPlan.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        assertTrue(strengthMain.count { it.exercise.focus in setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL) } >= 4)

        val fullBody = requireNotNull(engine.session(base.copy(workoutStyle = WorkoutStyle.FULL_BODY), 0, CheckIn(), emptyList()))
        val fbFocuses = fullBody.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }.map { it.exercise.focus }.toSet()
        assertTrue(fbFocuses.containsAll(listOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL, Focus.CORE)))
    }

    @Test
    fun equipmentPreferenceBiasesTowardChosenGearWhileRespectingOwnedLoads() {
        val equipment = Equipment(
            dumbbells = listOf(WeightStock(5_000, 2), WeightStock(8_000, 2)),
            kettlebells = listOf(WeightStock(8_000, 2), WeightStock(12_000, 1)),
            bands = setOf(BandStrength.LIGHT, BandStrength.MEDIUM),
            bench = true,
        )
        val base = Profile(
            experience = Experience.REGULAR,
            daysPerWeek = 3,
            minutesPerSession = 35,
            workoutStyle = WorkoutStyle.FULL_BODY,
            equipment = equipment,
        )

        val dbPlan = requireNotNull(engine.session(base.copy(equipmentPreference = EquipmentPreference.MORE_DUMBBELLS), 0, CheckIn(), emptyList()))
        val kbPlan = requireNotNull(engine.session(base.copy(equipmentPreference = EquipmentPreference.MORE_KETTLEBELLS), 0, CheckIn(), emptyList()))
        val morePlan = requireNotNull(engine.session(base.copy(equipmentPreference = EquipmentPreference.MORE_EQUIPMENT), 0, CheckIn(), emptyList()))
        val bwPlan = requireNotNull(engine.session(base.copy(equipmentPreference = EquipmentPreference.MOSTLY_BODYWEIGHT), 0, CheckIn(), emptyList()))

        val dbMain = dbPlan.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        val kbMain = kbPlan.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        val moreMain = morePlan.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        val bwMain = bwPlan.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }

        assertTrue("Expected dumbbells in MORE_DUMBBELLS plan", dbMain.count { it.load.kind == LoadKind.DUMBBELL } >= 2)
        assertTrue("Expected kettlebells in MORE_KETTLEBELLS plan", kbMain.count { it.load.kind == LoadKind.KETTLEBELL } >= 2)
        assertTrue("Expected equipment in MORE_EQUIPMENT plan", moreMain.count { it.load.kind != LoadKind.BODYWEIGHT } >= 3)
        assertTrue("Expected mostly bodyweight in MOSTLY_BODYWEIGHT plan", bwMain.count { it.load.kind == LoadKind.BODYWEIGHT } >= 3)

        // Ensure extra kettlebell moves also resolve in alternatives without crashing.
        val kbSlot = kbPlan.exercises.indexOfFirst { it.load.kind == LoadKind.KETTLEBELL }
        assertTrue(kbSlot >= 0)
        val alts = engine.alternatives(
            base.copy(equipmentPreference = EquipmentPreference.MORE_KETTLEBELLS),
            Workout("kb-alt", 1L, kbPlan, CheckIn()),
            kbSlot,
            emptyList(),
        )
        assertTrue(alts.isNotEmpty())
    }

    @Test
    fun legacyProfileJsonDefaultsWorkoutStyleAndEquipmentPreferenceToBalanced() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"experience":"RETURNING","daysPerWeek":3,"minutesPerSession":30}"""
        val decoded = json.decodeFromString(Profile.serializer(), legacyJson)
        assertEquals(WorkoutStyle.BALANCED, decoded.workoutStyle)
        assertEquals(EquipmentPreference.BALANCED, decoded.equipmentPreference)
    }
}
