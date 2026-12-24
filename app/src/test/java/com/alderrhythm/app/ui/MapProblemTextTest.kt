package com.alderrhythm.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapProblemTextTest {
    @Test fun everyReasonTheMapReportsHasItsOwnMessage() {
        val source = java.io.File("src/main/assets/map/map.js").readText()
        val reasons = listOf("network", "refused", "webgl", "slow")
        reasons.forEach { assertTrue(it, "'$it'" in source) }
        assertEquals(reasons.size, reasons.map { mapProblemText(it, online = true) }.toSet().size)
        assertTrue("internet" in mapProblemText("slow", online = false))
    }
}
