package com.carlink.app.ui.home

import com.carlink.core.core.PhoneKind
import com.carlink.core.detect.PairedPhone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultPhoneTest {
    private val mine = PairedPhone("AA:01", "Mine", PhoneKind.IPHONE, connected = false)
    private val hers = PairedPhone("AA:02", "Hers", PhoneKind.IPHONE, connected = false)
    private val buds = PairedPhone("AA:03", "Buds", PhoneKind.UNKNOWN, connected = true)

    @Test fun theSessionsPhoneComesFirst() =
        assertEquals(hers, defaultPhone(listOf(mine.copy(connected = true), hers), session = "aa:02", priority = "AA:01", last = "AA:01"))

    @Test fun thePriorityPhoneIsOfferedOverTheLastUsed() =
        assertEquals(mine, defaultPhone(listOf(hers, mine), session = null, priority = "aa:01", last = "AA:02"))

    @Test fun theOnlyPhoneThatIsHereIsOfferedOverThePriority() {
        val here = hers.copy(connected = true)
        assertEquals(here, defaultPhone(listOf(mine, here), session = null, priority = "AA:01", last = "AA:01"))
    }

    @Test fun withoutAMarkTheLastUsedThenTheFirst() {
        assertEquals(hers, defaultPhone(listOf(mine, hers), null, null, "AA:02"))
        assertEquals(mine, defaultPhone(listOf(buds, mine, hers), null, null, null))
        assertNull(defaultPhone(listOf(buds), null, null, null))
    }
}
