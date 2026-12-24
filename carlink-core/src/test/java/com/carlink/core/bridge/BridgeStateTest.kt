package com.carlink.core.bridge

import android.app.Application
import android.os.Bundle
import com.carlink.core.core.Engine
import com.carlink.core.core.LinkNotice
import com.carlink.core.core.LinkNoticeKind
import com.carlink.core.core.LinkProblem
import com.carlink.core.core.LinkStage
import com.carlink.core.core.LinkState
import com.carlink.core.core.PhoneKind
import com.carlink.core.detect.PairedPhone
import com.shilapi.xcertplay.glance.CarPlayGlance
import com.shilapi.xcertplay.iap2.message.LaneGuidanceLane
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class BridgeStateTest {
    private val a = "02:00:00:00:00:0A"
    private val b = "02:00:00:00:00:0B"
    private fun phone(address: String, name: String, near: Boolean = false) = PairedPhone(address, name, PhoneKind.IPHONE, near)
    @Suppress("DEPRECATION") private fun Bundle.list(key: String): List<Bundle> = getParcelableArrayList<Bundle>(key).orEmpty()

    @Test fun withoutASessionTheBundleHasOnlyWhatIsKnown() {
        val bundle = BridgeState(uiScale = 122).toBundle()
        assertEquals(setOf("version", "stage", "phones", "uiScale"), bundle.keySet())
        assertEquals(1, bundle.getInt("version"))
        assertEquals("off", bundle.getString("stage"))
        assertEquals(122, bundle.getInt("uiScale"))
    }

    @Test fun stagesFollowTheSession() {
        fun stage(stage: LinkStage, step: Int = 0) = BridgeState.stageOf(LinkState(stage, step = step))
        assertEquals("off", stage(LinkStage.IDLE))
        assertEquals("searching", stage(LinkStage.WAITING, 1))
        assertEquals("phone_found", stage(LinkStage.CONNECTING, 2))
        assertEquals("connecting", stage(LinkStage.CONNECTING, 3))
        assertEquals("running", stage(LinkStage.CONNECTED, 4))
        assertEquals("failed", stage(LinkStage.FAILED))
    }

    @Test fun reasonsAreShortCodes() {
        fun failed(problem: LinkProblem?) = BridgeState.reasonOf(LinkState(LinkStage.FAILED, problem = problem), paused = false)
        assertEquals("no_phone", failed(LinkProblem.PHONE_DID_NOT_ANSWER))
        assertEquals("wifi_off", failed(LinkProblem.WIFI_OFF))
        assertEquals("bluetooth_off", failed(LinkProblem.BLUETOOTH_OFF))
        assertEquals("auth_failed", failed(LinkProblem.MFI_CHIP_SILENT))
        assertEquals("other", failed(LinkProblem.USB))
        assertEquals("other", failed(null))
        assertEquals("paused_by_user", BridgeState.reasonOf(LinkState.Idle, paused = true))
        assertNull(BridgeState.reasonOf(LinkState.Idle, paused = false))
        assertEquals("no_phone", BridgeState.reasonOf(
            LinkState(LinkStage.WAITING, notice = LinkNotice(LinkNoticeKind.NOT_ANSWERING)), paused = false))
        assertNull(BridgeState.reasonOf(LinkState(LinkStage.CONNECTED), paused = true))
    }

    @Test fun onlyTheSessionsPhoneCarriesItsReport() {
        val link = LinkState(LinkStage.CONNECTED, Engine.CARPLAY, phoneName = "One", phoneAddress = a)
        val phones = BridgeState.phonesOf(listOf(phone(a, "One", near = true), phone(b, "Two", near = true)), link,
            PhoneStatus(81, true, 3, "Net")) { if (it == b) 40 else error("the session's phone reported its own") }
        assertEquals(PhoneStatus(81, true, 3, "Net"), phones[0].status)
        assertTrue(phones[0].connected)
        assertEquals(PhoneStatus(battery = 40), phones[1].status)
        assertFalse(phones[1].connected)
        assertTrue(phones[1].near)
    }

    @Test fun noAddressLeavesCarLink() {
        val same = com.carlink.core.detect.PhonesRepository.distinguishSameNames(listOf(phone(a, "iPhone"), phone(b, "iPhone"), phone("02:00:00:00:00:0C", "02:00:00:00:00:0C")))
        val phones = BridgeState.phonesOf(same, LinkState.Idle, PhoneStatus()) { null }
        assertEquals(listOf("iPhone", "iPhone", ""), phones.map { it.name })
        assertTrue(phones.all { Regex("[0-9a-f]{16}").matches(it.key) })
        assertEquals(3, phones.map { it.key }.toSet().size)
        assertEquals("the key does not depend on the address's case", BridgeState.keyOf(a), BridgeState.keyOf(a.lowercase()))
        assertFalse(BridgeState(phones = phones).toBundle().list("phones").any { p -> p.keySet().any { p.get(it).toString().contains("00:0") } })
    }

    @Test fun unknownPhoneFieldsAreLeftOut() {
        val bundle = BridgeState(phones = listOf(BridgePhone("k", "One", connected = false, near = false))).toBundle().list("phones").single()
        assertEquals(setOf("key", "name", "connected", "near"), bundle.keySet())
    }

    @Test fun thePhonesClockComesWithTheMomentItWasRead() {
        val bundle = BridgeState(phoneTime = PhoneTime(1_782_000_000_000, 5_000)).toBundle()
        assertEquals(1_782_000_000_000, bundle.getLong("phoneTimeMillis"))
        assertEquals(5_000L, bundle.getLong("phoneTimeAtElapsed"))
    }

    @Test fun aRouteAndItsLanesBecomeBundles() {
        val route = CarPlayGlance.Snapshot(connected = true, maneuverType = 2, drivingSide = 1, distanceMeters = 350, road = "Road",
            arrivalEpochSeconds = 1_800_000_000, remainingMeters = 12_000)
        val bundle = BridgeState(route = route, lanes = listOf(LaneGuidanceLane(0, 2, -45, null), LaneGuidanceLane(1, 1, 0, 90)))
            .toBundle().getBundle("route")!!
        assertEquals(2, bundle.getInt("maneuver"))
        assertEquals(1, bundle.getInt("drivingSide"))
        assertEquals(350, bundle.getInt("meters"))
        assertEquals("Road", bundle.getString("road"))
        assertEquals(1_800_000_000L, bundle.getLong("arrivalEpochSeconds"))
        assertEquals(12_000L, bundle.getLong("remainingMeters"))
        assertFalse(bundle.containsKey("remainingSeconds"))
        val lanes = bundle.list("lanes")
        assertEquals(-45, lanes[0].getInt("angle"))
        assertFalse(lanes[0].containsKey("highlight"))
        assertEquals(90, lanes[1].getInt("highlight"))
    }
}
