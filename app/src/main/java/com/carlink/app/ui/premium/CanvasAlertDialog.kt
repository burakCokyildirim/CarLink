package com.carlink.app.ui.premium

import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.DialogProperties

/**
 * Material's AlertDialog in CarLink's canvas density. A dialog is its own window with its own
 * Compose root, which goes back to the system density: on a small, dense screen (the Tbox's 1200×720
 * at 238 dpi) its text came out 1.7 times Home's and long texts were cut.
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
    properties: DialogProperties = DialogProperties(),
) {
    val density = LocalDensity.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = inDensity(density, confirmButton),
        modifier = modifier,
        dismissButton = dismissButton?.let { inDensity(density, it) },
        icon = icon?.let { inDensity(density, it) },
        title = title?.let { inDensity(density, it) },
        text = text?.let { inDensity(density, it) },
        containerColor = containerColor,
        properties = properties,
    )
}

private fun inDensity(density: Density, content: @Composable () -> Unit): @Composable () -> Unit =
    { CompositionLocalProvider(LocalDensity provides density, content = content) }
