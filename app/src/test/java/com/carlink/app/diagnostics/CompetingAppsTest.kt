package com.carlink.app.diagnostics

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetingAppsTest {
    @Test fun vendorProjectionAppsAreNamed() {
        listOf("com.zjinnova.zlink", "com.syu.carlink", "cn.manstep.autokit", "net.easyconn.carman", "com.carbit.http",
            "com.hpplay.happycast")
            .forEach { assertTrue(it, Checks.isCompeting(it)) }
    }

    @Test fun zLinkIsOfferedItsPauseOthersTheirAppInfo() {
        assertEquals(CheckFix.PauseZLink, Checks.competingFix(listOf("com.syu.carlink", "com.zjinnova.zlink")))
        assertEquals(CheckFix.OpenAppDetails("com.syu.carlink"), Checks.competingFix(listOf("com.syu.carlink")))
        // Only the stereo's zLink itself obeys the pause command; a look-alike name gets app info.
        assertEquals(CheckFix.OpenAppDetails("com.example.zlinkplus"), Checks.competingFix(listOf("com.example.zlinkplus")))
    }

    @Test fun ordinaryAppsAndAndroidAutoAreNot() {
        listOf("com.google.android.projection.gearhead", "com.carlink.app", "com.spotify.music", "com.android.settings",
            "com.samsung.android.smartmirroring")
            .forEach { assertFalse(it, Checks.isCompeting(it)) }
    }

    private fun app(name: String, on: Boolean = true, stopped: Boolean = false) = ApplicationInfo().apply {
        packageName = name
        enabled = on
        flags = if (stopped) ApplicationInfo.FLAG_STOPPED else 0
    }

    /** Android starts nothing of a stopped app until someone opens it, so it cannot take the phone. */
    @Test fun aStoppedOrDisabledAppDoesNotCompete() {
        assertTrue(Checks.competes(app("net.easyconn"), own = "com.carlink.app"))
        assertFalse(Checks.competes(app("net.easyconn", stopped = true), own = "com.carlink.app"))
        assertFalse(Checks.competes(app("net.easyconn", on = false), own = "com.carlink.app"))
        assertFalse(Checks.competes(app("net.easyconn"), own = "net.easyconn"))
        assertFalse(Checks.competes(app("com.spotify.music"), own = "com.carlink.app"))
    }
}
