package com.alderrhythm.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CueSchedulerTest {
    private class FakeTimer : CueTimer {
        private var time = 0L
        private val tasks = mutableListOf<Pair<Long, () -> Unit>>()

        override fun now(): Long = time

        override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
            val task = (time + delayMs) to action
            tasks.add(task)
            return { tasks.removeAll { it === task } }
        }

        fun advance(ms: Long) {
            val end = time + ms
            while (true) {
                val task = tasks.filter { it.first <= end }.minByOrNull { it.first } ?: break
                tasks.removeAll { it === task }
                time = task.first
                task.second()
            }
            time = end
        }

        val waiting: Int get() = tasks.size
    }

    private val timer = FakeTimer()
    private val said = mutableListOf<String>()
    private val scheduler = CueScheduler(timer) { said.add(it.text) }

    @Test
    fun announcesEachPartOnceAndEachExerciseOnce() {
        scheduler.exercise(0, "March", CuePhase.WARM_UP)
        scheduler.exercise(0, "March", CuePhase.WARM_UP)
        scheduler.exercise(1, "Arm circles", CuePhase.WARM_UP)
        scheduler.exercise(2, "Squat", CuePhase.MAIN)
        scheduler.exercise(3, "Stretch", CuePhase.COOL_DOWN)
        assertEquals(
            listOf(
                "Warm-up time", "Next up: March", "Next up: Arm circles", "Next up: Squat",
                "Cool-down time", "Next up: Stretch",
            ),
            said,
        )
    }

    @Test
    fun warnsFiveSecondsBeforeRestEnds() {
        scheduler.rest(60_000)
        timer.advance(54_999)
        assertTrue(said.isEmpty())
        timer.advance(1)
        scheduler.rest(60_000)
        timer.advance(10_000)
        assertEquals(listOf("Rest ends in 5 seconds"), said)
    }

    @Test
    fun changedOrSkippedRestMovesTheWarning() {
        scheduler.rest(30_000)
        scheduler.rest(45_000)
        timer.advance(39_999)
        assertTrue(said.isEmpty())
        scheduler.rest(null)
        timer.advance(60_000)
        assertTrue(said.isEmpty())
        assertEquals(0, timer.waiting)
    }

    @Test
    fun saysNothingWhenLessThanFiveSecondsAreLeft() {
        scheduler.rest(4_000)
        timer.advance(10_000)
        assertTrue(said.isEmpty())
    }

    @Test
    fun countsRepsAtTheTempo() {
        scheduler.startReps(3, secondsPerRep = 5.0, leadInSeconds = 3.0)
        timer.advance(2_999)
        assertTrue(said.isEmpty())
        timer.advance(1)
        assertEquals(listOf("Rep 1"), said)
        timer.advance(30_000)
        assertEquals(listOf("Rep 1", "Rep 2", "Rep 3"), said)
        assertEquals(0, timer.waiting)
    }

    @Test
    fun repTargetCanChangeMidSet() {
        scheduler.startReps(5, secondsPerRep = 3.0, leadInSeconds = 0.0)
        timer.advance(3_000)
        scheduler.updateRepTarget(3)
        timer.advance(30_000)
        assertEquals(listOf("Rep 1", "Rep 2", "Rep 3"), said)
    }

    @Test
    fun finishingTheSetStopsTheCount() {
        scheduler.startReps(10, secondsPerRep = 3.0, leadInSeconds = 0.0)
        timer.advance(0)
        scheduler.setDone()
        timer.advance(60_000)
        assertEquals(listOf("Rep 1", "Set done"), said)
    }
}
