package com.carlink.core.bridge

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import com.ambient.bridge.IAmbientBridge
import com.ambient.bridge.IAmbientBridgeCallback

/**
 * The bridge the user's own launcher ("Ambient", a separate app) binds with `com.ambient.bridge.BIND`:
 * the connection's state and a few commands. Exported, so every call checks who is calling ([BridgeCaller]).
 * The AIDL files are the launcher's, byte for byte; its docs/KOPRU.md is the contract.
 */
class AmbientBridgeService : Service() {
    private lateinit var bridge: AmbientBridge
    private lateinit var binder: BridgeBinder

    override fun onCreate() {
        super.onCreate()
        bridge = AmbientBridge(this).also { it.start() }
        val caller = BridgeCaller(packageManager)
        binder = BridgeBinder({ caller.check(Binder.getCallingUid()) }, bridge)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        bridge.stop()
        super.onDestroy()
    }

    private class BridgeBinder(private val check: () -> Unit, private val bridge: AmbientBridge) : IAmbientBridge.Stub() {
        private val commands = BridgeCommands(bridge)

        override fun version(): Int = checked { BridgeState.VERSION }
        override fun register(callback: IAmbientBridgeCallback?) = checked { callback?.let(bridge::register) ?: Unit }
        override fun unregister(callback: IAmbientBridgeCallback?) = checked { callback?.let(bridge::unregister) ?: Unit }
        override fun snapshot(): Bundle = checked { bridge.state().toBundle() }
        override fun command(name: String?, args: Bundle?): Bundle = checked { commands.run(name, args) }

        /** Checks the caller, then works as CarLink itself: the settings and Bluetooth calls inside are CarLink's own. */
        private fun <T> checked(work: () -> T): T {
            check()
            val identity = clearCallingIdentity()
            try { return work() } finally { restoreCallingIdentity(identity) }
        }
    }
}
