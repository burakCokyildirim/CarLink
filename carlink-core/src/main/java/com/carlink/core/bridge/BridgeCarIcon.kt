package com.carlink.core.bridge

import android.os.SystemClock

/** CarPlay's car tile: CarLink's Settings, unless the bound launcher asked to have it. */
object BridgeCarIcon {
    @Volatile internal var taken = false

    /** Set while a launcher is bound. */
    @Volatile internal var listener: (() -> Unit)? = null

    /** When the launcher was last told, on `SystemClock.elapsedRealtime`. */
    @Volatile internal var tappedAt: Long? = null

    /** The tile was tapped: true when the launcher takes it, and has been told. */
    fun tapped(): Boolean {
        val tell = listener
        if (!taken || tell == null) return false
        tappedAt = SystemClock.elapsedRealtime()
        tell()
        return true
    }
}
