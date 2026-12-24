package com.carlink.core.bridge

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class BridgeCarIconTest {
    @After fun reset() { BridgeCarIcon.taken = false; BridgeCarIcon.listener = null }

    @Test fun theTileStaysCarLinksUnlessABoundLauncherTakesIt() {
        var told = 0
        assertFalse(BridgeCarIcon.tapped())
        BridgeCarIcon.taken = true
        assertFalse("nobody is bound", BridgeCarIcon.tapped())
        BridgeCarIcon.listener = { told++ }
        assertTrue(BridgeCarIcon.tapped())
        BridgeCarIcon.taken = false
        assertFalse(BridgeCarIcon.tapped())
        assertEquals(1, told)
    }
}
