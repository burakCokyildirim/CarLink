package com.carlink.core.bridge

import android.app.Application
import android.os.Handler
import android.os.Looper
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class BridgePublisherTest {
    private var state = 0
    private var recheck: Long? = null
    private val sent = mutableListOf<Int>()
    private val publisher = BridgePublisher(Handler(Looper.getMainLooper()), { state }, { recheck }, { sent += it })
    private fun pass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    @Test fun aBurstSendsAtMostFourASecondAndEndsWithTheLastValue() {
        repeat(100) { state++; publisher.changed(); pass(10) }
        pass(1_000)
        assertTrue("sent ${sent.size}", sent.size in 4..5)
        assertEquals(100, sent.last())
    }

    @Test fun theFirstChangeGoesOutAtOnce() {
        pass(1_000)
        state = 7
        publisher.changed()
        pass(0)
        assertEquals(listOf(7), sent)
    }

    @Test fun anUnchangedStateIsNotSentAgain() {
        publisher.changed(); pass(300)
        publisher.changed(); pass(300)
        assertEquals(listOf(0), sent)
    }

    @Test fun aStateThatRunsOutIsReadAgain() {
        recheck = 1_000
        publisher.changed(); pass(0)
        state = 1
        pass(1_000)
        assertEquals(listOf(0, 1), sent)
        publisher.stop()
        publisher.changed()
        state = 2
        pass(5_000)
        assertEquals(listOf(0, 1), sent)
    }
}
