package com.carlink.app.ui

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import com.carlink.core.core.Engine
import com.shilapi.xcertplay.CarPlayHostActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A home screen can show CarLink in a small window that is a display of its own (Tbox Ambient). CarPlay started there
 * stayed there when the driver returned to it from a full-screen CarLink: nothing seemed to happen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ProjectionReturnTest {
    private val started = mutableListOf<Pair<Intent, Bundle?>>()
    private var refuseDisplay = false
    private val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun startActivity(intent: Intent, options: Bundle?) {
            if (refuseDisplay && options != null) throw SecurityException("not on that display")
            started += intent to options
        }
        override fun startActivity(intent: Intent) = startActivity(intent, null)
        override fun getApplicationContext(): Context = this
    }

    private fun display(options: Bundle?) = options?.getInt("android.activity.launchDisplayId", -1)

    @Test fun theProjectionComesToTheDisplayCarLinkIsOn() {
        for (display in listOf(0, 2)) ProjectionReturn.open(context, Engine.CARPLAY, display)
        assertEquals(listOf(0, 2), started.map { display(it.second) })
        assertEquals(CarPlayHostActivity::class.java.name, started.first().first.component!!.className)
    }

    @Test fun aDisplayAndroidRefusesDoesNotKeepTheProjectionAway() {
        refuseDisplay = true
        ProjectionReturn.open(context, Engine.CARPLAY, 2)
        assertNull(started.single().second)
    }

    @Test fun anUnknownDisplayIsLeftToAndroid() {
        ProjectionReturn.open(context, Engine.ANDROID_AUTO, null)
        assertNull(started.single().second)
    }
}
