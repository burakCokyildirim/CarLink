package com.carlink.core.detect

import android.app.Application
import com.carlink.core.settings.CarLinkPreferences
import com.carlink.core.settings.UnifiedSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class TboxAmbientTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private fun onTheBox() { ShadowBuild.setModel("Bengal for arm64"); ShadowBuild.setDevice("bengal_515") }

    @Test fun theBoxGetsItsDefaultsOnce() {
        onTheBox()
        assertTrue(TboxAmbient.applyDefaultsOnce(app))
        val first = UnifiedSettingsStore(app).load()
        assertTrue(first.manualParkedVideo)
        assertTrue(first.useBoardMfi)
        assertEquals("/dev/i2c-0", first.boardMfiPath)
        assertTrue(CarLinkPreferences(app).startOnBoot)
        assertTrue(CarLinkPreferences(app).autoCarHotspot)
    }

    @Test fun theDriversLaterChoicesStay() {
        onTheBox()
        TboxAmbient.applyDefaultsOnce(app)
        UnifiedSettingsStore(app).let { it.save(it.load().copy(manualParkedVideo = false)); it.saveBoardMfiPath("/dev/i2c-3") }
        CarLinkPreferences(app).startOnBoot = false
        assertFalse(TboxAmbient.applyDefaultsOnce(app))
        assertFalse(UnifiedSettingsStore(app).load().manualParkedVideo)
        assertEquals("/dev/i2c-3", UnifiedSettingsStore(app).load().boardMfiPath)
        assertFalse(CarLinkPreferences(app).startOnBoot)
    }

    /** The box has a phone radio, which alone would give it the tablet layout and path order. */
    @Test fun theBoxIsACarDisplay() {
        org.robolectric.Shadows.shadowOf(app.packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_TELEPHONY, true)
        assertFalse(HeadUnitDetector.looksLikeCarDisplay(app))
        onTheBox()
        assertTrue(HeadUnitDetector.looksLikeCarDisplay(app))
    }

    /**
     * One radio, one channel: the box's hotspot follows the network the box joined, and it may only use channels 36-48.
     * The home Wi-Fi on channel 52 closed it every time (2026-12-22); the iPhone's own shared internet on channel 40
     * ran beside CarPlay without a stall (2026-12-23).
     */
    @Test fun onlyAWifiNetworkOnAChannelTheHotspotCannotUseClosesIt() {
        val connectivity = org.robolectric.Shadows.shadowOf(app.getSystemService(android.net.ConnectivityManager::class.java))
        val network = org.robolectric.shadows.ShadowNetwork.newInstance(7)
        connectivity.clearAllNetworks()
        connectivity.addNetwork(network, null)
        fun joined(transport: Int) = connectivity.setNetworkCapabilities(network, org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            .also { org.robolectric.Shadows.shadowOf(it).addTransportType(transport) })
        val info = org.robolectric.shadows.ShadowWifiInfo.newInstance()
        fun closes(frequency: Int): Boolean {
            org.robolectric.Shadows.shadowOf(info).setFrequency(frequency)
            org.robolectric.Shadows.shadowOf(app.getSystemService(android.net.wifi.WifiManager::class.java)).setConnectionInfo(info)
            return TboxAmbient.wifiClosesHotspot(app)
        }
        joined(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        assertFalse("another device", closes(5260))
        onTheBox()
        for (frequency in listOf(5180, 5200, 5220, 5240)) assertFalse("$frequency", closes(frequency))
        for (frequency in listOf(5260, 5500, 5745, 2437)) assertTrue("$frequency", closes(frequency))
        assertTrue("not told", closes(-1))
        joined(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
        assertFalse("not on Wi-Fi", closes(5260))
    }

    /** An update from a build that already saved settings: those are the driver's. */
    @Test fun settingsSavedBeforeThisVersionStay() {
        onTheBox()
        UnifiedSettingsStore(app).let { it.save(it.load().copy(manualParkedVideo = false, useBoardMfi = true)); it.saveBoardMfiPath("/dev/i2c-3") }
        assertFalse(TboxAmbient.applyDefaultsOnce(app))
        assertFalse(UnifiedSettingsStore(app).load().manualParkedVideo)
        assertEquals("/dev/i2c-3", UnifiedSettingsStore(app).load().boardMfiPath)
        assertFalse(CarLinkPreferences(app).startOnBoot)
    }

    /** /dev/rf_serial belongs to the box's second Bluetooth chip; CarLink uses Android's own. */
    @Test fun theSecondChipsSerialLinkDoesNotBlockWireless() {
        assertFalse(TboxAmbient.isStockSerialLink("/dev/rf_serial"))
        onTheBox()
        assertTrue(TboxAmbient.isStockSerialLink("/dev/rf_serial"))
        assertFalse(TboxAmbient.isStockSerialLink("/dev/zj_bt_serial"))
        assertFalse(TboxAmbient.isStockSerialLink("/dev/auto_serial"))
    }

    @Test fun anyOtherDeviceKeepsTheUpstreamDefaults() {
        assertFalse(TboxAmbient.applyDefaultsOnce(app))
        assertFalse(UnifiedSettingsStore(app).load().manualParkedVideo)
        assertFalse(UnifiedSettingsStore(app).load().useBoardMfi)
    }
}
