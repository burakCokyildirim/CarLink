package com.carlink.core.bridge

import android.os.Bundle

/** What the bridge's commands do in CarLink; each returns null when done, or a short error code. */
internal interface BridgeActions {
    fun connect(phoneKey: String?): String?
    fun disconnect(): String?
    fun openUrl(url: String): String?
    fun siri(): String?
    fun uiScale(percent: Int): String?
    /** CarPlay's share in sixths beside the panel, or null for the whole screen. */
    fun sidePanel(sixths: Int?): String?
    fun carIconGoesHome(on: Boolean): String?
}

/** Reads a command and its arguments. An unknown command is an answer, not an exception. */
internal class BridgeCommands(private val actions: BridgeActions) {
    fun run(name: String?, args: Bundle?): Bundle {
        val error = runCatching { dispatch(name, args ?: Bundle.EMPTY) }.getOrElse { "failed" }
        return Bundle().apply {
            putBoolean("ok", error == null)
            error?.let { putString("error", it) }
        }
    }

    private fun dispatch(name: String?, args: Bundle): String? = when (name) {
        "connect" -> actions.connect(args.getString("phoneKey"))
        "disconnect" -> actions.disconnect()
        "openUrl" -> args.getString("url").let { if (it != null && isUrl(it)) actions.openUrl(it) else BAD_ARGUMENT }
        "siri" -> actions.siri()
        "uiScale" -> args.getInt("percent", 0).let { if (it in SCALE_RANGE) actions.uiScale(it) else BAD_ARGUMENT }
        "sidePanel" -> when (args.getString("share")) {
            "half" -> actions.sidePanel(3)
            "third" -> actions.sidePanel(4)
            "off" -> actions.sidePanel(null)
            else -> BAD_ARGUMENT
        }
        "carIconGoesHome" -> if (args.containsKey("on")) actions.carIconGoesHome(args.getBoolean("on")) else BAD_ARGUMENT
        else -> "unknown"
    }

    companion object {
        const val BAD_ARGUMENT = "bad_argument"
        val SCALE_RANGE = 80..200
        private const val MAX_URL = 2048
        private val URL = Regex("[A-Za-z][A-Za-z0-9+.-]*:[^\\s\\p{Cntrl}]*")

        fun isUrl(url: String): Boolean = url.length <= MAX_URL && URL.matches(url)

        /** The panel's share for CarPlay's in sixths, as `sidePanel` names it; null when it has no name. */
        fun shareName(sixths: Int?): String? = when (sixths) { 3 -> "half"; 4 -> "third"; else -> null }
    }
}
