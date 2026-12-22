package com.carlink.core.detect

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.carlink.core.diagnostics.EventLog
import com.carlink.core.settings.CarLinkPreferences
import com.carlink.core.settings.UnifiedSettingsStore

/**
 * The Carlinkit Tbox Ambient (Android 13, Qualcomm "bengal"), the AI box this fork is for: it has
 * Apple's MFi chip on its own board and cannot read the car's gear.
 */
object TboxAmbient {
    private const val MODEL = "Bengal for arm64"
    private const val DEVICE = "bengal_515"

    /** Apple's MFi 2.0 chip answers here (0x10/0x11). */
    private const val MFI_BUS = "/dev/i2c-0"

    private const val PREFS = "carlink_tbox"
    private const val KEY_DEFAULTS_APPLIED = "defaults_applied"

    fun isThisDevice(): Boolean = Build.MODEL == MODEL || Build.DEVICE == DEVICE

    private const val STOCK_SERIAL_LINK = "/dev/rf_serial"

    /**
     * The box has two Bluetooth radios: Android's own ("QCOM-BTD") and a second chip ("TBOX Ambient")
     * that the stock daemon sdsdk816 drives, with [STOCK_SERIAL_LINK] as its pseudo-terminal. CarLink
     * uses Android's, where iPhones pair too, so the link must not count as "the phone needs the
     * module" and block wireless CarPlay ([ExternalBluetoothProbe]). Seen on the box 2026-12-22.
     */
    fun isStockSerialLink(path: String): Boolean = path == STOCK_SERIAL_LINK && isThisDevice()

    /**
     * The box is on a Wi-Fi network, so it cannot keep its hotspot open: the hotspot closes within a second, every
     * time (2026-12-22). The stock receiver turns Wi-Fi off before it opens its hotspot; Android lets an app like
     * CarLink not do that, so Home asks the driver.
     */
    fun wifiClosesHotspot(context: Context): Boolean {
        if (!isThisDevice()) return false
        val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return false
        @Suppress("DEPRECATION") // The callback that replaces allNetworks answers later; this is asked at once.
        return connectivity.allNetworks.any { network ->
            connectivity.getNetworkCapabilities(network)?.let {
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            } == true
        }
    }

    /** UnifiedSettingsStore's file and one of the keys it writes at every save. */
    private const val SETTINGS = "carlink_unified"
    private const val KEY_SAVED_BEFORE = "manual_parked_video"

    /**
     * This box's settings on the first start after an install, written once so every later choice of
     * the driver stays; settings saved by an earlier build stay too. True when they were written now. Main process, before the session layer.
     */
    fun applyDefaultsOnce(context: Context): Boolean {
        if (!isThisDevice()) return false
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DEFAULTS_APPLIED, false)) return false
        prefs.edit().putBoolean(KEY_DEFAULTS_APPLIED, true).apply()
        if (app.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).contains(KEY_SAVED_BEFORE)) return false
        val store = UnifiedSettingsStore(app)
        store.save(store.load().copy(manualParkedVideo = true, useBoardMfi = true, boardMfiPath = MFI_BUS))
        CarLinkPreferences(app).startOnBoot = true
        CarLinkPreferences(app).autoCarHotspot = true
        EventLog.add("CarLink", "Tbox Ambient defaults written")
        return true
    }
}
