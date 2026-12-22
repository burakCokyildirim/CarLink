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
    }

    @Test fun theDriversLaterChoicesStay() {
        onTheBox()
        TboxAmbient.applyDefaultsOnce(app)
        UnifiedSettingsStore(app).let { it.save(it.load().copy(manualParkedVideo = false, boardMfiPath = "/dev/i2c-3")) }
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

    /** An update from a build that already saved settings: those are the driver's. */
    @Test fun settingsSavedBeforeThisVersionStay() {
        onTheBox()
        UnifiedSettingsStore(app).let { it.save(it.load().copy(manualParkedVideo = false, useBoardMfi = true, boardMfiPath = "/dev/i2c-3")) }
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
