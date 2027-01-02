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
        assertTrue(short20.exercises.count { sessionPhase(it.exercise) == SessionPhase.WARM_UP } >= 2)
        assertTrue(short20.exercises.count { sessionPhase(it.exercise) == SessionPhase.COOL_DOWN } >= 1)
        assertEquals(6, short20.exercises.count { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) })

        val mid30 = requireNotNull(engine.session(base.copy(minutesPerSession = 30), 0, CheckIn(), emptyList()))
        val midWarmUps = mid30.exercises.filter { sessionPhase(it.exercise) == SessionPhase.WARM_UP }
        val midCoolDowns = mid30.exercises.filter { sessionPhase(it.exercise) == SessionPhase.COOL_DOWN }
        val midMain = mid30.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        assertTrue(midWarmUps.size >= 3)
        assertEquals(midWarmUps.size, midWarmUps.map { it.exercise.id }.toSet().size)
        assertTrue(midWarmUps.all { it.sets == 1 && it.workSeconds() <= 60 })
        assertEquals(6, midMain.size)
        assertTrue(midCoolDowns.size >= 2)

        val long45 = requireNotNull(engine.session(base.copy(minutesPerSession = 45), 0, CheckIn(), emptyList()))
        val longWarmUps = long45.exercises.filter { sessionPhase(it.exercise) == SessionPhase.WARM_UP }
        val longCoolDowns = long45.exercises.filter { sessionPhase(it.exercise) == SessionPhase.COOL_DOWN }
        val longMain = long45.exercises.filter { sessionPhase(it.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN) }
        assertTrue(longWarmUps.size > midWarmUps.size)
        assertEquals(7, longMain.size)
        assertTrue(longCoolDowns.size >= midCoolDowns.size)
        assertEquals(SessionPhase.WARM_UP, sessionPhase(long45.exercises.first().exercise))
        assertEquals(SessionPhase.COOL_DOWN, sessionPhase(long45.exercises.last().exercise))
    }

    @Test
    fun everyWorkoutHasWarmUpsSixOrSevenExercisesAndACoolDown() {
        val kits = listOf(
            Equipment(),
            Equipment(bands = setOf(BandStrength.LIGHT)),
            Equipment(dumbbells = listOf(WeightStock(5_000, 2), WeightStock(8_000, 2)),
                kettlebells = listOf(WeightStock(8_000, 2)), bands = setOf(BandStrength.MEDIUM), bench = true),
        )
        val healths = listOf(HealthFlags(), HealthFlags(boneDensityConcern = true), HealthFlags(pelvicFloorSymptoms = true),
            HealthFlags(cardiovascularConcern = true, cardiovascularCleared = true))
        var checked = 0
        val fit = sortedMapOf<String, MutableList<Double>>()
        for (kit in kits) for (health in healths) for (level in 0..3) for (style in WorkoutStyle.entries) for (minutes in listOf(5, 25, 45, 60)) {
            val profile = Profile(experience = Experience.entries[level.coerceAtMost(2)], difficulty = level, daysPerWeek = 4,
                minutesPerSession = minutes, workoutStyle = style, equipment = kit, health = health)
            val lighter = (0..3).mapNotNull { engine.session(profile, it, CheckIn(sleep = Severity.MODERATE), emptyList()) }
            val guided = if (style == WorkoutStyle.BALANCED && minutes == 25) {
                guidedQuickWorkouts.mapNotNull { engine.buildGuidedSession(it, profile, emptyList()) }
            } else emptyList()
            val weekly = engine.weekly(profile, emptyList()).days
            assertEquals(4, weekly.size)
            assertEquals(4, lighter.size)
            for (plan in weekly + lighter + guided) {
                val label = "${plan.title} level=$level style=$style minutes=$minutes kit=${kits.indexOf(kit)} $health: " +
                    plan.exercises.joinToString { it.exercise.id }
                val phases = plan.exercises.map { sessionPhase(it.exercise) }
                val warmUps = phases.takeWhile { it == SessionPhase.WARM_UP }.size
                assertTrue(label, warmUps >= 1)
                assertEquals(label, SessionPhase.COOL_DOWN, phases.last())
                val cool = phases.size - phases.takeLastWhile { it == SessionPhase.COOL_DOWN }.size
                val main = phases.subList(warmUps, cool)
                assertTrue(label, main.size in 6..7)
                assertTrue(label, main.none { it == SessionPhase.WARM_UP || it == SessionPhase.COOL_DOWN })
                assertEquals(label, plan.exercises.size, plan.exercises.map { it.exercise.id }.toSet().size)
                val seconds = plan.exercises.map { it.plannedSeconds() }.toMutableList()
                seconds[seconds.lastIndex] -= plan.exercises.last().changeoverSeconds()
                val total = seconds.sum().toDouble()
                val split = listOf(seconds.take(warmUps).sum() / total, seconds.subList(warmUps, cool).sum() / total,
                    seconds.drop(cool).sum() / total)
                assertEquals("$label $split", WARM_UP_SHARE, split[0], 0.03)
                assertEquals("$label $split", MAIN_SHARE, split[1], 0.03)
                assertEquals("$label $split", COOL_DOWN_SHARE, split[2], 0.03)
                fit.getOrPut("${plan.minutes} min ${if (plan.lighter) "lighter" else "level $level"}") { mutableListOf() } += total / 60
                checked++
            }
        }
        fit.forEach { (k, v) -> println("FIT $k: %.1f avg, %.1f to %.1f".format(v.average(), v.min(), v.max())) }
        assertTrue(checked > 6_000)
    }

    @Test
    fun jointLimitsWinOverTheExerciseCount() {
        val profile = Profile(experience = Experience.REGULAR, health = HealthFlags(painfulJoints = setOf(Joint.SHOULDER, Joint.KNEE)))
        val plans = engine.weekly(profile, emptyList()).days +
            guidedQuickWorkouts.mapNotNull { engine.buildGuidedSession(it, profile, emptyList()) }
        assertTrue(plans.isNotEmpty())
        for (rx in plans.flatMap { it.exercises }) {
            val joints = requireNotNull(plannableMovementById(rx.exercise.id)).joints
            assertTrue(rx.exercise.id, joints.none { it in profile.health.painfulJoints })
        }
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
