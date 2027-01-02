package com.alderrhythm.app.ui

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerFollowingTest {
    @Test fun rotationKeepsWhatThePlayerWasFollowing() {
        val restored = Following.restore(Following("1:2:plank", true, false).save("a"), "a")
        assertEquals("1:2:plank", restored.armedKey)
        assertTrue(restored.armedRested)
        assertFalse(restored.browsing)
    }

    @Test fun processDeathWaitsForStartAgain() {
        val restored = Following.restore(Following("1:2:plank", true, false).save("a"), "b")
        assertNull(restored.armedKey)
        assertFalse(restored.armedRested)
        assertTrue(restored.browsing)
    }

    @Test fun repCountingHoldsWhenAwayOrOnACall() {
        assertTrue(repCountHeld(true, AudioManager.MODE_NORMAL))
        assertTrue(repCountHeld(false, AudioManager.MODE_IN_CALL))
        assertTrue(repCountHeld(false, AudioManager.MODE_RINGTONE))
        assertFalse(repCountHeld(false, AudioManager.MODE_NORMAL))
        assertFalse(repCountHeld(false, null))
    }
}
