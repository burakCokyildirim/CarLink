package com.carlink.app.ui.home

import com.carlink.core.core.PhoneKind
import com.carlink.core.detect.PairedPhone

/**
 * The phone Home's main button offers: the one in the current [session], else among the phones whose
 * Bluetooth is connected (every known phone when none is) the [priority] one, the [last] used one,
 * or the first. The same order PhoneChoice connects in by itself.
 */
internal fun defaultPhone(phones: List<PairedPhone>, session: String?, priority: String?, last: String?): PairedPhone? {
    val known = phones.filter { it.kind != PhoneKind.UNKNOWN }
    fun List<PairedPhone>.at(address: String?) = firstOrNull { it.address.equals(address, ignoreCase = true) }
    val near = known.filter { it.connected }.ifEmpty { known }
    return known.at(session) ?: near.at(priority) ?: near.at(last) ?: near.firstOrNull()
}
