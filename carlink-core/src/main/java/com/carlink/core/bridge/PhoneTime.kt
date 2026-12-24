package com.carlink.core.bridge

import com.shilapi.xcertplay.iap2.wire.Iap2Frame

/** The iPhone's clock ([millis], UTC since 1970) as it was at [atElapsed] on `SystemClock.elapsedRealtime`. */
internal data class PhoneTime(val millis: Long, val atElapsed: Long) {
    companion object {
        const val DEVICE_TIME_UPDATE = 0x4e0b
        private const val SECONDS_SINCE_REFERENCE_DATE = 0
        /** 2001-01-01T00:00:00Z, Apple's reference date, in seconds since 1970. */
        private const val REFERENCE_DATE = 978_307_200L
        /** 2025-01-01 to 2100-01-01: anything else is no clock to set a head unit by. */
        private val PLAUSIBLE_SECONDS = 1_735_689_600L..4_102_444_800L

        /** Null for a frame without a believable time. */
        fun from(frame: Iap2Frame, elapsed: Long): PhoneTime? = runCatching {
            val bytes = frame.body().first(SECONDS_SINCE_REFERENCE_DATE)?.payload?.takeIf { it.size == 8 } ?: return null
            val seconds = bytes.fold(0L) { sum, b -> (sum shl 8) or (b.toLong() and 0xff) } + REFERENCE_DATE
            seconds.takeIf { it in PLAUSIBLE_SECONDS }?.let { PhoneTime(it * 1_000, elapsed) }
        }.getOrNull()
    }
}
