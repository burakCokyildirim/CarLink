package com.carlink.core.bridge

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.RemoteCallbackList
import android.os.SystemClock
import com.ambient.bridge.IAmbientBridgeCallback
import com.carlink.core.connection.CarPlaySettingsPolicy
import com.carlink.core.connection.Connection
import com.carlink.core.connection.DeviceEnvironment
import com.carlink.core.connection.SessionState
import com.carlink.core.connection.StereoVoiceKey
import com.carlink.core.connection.toLinkState
import com.carlink.core.core.LinkStage
import com.carlink.core.core.LinkState
import com.carlink.core.core.PhoneKind
import com.carlink.core.detect.PhonesRepository
import com.carlink.core.settings.CarLinkPreferences
import com.carlink.core.settings.InterfaceSize
import com.carlink.core.settings.UnifiedSettingsStore
import com.shilapi.xcertplay.AirPlayPersistence
import com.shilapi.xcertplay.CarPlayHostIntegration
import com.shilapi.xcertplay.SidePanelSettings
import com.shilapi.xcertplay.glance.CarPlayGlance
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * CarLink's side of the launcher bridge while the launcher is bound: gathers [BridgeState] from the session
 * layer, the phone list and CarPlay's glance, and carries the commands out. Writes no phone name, address,
 * URL or road to any log. Create, [start] and [stop] on the main thread.
 */
