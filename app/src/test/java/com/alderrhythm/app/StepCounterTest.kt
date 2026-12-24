package com.alderrhythm.app

import android.Manifest
import android.app.Application
import android.app.job.JobScheduler
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import com.alderrhythm.app.ui.appPermissions
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StepCounterTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val zone = ZoneId.systemDefault()
    private val monday = LocalDate.of(2026, 12, 21)
    private val saved = mutableMapOf<LocalDate, Int>()
    private val counter = StepCounter(app, CoroutineScope(Dispatchers.Unconfined)) { day, steps ->
        saved[day] = (saved[day] ?: 0) + steps
    }

    private fun at(day: LocalDate, hour: Int): Long =
        LocalDateTime.of(day, java.time.LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli()

    @Test fun onlyNewStepsAreAdded() {
        assertEquals("steps from before the app was installed", 0, newSteps(null, 52_000f))
        assertEquals(120, newSteps(52_000f, 52_120f))
        assertEquals("nothing new", 0, newSteps(52_120f, 52_120f))
        assertEquals("after a restart", 45, newSteps(52_120f, 45f))
    }

    @Test fun stepsAcrossMidnightAreSharedAndNoneAreLost() {
        val tuesday = monday.plusDays(1)
        assertEquals(mapOf(monday to 900), stepsByDay(900, at(monday, 9), at(monday, 20), zone))
        assertEquals(mapOf(monday to 300, tuesday to 600), stepsByDay(900, at(monday, 20), at(tuesday, 8), zone))
        assertEquals("no earlier reading", mapOf(monday to 50), stepsByDay(50, null, at(monday, 9), zone))
        assertEquals("the clock was set back", mapOf(monday to 50), stepsByDay(50, at(tuesday, 9), at(monday, 9), zone))
        val long = stepsByDay(10_001, at(monday.minusDays(40), 9), at(monday, 9), zone)
        assertEquals(10_001, long.values.sum())
        assertTrue(long.keys.all { it >= monday.minusDays(7) && it <= monday })
        assertTrue(stepsByDay(0, at(monday, 9), at(monday, 10), zone).isEmpty())
    }

    @Test fun readingsAreRememberedAndNeverCountedTwice() = runBlocking {
        counter.record(5_000f, at(monday, 9))
        assertTrue("the first reading is only the start", saved.isEmpty())
        counter.record(5_400f, at(monday, 10))
        counter.record(5_400f, at(monday, 11))
        val afterAppRestart = StepCounter(app, CoroutineScope(Dispatchers.Unconfined)) { day, steps ->
            saved[day] = (saved[day] ?: 0) + steps
        }
        afterAppRestart.record(5_650f, at(monday, 12))
        assertEquals(mapOf(monday to 650), saved)
        afterAppRestart.record(5_648f, at(monday, 12))
        assertEquals("a late, older reading is not a restart", mapOf(monday to 650), saved)
        afterAppRestart.record(40f, at(monday, 13))
        assertEquals("a real restart", mapOf(monday to 690), saved)
    }

    @Test fun startsOnlyWhenAllowedAndSchedulesTheBackgroundReading() {
        val sensors = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        shadowOf(sensors).addSensor(ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER))
        val jobs = app.getSystemService(JobScheduler::class.java)

        counter.start()
        assertFalse(counter.isAllowed())
        assertFalse(counter.listening)

        shadowOf(app).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        repeat(2) { counter.start() }
        assertTrue(counter.listening)
        val job = jobs.allPendingJobs.single()
        assertTrue(job.isPeriodic && job.isPersisted)
    }

    @Test fun everyPermissionIsAskedForTogether() {
        assertEquals(
            listOf(
                Manifest.permission.ACTIVITY_RECOGNITION,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS,
            ),
            appPermissions(35),
        )
        assertFalse(Manifest.permission.POST_NOTIFICATIONS in appPermissions(31))
        assertFalse(Manifest.permission.ACTIVITY_RECOGNITION in appPermissions(28))
    }
}
