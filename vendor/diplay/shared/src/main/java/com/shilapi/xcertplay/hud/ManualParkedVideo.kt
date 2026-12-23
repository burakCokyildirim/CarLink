package com.shilapi.xcertplay.hud

/**
 * CarLink: iOS 27 video in car on a screen that cannot read the car's gear (DiPlay #562).
 *
 * DiPlay offers video only while it reads P over a BYD head unit's ADB, so a tablet, phone or an
 * AI box such as a Carlinkit TBox never offers it. Here the driver's switch takes the gear's place,
 * and nothing else does: CarLink does not know whether the car moves.
 */
object ManualParkedVideo {
    /**
     * This session offers video and follows [enabled] instead of the gear. The iPhone only learns
     * of the feature at session start, so the host sets it before each one, also with the switch
     * off where the driver may turn it on later (CarLink: CarPlaySettingsPolicy.apply).
     */
    @Volatile var offered = false

    /**
     * No video offer from this session, whatever [offered] and DiPlay's own switch say (CarLink's YouDash mode).
     * DiPlay's saved switch stays as the driver left it.
     */
    @Volatile var suppressed = false

    /** The driver's switch, live: [com.shilapi.xcertplay.orchestration.VideoInCarGate] polls it. */
    @Volatile var enabled = false

    fun allowed(): Boolean = enabled
}
