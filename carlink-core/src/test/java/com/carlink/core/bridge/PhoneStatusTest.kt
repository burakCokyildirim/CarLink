package com.carlink.core.bridge

import com.shilapi.xcertplay.iap2.wire.Iap2Frame
import com.shilapi.xcertplay.iap2.wire.Iap2Parameter
import com.shilapi.xcertplay.iap2.wire.Iap2ParameterList
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneStatusTest {
    private fun frame(id: Int, vararg fields: Pair<Int, ByteArray>) =
        Iap2Frame(id, Iap2ParameterList.of(fields.map { (f, bytes) -> Iap2Parameter(f, bytes) }).encode())
    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun batteryAndChargingAreRead() {
        assertEquals(PhoneStatus(battery = 81, charging = true),
            PhoneStatus().with(frame(PhoneStatus.POWER_UPDATE, 5 to b(1), 6 to b(0, 81))))
        assertEquals("full is not charging", false, PhoneStatus().with(frame(PhoneStatus.POWER_UPDATE, 5 to b(2))).charging)
    }

    @Test fun signalAndCarrierAreRead() {
        assertEquals(PhoneStatus(signal = 3, carrier = "Örnek"),
            PhoneStatus().with(frame(PhoneStatus.COMMUNICATIONS_UPDATE, 0 to b(3), 4 to "Örnek\u0000".toByteArray())))
        assertEquals(4, PhoneStatus().with(frame(PhoneStatus.COMMUNICATIONS_UPDATE, 0 to b(5))).signal)
    }

    @Test fun anUpdateKeepsWhatItDoesNotCarry() {
        val before = PhoneStatus(80, true, 2, "Örnek")
        assertEquals(before.copy(battery = 79), before.with(frame(PhoneStatus.POWER_UPDATE, 6 to b(0, 79))))
        assertEquals(before.copy(signal = 0), before.with(frame(PhoneStatus.COMMUNICATIONS_UPDATE, 0 to b(0))))
        assertEquals("a phone without a network has no carrier", before.copy(carrier = null),
            before.with(frame(PhoneStatus.COMMUNICATIONS_UPDATE, 4 to b(0))))
    }

    @Test fun reportsStayWithTheirPhone() {
        val one = com.carlink.core.core.Engine.CARPLAY to "one"
        var told = 0
        PhoneReports.belongTo(one)
        PhoneReports.accept(frame(PhoneStatus.POWER_UPDATE, 6 to b(0, 81))) // no launcher is bound yet
        PhoneReports.listener = { told++ }
        PhoneReports.accept(frame(PhoneStatus.COMMUNICATIONS_UPDATE, 0 to b(3)))
        PhoneReports.accept(frame(0x5001, 6 to b(0, 10)))
        PhoneReports.belongTo(one)
        assertEquals(PhoneStatus(battery = 81, signal = 3), PhoneReports.status)
        assertEquals(1, told)
        PhoneReports.belongTo(com.carlink.core.core.Engine.CARPLAY to "two")
        assertEquals(PhoneStatus(), PhoneReports.status)
        PhoneReports.listener = null
        PhoneReports.belongTo(null)
    }

    @Test fun theIphonesClockIsRead() {
        // 2026-12-24T00:00:00Z is 819,763,200 s after 2001-01-01T00:00:00Z.
        val seconds = java.nio.ByteBuffer.allocate(8).putLong(819_763_200L).array()
        val time = PhoneTime.from(frame(PhoneTime.DEVICE_TIME_UPDATE, 0 to seconds, 1 to b(0, 180), 2 to b(0)), 5_000)
        assertEquals(PhoneTime(java.time.Instant.parse("2026-12-24T00:00:00Z").toEpochMilli(), 5_000), time)
    }

    @Test fun aClockThatCannotBeRightIsNotPassedOn() {
        assertEquals(null, PhoneTime.from(frame(PhoneTime.DEVICE_TIME_UPDATE, 0 to ByteArray(8)), 1)) // 2001
        assertEquals(null, PhoneTime.from(frame(PhoneTime.DEVICE_TIME_UPDATE, 0 to ByteArray(8) { -1 }), 1))
        assertEquals(null, PhoneTime.from(frame(PhoneTime.DEVICE_TIME_UPDATE, 0 to b(1, 2)), 1))
        assertEquals(null, PhoneTime.from(frame(PhoneTime.DEVICE_TIME_UPDATE, 1 to b(0, 180)), 1))
    }

    @Test fun nonsenseChangesNothing() {
        val before = PhoneStatus(80, true, 2, "Örnek")
        assertEquals(before, before.with(frame(PhoneStatus.POWER_UPDATE, 6 to b(255, 255))))
        assertEquals(before, before.with(Iap2Frame(PhoneStatus.POWER_UPDATE, b(9, 9, 9))))
        assertEquals(before, before.with(frame(0x5001, 6 to b(0, 10))))
    }
}
