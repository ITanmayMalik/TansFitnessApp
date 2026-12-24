package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

/** Logs sets exactly as the workout screen does: the one target shown, with no effort score. */
class RealUseTest {
    private val engine = AlderPlanEngine()

    private fun finish(plan: SessionPlan, n: Int, feedback: Int?): Workout {
        val at = n * 1_000_000L
        val sets = plan.exercises.flatMapIndexed { slot, rx ->
            List(rx.sets) { SetLog(slot, rx.exercise, rx.load, rx.target(), 5, at + 10, effortReported = false) }
        }
        return Workout("w$n", at, plan, CheckIn(), sets, at + 20, feedback = feedback)
    }

    private fun work(rx: Prescription) = rx.sets * rx.target() * (1 + (rx.load.grams ?: 0) / 1000.0) * (if (rx.hasSlowEccentric()) 1.2 else 1.0)

    @Test fun finishingEverySetMakesTheSameWorkoutHarderOverTime() {
        for (experience in Experience.entries) {
            val profile = Profile(experience = experience, daysPerWeek = 1,
                equipment = Equipment(dumbbells = listOf(4_000, 5_000, 6_000, 8_000, 10_000).map { WeightStock(it, 2) }, bench = true))
            val history = mutableListOf<Workout>()
            val first = engine.session(profile, 0, CheckIn(), history)!!
            repeat(6) { history += finish(engine.session(profile, 0, CheckIn(), history)!!, it + 1, null) }
            val last = engine.session(profile, 0, CheckIn(), history)!!
            val strength = setOf(Focus.LOWER_BODY, Focus.PUSH, Focus.PULL)
            val same = first.exercises.filter { it.exercise.focus in strength && plannableMovementById(it.exercise.id)?.role == MovementRole.MAIN }
                .mapNotNull { a -> last.exercises.find { it.exercise.id == a.exercise.id }?.let { a to it } }
            assertTrue("$experience", same.isNotEmpty())
            val harder = same.count { (a, b) -> work(b) > work(a) }
            println("FIT progress $experience: $harder of ${same.size} exercises harder after six finished workouts")
            assertTrue("$experience ${same.map { (a, b) -> "${a.exercise.id} ${a.sets}x${a.target()} -> ${b.sets}x${b.target()}" }}", harder * 2 >= same.size)
        }
    }

    @Test fun aLongCardioSetCountsInFull() {
        val exercise = Exercise("walk", "Walk", Focus.CARDIO, "", TargetUnit.SECONDS)
        val rx = Prescription(exercise, Load(), listOf(Load()), 1, 600, 600)
        val plan = SessionPlan(0, "Cardio", 15, listOf(rx))
        val w = Workout("w", 1_000, plan, CheckIn(), listOf(SetLog(0, exercise, Load(), 600, 5, 661_000)), 671_000, beganAt = 61_000)
        assertEquals(11, w.activeMinutes())
        // A long break is still not counted.
        assertEquals(20, w.copy(sets = w.sets.map { it.copy(loggedAt = 9_000_000) }, finishedAt = 9_000_000 + 280_000).activeMinutes())
    }

    @Test fun everyScheduleHoldsEverySessionOnce() {
        val start = LocalDate.of(2026, 12, 21)
        for (count in 1..14) for (mask in 0 until 128) {
            val days = (1..7).filterTo(mutableSetOf()) { mask shr (it - 1) and 1 == 1 }
            val profile = Profile(daysPerWeek = count, trainingDays = days)
            val plans = List(count) { SessionPlan(it, "s$it", 20, emptyList()) }
            val week = WeekSchedule.week(profile, plans, start.plusDays((mask % 7).toLong()))
            assertEquals("$count $days", (0 until count).toList(), week.flatMap { it.sessions }.map { it.dayIndex }.sorted())
            assertTrue("$count $days", week.all { it.sessions.size <= 2 })
            if (days.size in WeekSchedule.minDaysFor(count)..minOf(count, 7))
                assertEquals("$count $days", days, week.filter { !it.isRest }.map { it.date.dayOfWeek.value }.toSet())
        }
    }
}
