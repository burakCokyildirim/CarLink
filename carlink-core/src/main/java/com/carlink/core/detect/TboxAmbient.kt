package com.carlink.core.detect

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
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

    /** Channels 36-48, the 5 GHz ones the box's hotspot may use (`SupportedChannelListIn5g` of its Soft AP). */
    private val HOTSPOT_FREQUENCIES = 5180..5240

    /**
     * The box is on a Wi-Fi network whose channel its hotspot cannot use. It has one radio, so its hotspot moves to the
     * channel of the network it joined, and closes when it may not (home Wi-Fi on channel 52, every time, 2026-12-22).
     * On channels 36-48 both run together: with the iPhone's shared internet CarPlay stayed smooth, even during a
     * download (2026-12-23). Another band would split the radio's time, so 2.4 GHz counts as closing too (not tried).
     * Android lets an app like CarLink not turn Wi-Fi off, so Home asks the driver.
     */
    @Suppress("DEPRECATION") // The callbacks that replace allNetworks and connectionInfo answer later; this is asked at once.
    fun wifiClosesHotspot(context: Context): Boolean {
        if (!isThisDevice()) return false
        val app = context.applicationContext
        val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val joined = connectivity.allNetworks.any { network ->
            connectivity.getNetworkCapabilities(network)?.let {
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            } == true
        }
        return joined && app.getSystemService(WifiManager::class.java)?.connectionInfo?.frequency !in HOTSPOT_FREQUENCIES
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
        store.save(store.load().copy(manualParkedVideo = true, useBoardMfi = true))
        store.saveBoardMfiPath(MFI_BUS)
        CarLinkPreferences(app).startOnBoot = true
        CarLinkPreferences(app).autoCarHotspot = true
        EventLog.add("CarLink", "Tbox Ambient defaults written")
        return true
    }
}
