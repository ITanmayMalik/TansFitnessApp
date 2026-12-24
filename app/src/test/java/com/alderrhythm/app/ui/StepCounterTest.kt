package com.alderrhythm.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class StepCounterTest {
    @Test fun onlyNewStepsAreAdded() {
        assertEquals("steps from before the app was installed", 0, newSteps(null, 52_000f))
        assertEquals(120, newSteps(52_000f, 52_120f))
        assertEquals("nothing new", 0, newSteps(52_120f, 52_120f))
        assertEquals("after a restart", 45, newSteps(52_120f, 45f))
    }
}
