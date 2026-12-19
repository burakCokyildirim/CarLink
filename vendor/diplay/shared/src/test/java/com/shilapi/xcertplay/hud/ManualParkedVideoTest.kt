package com.shilapi.xcertplay.hud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualParkedVideoTest {
    @Test fun noFreshSpeedKeepsTheDriversWord() = assertTrue(ManualParkedVideo.decide(null))

    @Test fun standingStillOrJitterIsParked() {
        assertTrue(ManualParkedVideo.decide(0f))
        assertTrue(ManualParkedVideo.decide(ManualParkedVideo.MOVING_METERS_PER_SECOND - 0.1f))
    }

    @Test fun movingIsNotParked() {
        assertFalse(ManualParkedVideo.decide(ManualParkedVideo.MOVING_METERS_PER_SECOND))
        assertFalse(ManualParkedVideo.decide(20f))
    }
}
