package com.carlink.app.switcher

import android.app.Activity
import android.view.Display
import android.view.ViewTreeObserver

/**
 * Follows resumed projection activities and says on which display each one is.
 *
 * A launcher can keep the projection on a display of its own and move it to the main one and back
 * without a pause or a resume. Android calls Activity.onConfigurationChanged only when the two
 * displays differ in size or density, and onMovedToDisplay is not public; but a moved window is
 * always laid out again, so the display is read at every layout pass.
 */
internal class ProjectionScreens(private val onChange: (activity: Activity, resumed: Boolean, onMainDisplay: Boolean) -> Unit) {
    private class Watch(var onMain: Boolean, val listener: ViewTreeObserver.OnGlobalLayoutListener)

    private val watched = HashMap<Activity, Watch>()

    fun resumed(activity: Activity) {
        if (activity in watched) return
        val watch = Watch(isOnMainDisplay(activity)) { check(activity) }
        watched[activity] = watch
        activity.window.decorView.viewTreeObserver.addOnGlobalLayoutListener(watch.listener)
        onChange(activity, true, watch.onMain)
    }

    fun paused(activity: Activity) {
        val watch = watched.remove(activity) ?: return
        activity.window.decorView.viewTreeObserver.removeOnGlobalLayoutListener(watch.listener)
        onChange(activity, false, false)
    }

    private fun check(activity: Activity) {
        val watch = watched[activity] ?: return
        val onMain = isOnMainDisplay(activity)
        if (onMain == watch.onMain) return
        watch.onMain = onMain
        onChange(activity, true, onMain)
    }

    /** The window's display once it is attached; before that (the first resume) the activity's own. */
    private fun isOnMainDisplay(activity: Activity): Boolean {
        @Suppress("DEPRECATION")
        val display = activity.window.decorView.display ?: activity.windowManager.defaultDisplay
        return display == null || display.displayId == Display.DEFAULT_DISPLAY
    }
}
