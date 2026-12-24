package com.carlink.core.bridge

import android.app.Application
import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class BridgeCommandsTest {
    private val done = mutableListOf<String>()
    private var answer: String? = null
    private fun did(what: String): String? { done += what; return answer }
    private val commands = BridgeCommands(object : BridgeActions {
        override fun connect(phoneKey: String?) = did("connect $phoneKey")
        override fun disconnect() = did("disconnect")
        override fun openUrl(url: String) = did("openUrl $url")
        override fun siri() = did("siri")
        override fun uiScale(percent: Int) = did("uiScale $percent")
        override fun sidePanel(sixths: Int?) = did("sidePanel $sixths")
        override fun carIconGoesHome(on: Boolean) = did("carIcon $on")
    })
    private fun args(fill: Bundle.() -> Unit) = Bundle().apply(fill)
    private fun refused(name: String?, args: Bundle?, error: String) {
        val answer = commands.run(name, args)
        assertFalse(answer.getBoolean("ok", true))
        assertEquals(error, answer.getString("error"))
    }

    @Test fun anUnknownCommandIsAnAnswer() {
        refused("selfDestruct", null, "unknown")
        refused(null, null, "unknown")
        assertTrue(done.isEmpty())
    }

    @Test fun commandsReachCarLink() {
        commands.run("connect", null)
        commands.run("connect", args { putString("phoneKey", "k") })
        commands.run("openUrl", args { putString("url", "maps:") })
        commands.run("uiScale", args { putInt("percent", 183) })
        commands.run("sidePanel", args { putString("share", "half") })
        commands.run("sidePanel", args { putString("share", "third") })
        commands.run("sidePanel", args { putString("share", "off") })
        assertTrue(commands.run("carIconGoesHome", args { putBoolean("on", true) }).getBoolean("ok"))
        assertEquals(listOf("connect null", "connect k", "openUrl maps:", "uiScale 183", "sidePanel 3", "sidePanel 4", "sidePanel null",
            "carIcon true"), done)
    }

    @Test fun badArgumentsDoNothing() {
        listOf("", "maps", "maps: a", "maps:\n", "maps:" + "a".repeat(3_000)).forEach { url ->
            refused("openUrl", args { putString("url", url) }, "bad_argument")
        }
        refused("openUrl", null, "bad_argument")
        refused("uiScale", args { putInt("percent", 79) }, "bad_argument")
        refused("uiScale", args { putInt("percent", 201) }, "bad_argument")
        refused("uiScale", null, "bad_argument")
        refused("sidePanel", args { putString("share", "most") }, "bad_argument")
        refused("carIconGoesHome", null, "bad_argument")
        assertTrue(done.isEmpty())
    }

    @Test fun whatCarLinkAnswersIsPassedOn() {
        answer = "no_session"
        refused("siri", null, "no_session")
    }
}
