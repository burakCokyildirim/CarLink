package com.carlink.core.detect

import android.content.Context

/** The one phone the driver marked: it connects first when several are near (PhoneChoice). */
class PriorityPhone(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Its normalized Bluetooth address, or null when none is marked. */
    var address: String?
        get() = prefs.getString(KEY_ADDRESS, null)
        set(value) = prefs.edit().putString(KEY_ADDRESS, value?.let(KnownPhones::normalize)).apply()

    fun forget(phoneAddress: String) {
        if (address.equals(phoneAddress, ignoreCase = true)) address = null
    }

    private companion object {
        const val PREFS = "carlink_priority_phone"
        const val KEY_ADDRESS = "address"
    }
}
