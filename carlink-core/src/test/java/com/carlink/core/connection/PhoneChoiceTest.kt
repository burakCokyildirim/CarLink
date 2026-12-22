package com.carlink.core.connection

import com.carlink.core.connection.PhoneChoice.Decision
import com.carlink.core.core.PhoneKind
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneChoiceTest {
    private val iphone = PhoneOption("AA:00", "iPhone", PhoneKind.IPHONE, present = false)
    private val pixel = PhoneOption("BB:00", "Pixel", PhoneKind.ANDROID, present = false)

    @Test fun bothKindsInReachAsks() {
        val both = listOf(iphone.copy(present = true), pixel.copy(present = true))
        assertEquals(Decision.Ask(both), PhoneChoice.decide(both, lastPhone = "BB:00"))
    }

    @Test fun theOnePhoneInReachStartsEvenIfNotTheLast() {
        val opts = listOf(iphone.copy(present = true), pixel)
        assertEquals(Decision.Start(opts[0]), PhoneChoice.decide(opts, lastPhone = "BB:00"))
    }

    @Test fun nobodyInReachFallsBackToTheLastPhone() {
        assertEquals(Decision.Start(pixel), PhoneChoice.decide(listOf(iphone, pixel), "bb:00"))
        assertEquals(Decision.Nothing, PhoneChoice.decide(listOf(iphone, pixel), null))
    }

    @Test fun onlyTheConflictingPhonesAreListed() {
        val watchingIphone = iphone.copy(present = true)
        val presentPixel = pixel.copy(present = true)
        val absent = PhoneOption("CC:00", "Old Pixel", PhoneKind.ANDROID, present = false)
        assertEquals(Decision.Ask(listOf(watchingIphone, presentPixel)),
            PhoneChoice.decide(listOf(watchingIphone, absent, presentPixel), "CC:00"))
        // Two Android phones in reach are one engine: no question, the last (or first) one starts.
        val pixel2 = pixel.copy(address = "CC:00", present = true)
        assertEquals(Decision.Start(pixel2), PhoneChoice.decide(listOf(presentPixel, pixel2), "CC:00"))
    }

    @Test fun unknownPhonesAreIgnored() {
        val unknown = PhoneOption("DD:00", "Watch", PhoneKind.UNKNOWN, present = true)
        assertEquals(Decision.Start(pixel), PhoneChoice.decide(listOf(unknown, pixel), "BB:00"))
    }

    // --- The priority phone ---

    private val hers = PhoneOption("CC:00", "Second iPhone", PhoneKind.IPHONE, present = false)

    @Test fun thePriorityPhoneWinsWhenBothAreInReach() {
        val both = listOf(hers.copy(present = true), iphone.copy(present = true))
        assertEquals(Decision.Start(both[1]), PhoneChoice.decide(both, lastPhone = "CC:00", priority = "aa:00"))
        // Also over a phone of the other kind: the driver already answered that question.
        val mixed = listOf(pixel.copy(present = true), iphone.copy(present = true))
        assertEquals(Decision.Start(mixed[1]), PhoneChoice.decide(mixed, lastPhone = "BB:00", priority = "AA:00"))
    }

    @Test fun theOnlyPhoneInReachStartsWhateverThePriority() {
        val opts = listOf(iphone, hers.copy(present = true))
        assertEquals(Decision.Start(opts[1]), PhoneChoice.decide(opts, lastPhone = "AA:00", priority = "AA:00"))
    }

    @Test fun nobodyInReachTriesThePriorityPhoneFirst() {
        assertEquals(Decision.Start(iphone), PhoneChoice.decide(listOf(hers, iphone), lastPhone = "CC:00", priority = "AA:00"))
        // A priority phone that is no candidate (forgotten, unpaired) changes nothing.
        assertEquals(Decision.Start(hers), PhoneChoice.decide(listOf(hers, iphone), lastPhone = "CC:00", priority = "FF:00"))
    }

    @Test fun theSecondTryIsTheNextLikelyPhone() {
        val opts = listOf(iphone, pixel, hers)
        assertEquals(hers, PhoneChoice.second(opts, first = iphone, lastPhone = "CC:00"))
        val present = listOf(iphone, pixel.copy(present = true), hers)
        assertEquals(present[1], PhoneChoice.second(present, first = iphone, lastPhone = "CC:00"))
        assertEquals(hers, PhoneChoice.second(listOf(iphone, hers), first = iphone, lastPhone = null))
        assertEquals(null, PhoneChoice.second(listOf(iphone), first = iphone, lastPhone = null))
    }
}
