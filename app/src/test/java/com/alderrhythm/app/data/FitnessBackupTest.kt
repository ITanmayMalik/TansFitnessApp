package com.alderrhythm.app.data

import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.MAX_PRESCRIPTION_LOAD_OPTIONS
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class FitnessBackupTest {
    private val profile = Profile()
    private val plan = AlderPlanEngine().session(profile, 0, CheckIn(), emptyList())!!
    private val exercise = plan.exercises.first()
    private val set = SetLog(0, exercise.exercise, exercise.load, exercise.minimum, 5, 110)
    private val foreignDraft = Workout("abroad", 100, plan, CheckIn(), listOf(set))

    @Test fun archivesForeignDraftPreservesLogsAndIsIdempotent() {
        val finished = foreignDraft.copy(id = "finished", finishedAt = 120)
        val backup = FitnessBackup(1, profile, listOf(foreignDraft, finished), 55)
        val decoded = decodeBackup(encodeBackup(backup))
        assertEquals(backup, decoded)
        val local = FitnessState(profile.copy(health = HealthFlags(cardiovascularConcern = true)),
            draft = foreignDraft.copy(id = "local"), history = listOf(finished.copy(finishedAt = 140)))
        val imported = workoutsToImport(local, decoded).single()
        assertEquals(foreignDraft.id, imported.id)
        assertEquals(listOf(set), imported.sets)
        assertEquals(110L, imported.finishedAt)
        assertTrue(imported.endedEarly)
        assertTrue(workoutsToImport(local.copy(history = local.history + imported), decoded).isEmpty())
        assertTrue(workoutsToImport(local, decoded.copy(workouts = listOf(foreignDraft.copy(sets = emptyList())))).isEmpty())
    }

    private fun route(id: String, startedAt: Long) = GpsSession(
        id, GpsActivityKind.BIKE, "Bike ride", startedAt, 100, 250.0, 11,
        List(50) { GpsPoint(41.0 + it * 0.0001, -87.0, startedAt + it) },
    )

    @Test fun routesAndDailyLogsRoundTripAndImportWithoutOverwriting() {
        val day = DailyWellnessLog("2026-12-19", steps = 4_000, caloriesIntake = 1_800)
        val other = DailyWellnessLog("2026-12-20", steps = 900)
        val backup = FitnessBackup(1, profile, emptyList(), 55, listOf(route("a", 100), route("b", 200)), listOf(day, other))
        val decoded = decodeBackup(encodeBackup(backup))
        assertEquals(backup, decoded)
        val local = FitnessState(
            gpsSessions = listOf(route("a", 100)),
            dailyLogs = mapOf(day.isoDate to day.copy(steps = 5_000, caloriesIntake = 0)),
        )
        assertEquals(listOf(route("b", 200)), gpsSessionsToImport(local, decoded))
        val days = dailyLogsToImport(local, decoded)
        assertEquals(listOf(day.copy(steps = 5_000), other), days)
        val after = local.copy(gpsSessions = decoded.gpsSessions, dailyLogs = days.associateBy { it.isoDate })
        assertTrue(gpsSessionsToImport(after, decoded).isEmpty())
        assertTrue(dailyLogsToImport(after, decoded).isEmpty())
    }

    @Test fun backupsWithoutTrackingDataStillImport() {
        val old = """{"version":1,"profile":null,"workouts":[],"restSeconds":60}"""
        val decoded = decodeBackup(old)
        assertTrue(decoded.gpsSessions.isEmpty() && decoded.dailyLogs.isEmpty())
    }

    @Test fun oversizedExportDropsOldestRouteMapsButKeepsTotals() {
        val backup = FitnessBackup(1, profile, emptyList(), 55, listOf(route("new", 200), route("old", 100)))
        val export = exportWithinLimit(backup, encodeBackup(backup).length - 1)
        assertEquals(1, export.routeMapsOmitted)
        val (newer, older) = decodeBackup(export.contents).gpsSessions
        assertEquals(route("new", 200), newer)
        assertEquals(route("old", 100).copy(points = emptyList()), older)
    }

    @Test fun rejectsInvalidTrackingData() {
        val base = FitnessBackup(1, profile, emptyList(), 55)
        val day = DailyWellnessLog("2026-12-19")
        listOf(
            base.copy(gpsSessions = listOf(route("a", 100), route("a", 200))),
            base.copy(gpsSessions = listOf(route("a", 100).copy(points = listOf(GpsPoint(91.0, 0.0, 1))))),
            base.copy(dailyLogs = listOf(day, day)),
            base.copy(dailyLogs = listOf(day.copy(isoDate = "yesterday"))),
            base.copy(dailyLogs = listOf(day.copy(steps = -1))),
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { decodeBackup(fitnessJson.encodeToString(invalid)) }
        }
    }

    @Test fun rejectsUnsupportedVersionDuplicateIdsAndInvalidSetEffort() {
        val backup = FitnessBackup(1, profile, listOf(foreignDraft), 55)
        val finished = foreignDraft.copy(finishedAt = 120)
        val oversize = exercise.copy(loadOptions = List(MAX_PRESCRIPTION_LOAD_OPTIONS + 1) { exercise.load })
        val oversizePlan = plan.copy(exercises = listOf(oversize) + plan.exercises.drop(1))
        listOf(
            backup.copy(version = 2),
            backup.copy(workouts = listOf(foreignDraft, finished)),
            backup.copy(workouts = listOf(foreignDraft.copy(sets = listOf(set.copy(effort = 11))))),
            backup.copy(workouts = listOf(foreignDraft.copy(plan = oversizePlan))),
            backup.copy(restSeconds = 14),
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { decodeBackup(fitnessJson.encodeToString(invalid)) }
        }
    }

    @Test fun completedBackupExtendsAnArchivedDraftOnlyWhenTheOriginAndLoggedPrefixMatch() {
        val partial = FitnessBackup(1, profile, listOf(foreignDraft), 55)
        val archived = workoutsToImport(FitnessState(), partial).single()
        val logs = plan.exercises.drop(1).mapIndexed { index, next ->
            SetLog(index + 1, next.exercise, next.load, next.minimum, 5, 111L + index)
        }
        // Finish after the last log, however many moves the plan now has.
        val completed = foreignDraft.copy(sets = listOf(set) + logs, finishedAt = maxOf(120L, logs.maxOf { it.loggedAt }))
        val final = decodeBackup(encodeBackup(partial.copy(workouts = listOf(completed))))
        assertEquals(listOf(completed), workoutsToImport(FitnessState(history = listOf(archived)), final))
        val afterFinalSet = completed.copy(finishedAt = completed.sets.last().loggedAt, endedEarly = true)
        assertEquals(listOf(completed), workoutsToImport(FitnessState(history = listOf(afterFinalSet)), final))
        assertTrue(workoutsToImport(FitnessState(history = listOf(completed)), final).isEmpty())
        assertTrue(workoutsToImport(FitnessState(draft = foreignDraft), final).isEmpty())
        assertTrue(workoutsToImport(FitnessState(history = listOf(archived.copy(startedAt = 99))), final).isEmpty())
        val divergent = archived.copy(sets = listOf(set.copy(effort = 6)))
        assertTrue(workoutsToImport(FitnessState(history = listOf(divergent)), final).isEmpty())
    }

    @Test fun skippedSlotsRoundTripRejectOutOfRangeAndKeepLegacyJsonReadable() {
        val withSkip = foreignDraft.copy(id = "skip-test", finishedAt = 120, skippedSlots = setOf(1))
        val encoded = encodeBackup(FitnessBackup(1, profile, listOf(withSkip), 60))
        val decoded = decodeBackup(encoded)
        assertEquals(setOf(1), decoded.workouts.single().skippedSlots)

        val badSkip = withSkip.copy(skippedSlots = setOf(plan.exercises.size))
        assertThrows(IllegalArgumentException::class.java) {
            decodeBackup(fitnessJson.encodeToString(FitnessBackup(1, profile, listOf(badSkip), 60)))
        }

        // Legacy backup JSON without skippedSlots field decodes cleanly with empty set default
        val legacyJson = encoded.replace("\"skippedSlots\":[1],", "").replace(",\"skippedSlots\":[1]", "")
        assertTrue(decodeBackup(legacyJson).workouts.single().skippedSlots.isEmpty())
    }

    @Test fun validatesExpandedDaysAndSessionMinutes() {
        val validShort = profile.copy(daysPerWeek = 14, minutesPerSession = 5)
        assertEquals(14, decodeBackup(encodeBackup(FitnessBackup(1, validShort, emptyList(), 60))).profile?.daysPerWeek)
        val validLong = profile.copy(daysPerWeek = 1, minutesPerSession = 120)
        assertEquals(120, decodeBackup(encodeBackup(FitnessBackup(1, validLong, emptyList(), 60))).profile?.minutesPerSession)

        listOf(
            profile.copy(daysPerWeek = 0),
            profile.copy(daysPerWeek = 15),
            profile.copy(minutesPerSession = 4),
            profile.copy(minutesPerSession = 121),
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) {
                decodeBackup(fitnessJson.encodeToString(FitnessBackup(1, invalid, emptyList(), 60)))
            }
        }
    }
}