internal class AmbientBridge(context: Context) : BridgeActions {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val sessions = Connection.get(app)
    private val repository = PhonesRepository(app)
    private val settings = UnifiedSettingsStore(app)
    private val callbacks = RemoteCallbackList<IAmbientBridgeCallback>()
    private val publisher = BridgePublisher(main, ::state, ::recheckMillis, ::broadcast)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> publisher.changed() }

    fun start() {
        repository.start()
        PhoneReports.listener = { publisher.changed() }
        SidePanelSettings.hostOwned = true // the launcher is here to fill the part beside CarPlay
        CarPlayHostIntegration.onSidePanel = { publisher.changed() }
        settings.watch(settingsListener)
        BridgeCarIcon.listener = { publisher.changed() }
        scope.launch { merge(sessions.state, repository.phones).collect { publisher.changed() } }
    }

    fun stop() {
        PhoneReports.listener = null
        CarPlayHostIntegration.onSidePanel = null
        // Nobody fills the free part any more (the launcher closed, crashed or was updated): CarPlay takes the whole screen.
        if (CarPlayHostIntegration.sidePanelSixths != null) CarPlayHostIntegration.showSidePanel(false)
        SidePanelSettings.hostOwned = false
        settings.unwatch(settingsListener)
        BridgeCarIcon.listener = null
        BridgeCarIcon.taken = false
        scope.cancel()
        publisher.stop()
        repository.stop()
        callbacks.kill()
    }

    /** The current state goes out from the main thread, as every later one does, so an older one never arrives last. */
    fun register(callback: IAmbientBridgeCallback) {
        callbacks.register(callback)
        main.post { runCatching { callback.onState(state().toBundle()) } }
    }

    fun unregister(callback: IAmbientBridgeCallback) { callbacks.unregister(callback) }

    /** Any thread. */
    fun state(): BridgeState {
        val session = sessions.state.value
        val link = session.toLinkState()
        val route = CarPlayGlance.snapshot().takeIf { it.connected && it.maneuverType != null }
        val retrying = (session as? SessionState.Active)?.phase is SessionState.Phase.Retrying
        return BridgeState(
            stage = BridgeState.stageOf(link),
            reason = BridgeState.reasonOf(link, CarLinkPreferences(app).autoConnectPaused),
            retryAtElapsed = sessions.recoveryAtElapsed.takeIf { retrying && it > SystemClock.elapsedRealtime() },
            phones = BridgeState.phonesOf(repository.phones.value, link, PhoneReports.status, ::bluetoothBattery),
            // The glance's own song and playing state are not the bridge's: left in, each song would send a state.
            route = route?.copy(song = null, playing = false),
            lanes = if (route != null) PhoneReports.lanes else emptyList(),
            uiScale = uiScale(),
            sidePanel = BridgeCommands.shareName(CarPlayHostIntegration.sidePanelSixths),
            carIconAt = BridgeCarIcon.tappedAt,
            phoneTime = PhoneReports.time,
        )
    }

    private fun recheckMillis(state: BridgeState): Long? = when {
        state.route != null -> ROUTE_RECHECK_MILLIS // guidance expires without a frame
        state.reason == "paused_by_user" -> PAUSE_RECHECK_MILLIS
        else -> null
    }

    private fun broadcast(state: BridgeState) {
        val bundle = state.toBundle()
        repeat(callbacks.beginBroadcast()) { runCatching { callbacks.getBroadcastItem(it).onState(bundle) } }
        callbacks.finishBroadcast()
    }

    private fun uiScale(): Int {
        val width = CarPlaySettingsPolicy.widthMm(settings.load().interfaceSize) ?: AirPlayPersistence.loadWidthPhysicalMm(app)
        return CarPlaySettingsPolicy.percentForWidth(width)
    }

    /** Android's own reading (hands-free profile) of a phone in reach; null when it has none. */
    @SuppressLint("MissingPermission", "DiscouragedPrivateApi")
    private fun bluetoothBattery(address: String): Int? = runCatching {
        val device = app.getSystemService(BluetoothManager::class.java)?.adapter?.getRemoteDevice(address)
        (BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as? Int)?.takeIf { it in 0..100 }
    }.getOrNull()

    // ---------------------------------------------------------------- commands

    override fun connect(phoneKey: String?): String? = onMain {
        val phones = repository.phones.value.filter { it.kind.engine != null }
        val last = DeviceEnvironment.lastPhoneAddress(app)
        val phone = if (phoneKey != null) phones.firstOrNull { BridgeState.keyOf(it.address) == phoneKey } ?: return@onMain "unknown_phone"
        else phones.firstOrNull { it.address.equals(last, ignoreCase = true) }
            ?: phones.firstOrNull { it.kind == PhoneKind.IPHONE } ?: phones.firstOrNull() ?: return@onMain "no_phone"
        val session = sessions.state.value
        val waits = (session as? SessionState.Active)?.phase is SessionState.Phase.Retrying && sessions.recoveryAtElapsed > SystemClock.elapsedRealtime()
        // SessionManager keeps a running attempt for the same phone; one that only waits for its next try starts now.
        if (waits && phone.address.equals(session.toLinkState().phoneAddress, ignoreCase = true)) sessions.retry()
        else sessions.connect(phone.address, phone.kind, phone.name)
        null
    }

    override fun disconnect(): String? = onMain { sessions.disconnect(); null }

    override fun openUrl(url: String): String? = if (CarPlayHostIntegration.openPhoneUi(url)) null else NO_SESSION

    override fun siri(): String? {
        val engine = connected()?.engine ?: return NO_SESSION
        return if (StereoVoiceKey.press(app, engine)) null else NO_SESSION
    }

    override fun uiScale(percent: Int): String? = onMain {
        val width = CarPlaySettingsPolicy.widthForPercent(percent)
        AirPlayPersistence.saveWidthPhysicalMm(app, width)
        settings.save(settings.load().copy(interfaceSize = InterfaceSize.CUSTOM))
        publisher.changed()
        if (connected() == null || CarPlayHostIntegration.setInterfaceSizeLive(width)) null else NEEDS_RECONNECT
    }

    override fun sidePanel(sixths: Int?): String? = onMain {
        if (sixths != null) {
            SidePanelSettings.setHostAreas(app, true) // declared to the iPhone as the next session starts
            SidePanelSettings.setSixths(app, sixths)
        }
        when {
            sixths == null && CarPlayHostIntegration.sidePanelSixths == null -> null
            connected() == null -> NO_SESSION
            CarPlayHostIntegration.showSidePanel(sixths != null) -> null
            else -> NEEDS_RECONNECT
        }
    }

    override fun carIconGoesHome(on: Boolean): String? { BridgeCarIcon.taken = on; return null }

    private fun connected(): LinkState? = sessions.state.value.toLinkState().takeIf { it.stage == LinkStage.CONNECTED }

    /** Runs [work] on the main thread, for at most [MAIN_WAIT_MILLIS]; later it still runs, and the command counts as accepted. */
    private fun onMain(work: () -> String?): String? {
        if (Looper.myLooper() == Looper.getMainLooper()) return work()
        val task = FutureTask(work)
        main.post(task)
        return try { task.get(MAIN_WAIT_MILLIS, TimeUnit.MILLISECONDS) } catch (_: TimeoutException) { null }
    }

    companion object {
        const val NO_SESSION = "no_session"
        const val NEEDS_RECONNECT = "needs_reconnect"
        private const val ROUTE_RECHECK_MILLIS = 1_000L
        private const val PAUSE_RECHECK_MILLIS = 30_000L
        private const val MAIN_WAIT_MILLIS = 1_000L
    }
}
