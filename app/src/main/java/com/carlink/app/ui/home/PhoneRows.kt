package com.carlink.app.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.carlink.app.R
import com.carlink.app.ui.components.isolate
import com.carlink.app.ui.components.phoneIcon
import com.carlink.app.ui.flow.flowColors
import com.carlink.app.ui.flow.flowFocus
import com.carlink.app.ui.flow.flowSizes
import com.carlink.core.core.PhoneKind
import com.carlink.core.detect.PairedPhone

/** A known phone on Home: tap to connect, the star marks the one that connects first. */
@Composable
internal fun PhoneRow(phone: PairedPhone, ui: HomeUi, actions: HomeActions, first: Boolean) {
    // A phone of unknown kind asks first (the Phones sheet's chooser).
    PanelRow(phoneIcon(phone.kind), isolate(phone.name), phoneFacts(phone, ui),
        { if (phone.kind == PhoneKind.UNKNOWN) actions.openPhones() else actions.connect(phone) }, first,
        right = if (phone.kind == PhoneKind.UNKNOWN) null else ({ PriorityStar(phone, ui, actions, flowSizes.row * 0.8f) }))
}

/** One short line about [phone]: here now or its kind, then that it connects first or was used last. */
@Composable
internal fun phoneFacts(phone: PairedPhone, ui: HomeUi): String = listOfNotNull(
    if (phone.connected) stringResource(R.string.carlink_home_phone_here) else phone.detail ?: phoneKindName(phone.kind),
    when {
        ui.isPriority(phone) -> stringResource(R.string.carlink_home_phone_first)
        phone.address.equals(ui.lastUsed, ignoreCase = true) -> stringResource(R.string.carlink_home_last_used)
        else -> null
    },
).joinToString(" · ")

@Composable
private fun phoneKindName(kind: PhoneKind): String = stringResource(when (kind) {
    PhoneKind.IPHONE -> R.string.carlink_home_kind_iphone
    PhoneKind.ANDROID -> R.string.carlink_home_kind_android_short
    PhoneKind.UNKNOWN -> R.string.carlink_home_kind_title
})

/** The star: this phone connects first when several are near. Only one phone has it; tapping it again clears it. */
@Composable
internal fun PriorityStar(phone: PairedPhone, ui: HomeUi, actions: HomeActions, size: Dp) {
    val on = ui.isPriority(phone)
    val label = stringResource(R.string.carlink_home_phone_first_a11y, phone.name)
    Box(
        Modifier.size(size).flowFocus(CircleShape)
            .toggleable(on, role = Role.Switch) { actions.setPriority(phone, it) }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(if (on) R.drawable.carlink_ic_star_filled else R.drawable.carlink_ic_star), null,
            Modifier.size(flowSizes.icon * 1.07f), tint = if (on) flowColors.accText else flowColors.faint)
    }
}
