package com.carlink.core.bridge

import com.shilapi.xcertplay.iap2.wire.Iap2Frame

/** The iPhone's clock ([millis], UTC since 1970) as it was at [atElapsed] on `SystemClock.elapsedRealtime`. */
internal data class PhoneTime(val millis: Long, val atElapsed: Long) {
    companion object {
        const val DEVICE_TIME_UPDATE = 0x4e0b
        /** Seconds since 1970, although DiPlay's catalog names it "secondsSinceReferenceDate" (2001): measured on the Tbox, iOS 27. */
        private const val SECONDS = 0
        /** 2025-01-01 to 2040-01-01: anything else is no clock to set a head unit by. A time counted from the wrong epoch falls outside. */
        private val PLAUSIBLE_SECONDS = 1_735_689_600L..2_208_988_800L

        /** Null for a frame without a believable time. */
        fun from(frame: Iap2Frame, elapsed: Long): PhoneTime? = runCatching {
            val bytes = frame.body().first(SECONDS)?.payload?.takeIf { it.size == 8 } ?: return null
            val seconds = bytes.fold(0L) { sum, b -> (sum shl 8) or (b.toLong() and 0xff) }
            seconds.takeIf { it in PLAUSIBLE_SECONDS }?.let { PhoneTime(it * 1_000, elapsed) }
        }.getOrNull()
    }
}
