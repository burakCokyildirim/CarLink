package com.carlink.app.switcher

import android.app.Activity
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.View
import com.carlink.core.core.Engine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.util.ReflectionHelpers

/** The floating button counts a projection only on the main display, also after a move without a pause or a resume. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class ProjectionScreensTest {
    private var front = FrontState()
    private var changes = 0
    private val screens = ProjectionScreens { _, resumed, onMain ->
        changes++
        front = front.withProjection(Engine.CARPLAY, resumed, onMain)
    }
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val displays = RuntimeEnvironment.getApplication().getSystemService(DisplayManager::class.java)
    private val hidden: Display = displays.getDisplay(ShadowDisplayManager.addDisplay("w1280dp-h720dp"))
    private val main: Display = displays.getDisplay(Display.DEFAULT_DISPLAY)

    /** What ViewRootImpl does for a moved window: a new display for the attached views, then a layout pass. */
    private fun moveTo(display: Display) {
        val decor = activity.window.decorView
        val attachInfo = ReflectionHelpers.getField<Any>(decor, "mAttachInfo")
        ReflectionHelpers.setField(attachInfo, "mDisplay", display)
        assertEquals(display.displayId, (decor as View).display.displayId)
        decor.viewTreeObserver.dispatchOnGlobalLayout()
    }

    @Test fun aProjectionOnTheMainDisplayIsInFrontUntilItsPause() {
        screens.resumed(activity)
        assertEquals(setOf(Engine.CARPLAY), front.projections)
        screens.paused(activity)
        assertEquals(FrontState(), front)
    }

    @Test fun aProjectionResumedOnAnotherDisplayIsNotInFront() {
        moveTo(hidden)
        screens.resumed(activity)
        assertTrue(front.projections.isEmpty())
        assertEquals(setOf(Engine.CARPLAY), front.resumedProjections)
    }

    @Test fun aMoveWithoutAResumeIsNoticedBothWays() {
        screens.resumed(activity)
        moveTo(hidden)
        assertTrue(front.projections.isEmpty())
        assertEquals(setOf(Engine.CARPLAY), front.resumedProjections)
        moveTo(main)
        assertEquals(setOf(Engine.CARPLAY), front.projections)
    }

    @Test fun aLayoutWithoutAMoveSaysNothingAndAPausedScreenIsNoLongerFollowed() {
        screens.resumed(activity)
        activity.window.decorView.viewTreeObserver.dispatchOnGlobalLayout()
        assertEquals(1, changes)
        screens.paused(activity)
        moveTo(hidden)
        moveTo(main)
        assertEquals(2, changes)
        assertEquals(FrontState(), front)
    }
}
