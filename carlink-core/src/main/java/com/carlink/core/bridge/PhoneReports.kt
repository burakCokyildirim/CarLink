package com.carlink.core.bridge

import android.os.SystemClock
import com.carlink.core.connection.SessionManager
import com.carlink.core.connection.toLinkState
import com.carlink.core.core.Engine
import com.shilapi.xcertplay.glance.CarPlayGlance
import com.shilapi.xcertplay.iap2.message.LaneGuidanceLane
import com.shilapi.xcertplay.iap2.wire.Iap2Frame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * What the running CarPlay session's iPhone last said about itself, kept from the session's start: the
 * iPhone repeats only what changes, and the launcher may bind (or restart) long after that.
 */
internal object PhoneReports {
    @Volatile var status = PhoneStatus()
        private set
    @Volatile var lanes = emptyList<LaneGuidanceLane>()
        private set

    /** The iPhone's clock; kept across sessions, because it stays right whichever phone told it. */
    @Volatile var time: PhoneTime? = null
        private set

    /** Told when a report or the route changed, on the iAP2 thread. */
    @Volatile var listener: (() -> Unit)? = null

    /** The session's engine and phone these reports belong to; null without a session. */
    private var phone: Pair<Engine?, String?>? = null

    /** Called once, when the session layer is created. */
    fun follow(sessions: SessionManager) {
        CarPlayGlance.laneListener = { lanes = it }
        CarPlayGlance.hostFrames = ::accept
        CoroutineScope(Dispatchers.Main.immediate).launch {
            sessions.state.collect { belongTo(if (it.isActive) it.engine to it.toLinkState().phoneAddress else null) }
        }
    }

    @Synchronized
    fun accept(frame: Iap2Frame) {
        when (frame.messageId) {
            PhoneStatus.POWER_UPDATE, PhoneStatus.COMMUNICATIONS_UPDATE -> status = status.with(frame)
            PhoneTime.DEVICE_TIME_UPDATE -> time = PhoneTime.from(frame, SystemClock.elapsedRealtime()) ?: return
            in ROUTE_GUIDANCE_FRAMES -> Unit
            else -> return
        }
        listener?.invoke()
    }

    /** Another phone, or none: what the last one reported goes with it. */
    @Synchronized
    fun belongTo(next: Pair<Engine?, String?>?) {
        if (next == phone) return
        phone = next
        status = PhoneStatus()
        lanes = emptyList()
    }

    /** RouteGuidanceUpdate, RouteGuidanceManeuverUpdate and LaneGuidanceInfoUpdate. */
    private val ROUTE_GUIDANCE_FRAMES = setOf(0x5201, 0x5202, 0x5204)
}
