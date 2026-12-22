package com.shilapi.xcertplay.location

import android.app.Application
import android.content.Context
import android.location.LocationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** CarLink: network and fused location scan every Wi-Fi channel, which stalls a CarPlay link on the same radio. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class AndroidCarPlayLocationProviderTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(LocationManager::class.java)

    @Before fun enableEveryProvider() = ALL.forEach { shadowOf(manager).setProviderEnabled(it, true) }

    @Test fun `over Wi-Fi only GPS is asked for`() {
        val provider = AndroidCarPlayLocationProvider(context, wifiScansAllowed = false)

        assertTrue(provider.start())

        assertEquals(listOf(LocationManager.GPS_PROVIDER), requestedProviders())
        provider.stop()
        assertEquals(emptyList<String>(), requestedProviders())
    }

    @Test fun `over the cable every source is asked for`() {
        val provider = AndroidCarPlayLocationProvider(context)

        assertTrue(provider.start())

        assertEquals(ALL, requestedProviders())
        provider.stop()
    }

    @Test fun `over Wi-Fi a unit without GPS reports no location instead of scanning`() {
        shadowOf(manager).removeProvider(LocationManager.GPS_PROVIDER)
        val provider = AndroidCarPlayLocationProvider(context, wifiScansAllowed = false)

        assertFalse(provider.start())

        assertEquals(emptyList<String>(), requestedProviders())
    }

    private fun requestedProviders(): List<String> =
        ALL.filter { shadowOf(manager).getLegacyLocationRequests(it).isNotEmpty() }

    private companion object {
        val ALL = listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
    }
}
