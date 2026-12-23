package com.carlink.app.ui

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build
import com.andrerinas.openheadunit.aap.AapProjectionActivity
import com.carlink.core.core.Engine
import com.shilapi.xcertplay.CarPlayHostActivity

/** Brings a running projection back to the front, on the display CarLink itself is on. */
object ProjectionReturn {
    /**
     * [displayId]: where the driver sees CarLink. Without it Android raises the projection on the display it was started
     * on, which can be a home screen's small window the driver no longer looks at. Null leaves the choice to Android.
     */
    fun open(context: Context, engine: Engine, displayId: Int?) {
        val screen = when (engine) {
            Engine.CARPLAY -> CarPlayHostActivity::class.java
            Engine.ANDROID_AUTO -> AapProjectionActivity::class.java
        }
        val intent = Intent(context, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        if (displayId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                return context.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
            } catch (_: SecurityException) {
                // Not allowed onto that display: raised where it is, as before.
            }
        }
        context.startActivity(intent)
    }
}
