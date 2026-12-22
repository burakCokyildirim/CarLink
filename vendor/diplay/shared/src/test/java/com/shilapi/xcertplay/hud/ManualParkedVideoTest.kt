package com.shilapi.xcertplay.hud

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualParkedVideoTest {
    @After fun reset() { ManualParkedVideo.enabled = false }

    /** Only the driver's switch decides, and at once: the gate reads it every second. */
    @Test fun theSwitchAloneDecides() {
        assertFalse(ManualParkedVideo.allowed())
        ManualParkedVideo.enabled = true
        assertTrue(ManualParkedVideo.allowed())
        ManualParkedVideo.enabled = false
        assertFalse(ManualParkedVideo.allowed())
    }
}
