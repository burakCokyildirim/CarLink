package com.carlink.core.detect

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PriorityPhoneTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Test fun oneMarkedPhoneSurvivesARestart() {
        PriorityPhone(app).address = "aa:bb:cc:dd:ee:01"
        assertEquals("AA:BB:CC:DD:EE:01", PriorityPhone(app).address)
        PriorityPhone(app).address = null
        assertNull(PriorityPhone(app).address)
    }

    @Test fun forgettingThePhoneClearsItsMark() {
        PriorityPhone(app).address = "AA:BB:CC:DD:EE:01"
        KnownPhones(app).forget("AA:BB:CC:DD:EE:02")
        assertEquals("AA:BB:CC:DD:EE:01", PriorityPhone(app).address)
        KnownPhones(app).forget("aa:bb:cc:dd:ee:01")
        assertNull(PriorityPhone(app).address)
    }
}
