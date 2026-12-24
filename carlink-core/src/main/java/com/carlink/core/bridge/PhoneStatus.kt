package com.carlink.core.bridge

import com.shilapi.xcertplay.iap2.wire.Iap2Frame
import com.shilapi.xcertplay.iap2.wire.Iap2Parameter

/**
 * What the iPhone reports about itself over iAP2 while CarPlay runs: PowerUpdate (0xAE01) and
 * CommunicationsUpdate (0x4158), which DiPlay subscribes to and leaves unread. Null = not reported.
 */
internal data class PhoneStatus(
    val battery: Int? = null,
    val charging: Boolean? = null,
    val signal: Int? = null,
    val carrier: String? = null,
) {
    /** This status with what [frame] reports; an update carries only what changed. Broken frames change nothing. */
    fun with(frame: Iap2Frame): PhoneStatus = runCatching {
        val body = frame.body()
        when (frame.messageId) {
            POWER_UPDATE -> copy(
                battery = body.first(BATTERY_LEVEL)?.number()?.takeIf { it in 0..100 } ?: battery,
                charging = body.first(CHARGING_STATE)?.number()?.let { it == CHARGING } ?: charging,
            )
            COMMUNICATIONS_UPDATE -> copy(
                signal = body.first(SIGNAL_STRENGTH)?.number()?.coerceAtMost(MAX_SIGNAL) ?: signal,
                carrier = body.first(CARRIER_NAME)?.let { it.text().ifEmpty { null } } ?: carrier.takeIf { !body.has(CARRIER_NAME) },
            )
            else -> this
        }
    }.getOrDefault(this)

    companion object {
        const val POWER_UPDATE = 0xae01
        const val COMMUNICATIONS_UPDATE = 0x4158
        private const val CHARGING_STATE = 5
        private const val BATTERY_LEVEL = 6
        private const val SIGNAL_STRENGTH = 0
        private const val CARRIER_NAME = 4
        /** BatteryChargingState: 0 off, 1 charging, 2 full. */
        private const val CHARGING = 1
        /** The bridge's scale ends at four bars. */
        private const val MAX_SIGNAL = 4

        private fun Iap2Parameter.number(): Int? = payload.takeIf { it.size in 1..2 }?.fold(0) { sum, b -> (sum shl 8) or (b.toInt() and 0xff) }
        private fun Iap2Parameter.text(): String = payload.toString(Charsets.UTF_8).trimEnd('\u0000').trim()
    }
}
