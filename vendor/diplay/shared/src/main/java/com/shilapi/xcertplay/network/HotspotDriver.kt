package com.shilapi.xcertplay.network

import android.os.Build
import android.system.Os
import android.system.OsConstants
import android.system.StructTimeval
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * CarLink: the running hotspot's channel and name, asked from the Wi-Fi driver over nl80211 as `iw dev <hotspot> info`
 * does. Android tells no app its hotspot's channel, so the iPhone was told "auto" and had to search every channel before
 * joining. Android also picks a new channel at each start (36 and 40 seen on the Tbox Ambient), so it is no setting.
 * It hides the name too: once the name saved in CarLink was changed, the iPhone left for a network that did not exist.
 *
 * Android lets an app open the socket for this only where SELinux is permissive, as on that box. Anywhere else the
 * answer is null: the channel stays "auto" and the saved name is used.
 */
internal object HotspotDriver {
    /** Each null when the driver does not say. */
    data class Hotspot(val frequencyMHz: Int?, val ssid: String?)

    /** Null when the driver may not be asked. Blocks for up to [ANSWER_MILLIS] per question. */
    fun read(interfaceIndex: Int): Hotspot? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val socket = Os.socket(AF_NETLINK, OsConstants.SOCK_RAW, NETLINK_GENERIC)
            try {
                Os.setsockoptTimeval(socket, OsConstants.SOL_SOCKET, OsConstants.SO_RCVTIMEO, StructTimeval.fromMillis(ANSWER_MILLIS))
                family(ask(socket, familyRequest()))?.let {
                    val answer = ask(socket, interfaceRequest(it, interfaceIndex))
                    Hotspot(frequency(answer, it), ssid(answer, it))
                }
            } finally {
                Os.close(socket)
            }
        }.getOrNull()
    }

    /**
     * The network the iPhone is sent to: the one really there, whatever name was saved. Not beside a 5 GHz companion:
     * the interface asked may be the car's 2.4 GHz network, and the saved name was checked against it already.
     */
    fun nameToSend(driver: Hotspot?, saved: String, companion: Boolean): String = driver?.ssid?.takeUnless { companion } ?: saved

    private fun ask(socket: FileDescriptor, request: ByteArray): ByteArray {
        Os.write(socket, request, 0, request.size)
        val buffer = ByteArray(ANSWER_BYTES)
        return buffer.copyOf(Os.read(socket, buffer, 0, buffer.size))
    }

    internal fun familyRequest(): ByteArray =
        request(GENL_ID_CTRL, sequence = 1, CTRL_CMD_GETFAMILY, version = 1, CTRL_ATTR_FAMILY_NAME, "nl80211\u0000".toByteArray())

    internal fun interfaceRequest(family: Int, interfaceIndex: Int): ByteArray =
        request(family, sequence = 2, NL80211_CMD_GET_INTERFACE, version = 0, NL80211_ATTR_IFINDEX,
            ByteBuffer.allocate(Int.SIZE_BYTES).order(ByteOrder.nativeOrder()).putInt(interfaceIndex).array())

    internal fun family(answer: ByteArray): Int? =
        attribute(answer, GENL_ID_CTRL, CTRL_ATTR_FAMILY_ID)?.takeIf { it.remaining() >= Short.SIZE_BYTES }?.unsignedShort()

    /** Null also for a hidden name (sent empty or as zeros) and for one that is not UTF-8. */
    internal fun ssid(answer: ByteArray, family: Int): String? = attribute(answer, family, NL80211_ATTR_SSID)?.let { bytes ->
        runCatching { Charsets.UTF_8.newDecoder().decode(bytes).toString() }.getOrNull()
    }?.takeIf { it.isNotBlank() && '\u0000' !in it }

    internal fun frequency(answer: ByteArray, family: Int): Int? =
        attribute(answer, family, NL80211_ATTR_WIPHY_FREQ)?.takeIf { it.remaining() >= Int.SIZE_BYTES }?.int?.takeIf { it > 0 }

    /** One generic netlink message: nlmsghdr, genlmsghdr and a single attribute, all in the CPU's byte order. */
    private fun request(type: Int, sequence: Int, command: Int, version: Int, attribute: Int, value: ByteArray): ByteArray {
        val size = HEADER_BYTES + ATTRIBUTE_HEADER_BYTES + aligned(value.size)
        return ByteBuffer.allocate(size).order(ByteOrder.nativeOrder())
            .putInt(size).putShort(type.toShort()).putShort(NLM_F_REQUEST.toShort()).putInt(sequence).putInt(0)
            .put(command.toByte()).put(version.toByte()).putShort(0)
            .putShort((ATTRIBUTE_HEADER_BYTES + value.size).toShort()).putShort(attribute.toShort()).put(value)
            .array()
    }

    /** The first attribute [wanted] of a message of [type], or null when it is missing or the message is cut or damaged. */
    private fun attribute(message: ByteArray, type: Int, wanted: Int): ByteBuffer? {
        if (message.size < HEADER_BYTES) return null
        val buffer = ByteBuffer.wrap(message).order(ByteOrder.nativeOrder())
        val length = buffer.int
        if (length !in HEADER_BYTES..message.size || buffer.unsignedShort() != type) return null
        var offset = HEADER_BYTES
        while (offset + ATTRIBUTE_HEADER_BYTES <= length) {
            buffer.position(offset)
            val size = buffer.unsignedShort()
            val name = buffer.unsignedShort() and ATTRIBUTE_TYPE_MASK
            if (size < ATTRIBUTE_HEADER_BYTES || offset + size > length) return null
            if (name == wanted) {
                buffer.limit(offset + size)
                return buffer
            }
            offset += aligned(size)
        }
        return null
    }

    private fun aligned(size: Int): Int = (size + 3) and 3.inv()

    private fun ByteBuffer.unsignedShort(): Int = short.toInt() and 0xffff

    private const val AF_NETLINK = 16
    private const val NETLINK_GENERIC = 16
    private const val NLM_F_REQUEST = 1
    private const val HEADER_BYTES = 16 + 4
    private const val ATTRIBUTE_HEADER_BYTES = 4
    private const val ATTRIBUTE_TYPE_MASK = 0x3fff
    private const val GENL_ID_CTRL = 0x10
    private const val CTRL_CMD_GETFAMILY = 3
    private const val CTRL_ATTR_FAMILY_ID = 1
    private const val CTRL_ATTR_FAMILY_NAME = 2
    private const val NL80211_CMD_GET_INTERFACE = 5
    private const val NL80211_ATTR_IFINDEX = 3
    private const val NL80211_ATTR_WIPHY_FREQ = 38
    private const val NL80211_ATTR_SSID = 52
    private const val ANSWER_MILLIS = 300L
    private const val ANSWER_BYTES = 16 * 1024
}
