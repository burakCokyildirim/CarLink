package com.shilapi.xcertplay.hud

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock

/**
 * CarLink: iOS 27 video in car on a screen that cannot read the car's gear (DiPlay #562).
 *
 * DiPlay offers video only while it reads P over a BYD head unit's ADB, so a tablet, phone or an
 * AI box such as a Carlinkit TBox never offers it. With [enabled] the driver states that the car
 * is parked instead. The device's own location is still a guard: a fresh fix moving faster than
 * [MOVING_METERS_PER_SECOND] reads as "not parked", which closes the car's player as leaving P
 * would. Without a fresh fix the driver's statement stands.
 */
object ManualParkedVideo {
    /** Set by the host before each session (CarLink: CarPlaySettingsPolicy.apply). */
    @Volatile var enabled = false

    /** About 10 km/h: above GPS jitter while standing, below any real driving. */
    const val MOVING_METERS_PER_SECOND = 2.8f

    /** A fix older than this says nothing about now. */
    const val FRESH_MILLIS = 15_000L

    private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, "fused", LocationManager.NETWORK_PROVIDER)

    /** The value [com.shilapi.xcertplay.orchestration.VideoInCarGate] polls while [enabled]. */
    fun parked(context: Context): Boolean = decide(currentSpeed(context))

    /** Parked unless a fresh fix shows movement; null means no fresh speed. */
    fun decide(speedMetersPerSecond: Float?): Boolean =
        speedMetersPerSecond == null || speedMetersPerSecond < MOVING_METERS_PER_SECOND

    /** The highest speed among fresh fixes with a speed, or null. */
    fun currentSpeed(context: Context): Float? {
        val app = context.applicationContext
        val granted = app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val manager = app.getSystemService(LocationManager::class.java) ?: return null
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        return PROVIDERS.mapNotNull { provider -> lastKnown(manager, provider) }
            .filter { it.hasSpeed() && ageMillis(it, nowNanos) in 0..FRESH_MILLIS }
            .maxOfOrNull { it.speed }
    }

    private fun lastKnown(manager: LocationManager, provider: String): Location? = try {
        manager.getLastKnownLocation(provider)
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null // provider not on this device
    }

    private fun ageMillis(location: Location, nowNanos: Long): Long =
        (nowNanos - location.elapsedRealtimeNanos) / 1_000_000L
}
