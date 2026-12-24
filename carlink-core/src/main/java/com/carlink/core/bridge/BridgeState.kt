package com.carlink.core.bridge

import android.os.Bundle
import com.carlink.core.core.LinkNoticeKind
import com.carlink.core.core.LinkProblem
import com.carlink.core.core.LinkStage
import com.carlink.core.core.LinkState
import com.carlink.core.detect.KnownPhones
import com.carlink.core.detect.PairedPhone
import com.carlink.core.detect.PhonesRepository
import com.shilapi.xcertplay.glance.CarPlayGlance
import com.shilapi.xcertplay.iap2.message.LaneGuidanceLane

/** A phone as the launcher sees it; [key] stands for its Bluetooth address, which never leaves CarLink. */
internal data class BridgePhone(
    val key: String,
    val name: String,
    val connected: Boolean,
    val near: Boolean,
    val status: PhoneStatus = PhoneStatus(),
)

/** The bridge's whole state, version [VERSION]. A null field is left out of the Bundle. */
internal data class BridgeState(
    val stage: String = "off",
    val reason: String? = null,
    val retryAtElapsed: Long? = null,
    val phones: List<BridgePhone> = emptyList(),
    val route: CarPlayGlance.Snapshot? = null,
    val lanes: List<LaneGuidanceLane> = emptyList(),
    val uiScale: Int = 100,
    val sidePanel: String? = null,
    val carIconAt: Long? = null,
    val phoneTime: PhoneTime? = null,
) {
    fun toBundle(): Bundle = Bundle().apply {
        putInt("version", VERSION)
        putString("stage", stage)
        reason?.let { putString("reason", it) }
        retryAtElapsed?.let { putLong("retryAtElapsed", it) }
        putParcelableArrayList("phones", ArrayList(phones.map { it.toBundle() }))
        route?.let { putBundle("route", it.toBundle(lanes)) }
        putInt("uiScale", uiScale)
        sidePanel?.let { putString("sidePanel", it) }
        carIconAt?.let { putLong("carIconAt", it) }
        phoneTime?.let {
            putLong("phoneTimeMillis", it.millis)
            putLong("phoneTimeAtElapsed", it.atElapsed)
        }
    }

    companion object {
        const val VERSION = 1

        fun stageOf(link: LinkState): String = when (link.stage) {
            LinkStage.IDLE -> "off"
            LinkStage.WAITING -> "searching"
            // Step 2 is the handshake: the phone answered. Later steps are its Wi-Fi and the picture.
            LinkStage.CONNECTING -> if (link.step <= 2) "phone_found" else "connecting"
            LinkStage.CONNECTED -> "running"
            LinkStage.FAILED -> "failed"
        }

        /** Why nothing runs or the search takes long; [paused]: the driver disconnected and automatic starts wait. */
        fun reasonOf(link: LinkState, paused: Boolean): String? = when (link.stage) {
            LinkStage.IDLE -> if (paused) "paused_by_user" else null
            LinkStage.CONNECTED -> null
            LinkStage.FAILED -> reasonOf(link.problem)
            LinkStage.WAITING, LinkStage.CONNECTING -> when {
                link.notice?.kind == LinkNoticeKind.NOT_ANSWERING -> "no_phone"
                link.notice?.reason != null -> reasonOf(link.notice.reason)
                else -> null
            }
        }

        private fun reasonOf(problem: LinkProblem?): String = when (problem) {
            LinkProblem.PHONE_DID_NOT_ANSWER, LinkProblem.NO_IPHONE_SELECTED -> "no_phone"
            LinkProblem.WIFI_OFF -> "wifi_off"
            LinkProblem.BLUETOOTH_OFF -> "bluetooth_off"
            LinkProblem.CARPLAY_AUTH_FAILED, LinkProblem.CARPLAY_AUTH_MISSING, LinkProblem.MFI_CHIP_SILENT -> "auth_failed"
            LinkProblem.LINK_TOO_WEAK -> "lost"
            else -> "other"
        }

        /** The first 8 bytes of the address's SHA-256, lower-case hex. */
        fun keyOf(address: String): String =
            BridgeCaller.sha256(KnownPhones.normalize(address).toByteArray()).take(16).lowercase()

        /** [status] is the session phone's own report; [battery] asks Android for the other phones in reach. */
        fun phonesOf(phones: List<PairedPhone>, link: LinkState, status: PhoneStatus, battery: (address: String) -> Int?): List<BridgePhone> =
            phones.map { phone ->
                val session = link.isActive && PhonesRepository.isCertainlySessionPhone(phone, phones, link)
                val reported = if (session) status else PhoneStatus()
                BridgePhone(
                    key = keyOf(phone.address),
                    // The list adds an address ending to phones that share a name, and shows a nameless phone by its address.
                    name = PhonesRepository.baseName(phone).takeUnless { it.equals(phone.address, ignoreCase = true) }.orEmpty(),
                    connected = session && link.stage == LinkStage.CONNECTED,
                    near = phone.connected || (session && link.stage == LinkStage.CONNECTED),
                    status = if (reported.battery == null && phone.connected) reported.copy(battery = battery(phone.address)) else reported,
                )
            }

        private fun BridgePhone.toBundle() = Bundle().apply {
            putString("key", key)
            putString("name", name)
            status.battery?.let { putInt("battery", it) }
            status.charging?.let { putBoolean("charging", it) }
            status.signal?.let { putInt("signal", it) }
            status.carrier?.let { putString("carrier", it) }
            putBoolean("connected", connected)
            putBoolean("near", near)
        }

        private fun CarPlayGlance.Snapshot.toBundle(lanes: List<LaneGuidanceLane>) = Bundle().apply {
            maneuverType?.let { putInt("maneuver", it) }
            putInt("drivingSide", drivingSide)
            putInt("meters", distanceMeters)
            putString("road", road)
            arrivalEpochSeconds?.let { putLong("arrivalEpochSeconds", it) }
            remainingMeters?.let { putLong("remainingMeters", it) }
            remainingSeconds?.let { putLong("remainingSeconds", it) }
            putParcelableArrayList("lanes", ArrayList(lanes.map { lane ->
                Bundle().apply {
                    putInt("status", lane.status)
                    putInt("angle", lane.angle)
                    lane.highlightAngle?.let { putInt("highlight", it) }
                }
            }))
        }
    }
}
