package com.shilapi.xcertplay.network

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CarLink: the messages behind `iw dev <hotspot> info`, checked against the kernel's layout. */
class HotspotDriverTest {
    @Test fun theFamilyIsAskedByName() {
        assertArrayEquals(
            words(32, u16(0x10), u16(1), 1, 0) + byteArrayOf(3, 1, 0, 0) +
                u16(12) + u16(2) + "nl80211\u0000".toByteArray(),
            HotspotDriver.familyRequest(),
        )
    }

    @Test fun theInterfaceIsAskedByIndex() {
        assertArrayEquals(
            words(28, u16(0x1f), u16(1), 2, 0) + byteArrayOf(5, 0, 0, 0) + u16(8) + u16(3) + u32(57),
            HotspotDriver.interfaceRequest(family = 0x1f, interfaceIndex = 57),
        )
    }

    @Test fun theFamilyNumberIsRead() {
        val reply = reply(0x10, 1, attribute(2, "nl80211\u0000".toByteArray()), attribute(1, u16(0x1f)), attribute(3, u32(1)))
        assertEquals(0x1f, HotspotDriver.family(reply))
    }

    @Test fun theHotspotsFrequencyIsRead() {
        // The name (5 bytes) is padded to the next 4-byte boundary before the frequency.
        val reply = reply(0x1f, 7, attribute(3, u32(57)), attribute(4, "wlan2".toByteArray()), attribute(38, u32(5200)))
        assertEquals(5200, HotspotDriver.frequency(reply, family = 0x1f))
    }

    @Test fun anInterfaceWithoutAChannelHasNoFrequency() {
        assertNull(HotspotDriver.frequency(reply(0x1f, 7, attribute(3, u32(57))), family = 0x1f))
    }

    /** The name saved in CarLink was changed, the hotspot's own was not: the iPhone looked for a network that is not there (2026-12-23). */
    @Test fun theNameTheHotspotReallySendsIsRead() {
        val reply = reply(0x1f, 7, attribute(3, u32(57)), attribute(52, "Araç Ağı".toByteArray()), attribute(38, u32(5200)))
        assertEquals("Araç Ağı", HotspotDriver.ssid(reply, family = 0x1f))
        assertEquals(5200, HotspotDriver.frequency(reply, family = 0x1f))
    }

    @Test fun theIphoneIsSentToTheNetworkThatIsThere() {
        val driver = HotspotDriver.Hotspot(5200, "AndroidAP")
        assertEquals("AndroidAP", HotspotDriver.nameToSend(driver, saved = "Renamed", companion = false))
        assertEquals("Car_5G", HotspotDriver.nameToSend(driver.copy(ssid = "Car"), saved = "Car_5G", companion = true))
        assertEquals("Renamed", HotspotDriver.nameToSend(driver.copy(ssid = null), saved = "Renamed", companion = false))
        assertEquals("Renamed", HotspotDriver.nameToSend(null, saved = "Renamed", companion = false))
    }

    @Test fun aHiddenMissingOrUnreadableNameIsNotUsed() {
        assertNull("missing", HotspotDriver.ssid(reply(0x1f, 7, attribute(3, u32(57))), 0x1f))
        assertNull("empty", HotspotDriver.ssid(reply(0x1f, 7, attribute(52, ByteArray(0))), 0x1f))
        assertNull("hidden", HotspotDriver.ssid(reply(0x1f, 7, attribute(52, ByteArray(6))), 0x1f))
        assertNull("not text", HotspotDriver.ssid(reply(0x1f, 7, attribute(52, byteArrayOf(0x41, 0xff.toByte()))), 0x1f))
    }

    @Test fun anErrorAnswerIsNoFrequency() {
        val error = words(36, u16(2), u16(0), 2, 0) + ByteArray(20)
        assertNull(HotspotDriver.frequency(error, family = 0x1f))
        assertNull(HotspotDriver.family(error))
    }

    @Test fun aCutOrDamagedAnswerIsNoFrequency() {
        val reply = reply(0x1f, 7, attribute(3, u32(57)), attribute(38, u32(5200)))
        for (length in 0 until reply.size) assertNull("length $length", HotspotDriver.frequency(reply.copyOf(length), 0x1f))
        // An attribute that claims to be empty must not loop forever.
        assertNull(HotspotDriver.frequency(reply(0x1f, 7, u16(0) + u16(38)), 0x1f))
    }

    private fun reply(type: Int, command: Int, vararg attributes: ByteArray): ByteArray {
        val body = byteArrayOf(command.toByte(), 1, 0, 0) + attributes.fold(ByteArray(0)) { all, one -> all + one }
        return words(16 + body.size, u16(type), u16(0), 1, 0) + body
    }

    private fun attribute(type: Int, value: ByteArray): ByteArray =
        u16(4 + value.size) + u16(type) + value + ByteArray((4 - value.size % 4) % 4)

    private fun words(length: Int, type: ByteArray, flags: ByteArray, sequence: Int, port: Int): ByteArray =
        u32(length) + type + flags + u32(sequence) + u32(port)

    private fun u16(value: Int): ByteArray = ByteBuffer.allocate(2).order(ByteOrder.nativeOrder()).putShort(value.toShort()).array()
    private fun u32(value: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.nativeOrder()).putInt(value).array()
}
