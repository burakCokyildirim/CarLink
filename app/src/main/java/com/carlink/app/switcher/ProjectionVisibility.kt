package com.carlink.app.switcher

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Process
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.aap.AapProjectionActivity
import com.carlink.core.connection.aa.AaSessionSettings
import com.carlink.core.core.Engine
import com.shilapi.xcertplay.CarPlayHostActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What is in front, as far as the floating switcher cares. */
data class FrontState(
    /** Engines whose projection activity is resumed on the main display, where the switcher's windows are. */
    val projections: Set<Engine> = emptySet(),
    /** Engines whose projection activity is resumed on any display, also a launcher's own hidden one. */
    val resumedProjections: Set<Engine> = emptySet(),
    /** Resumed CarLink screens in the main process (Home and anything it opens). */
    val carLinkScreens: Int = 0,
) {
    val carLinkScreenInFront: Boolean get() = carLinkScreens > 0

    fun withProjection(engine: Engine, resumed: Boolean, onMainDisplay: Boolean) = copy(
        projections = if (resumed && onMainDisplay) projections + engine else projections - engine,
        resumedProjections = if (resumed) resumedProjections + engine else resumedProjections - engine,
    )
}

/**
 * Tracks whether a projection is on screen, for [SwitcherController] (main process).
 *
 * CarPlay's [CarPlayHostActivity] lives in the main process, so an [Application.ActivityLifecycleCallbacks]
 * sees it directly. Android Auto's [AapProjectionActivity] lives in ":aa"; that process runs
 * [installInEngineProcess], whose callbacks send one explicit package broadcast per resume, pause
 * and move to another display (the same pattern as AaEngineHooks' state broadcasts). Resumed/paused rather than
 * started/stopped: a paused projection (split screen partner focused, picture-in-picture, a system
 * dialog on top) is not where the driver is looking. Nor is one on another display than the main one
 * (a launcher that keeps CarPlay on its own display); [ProjectionScreens] follows moves between them.
 */
object ProjectionVisibility {
    private const val ACTION = "com.carlink.app.action.SWITCHER_PROJECTION"
    private const val EXTRA_VISIBLE = "visible"
    private const val EXTRA_MAIN_DISPLAY = "main_display"
    private const val EXTRA_PID = "pid"
    /** ":aa" → main: the driver pressed the learned "CarLink controls" wheel button over Android Auto. */
    const val ACTION_CONTROLS_KEY = "com.carlink.app.action.SWITCHER_CONTROLS_KEY"

    private val _front = MutableStateFlow(FrontState())
    val front: StateFlow<FrontState> = _front.asStateFlow()

    /** ":aa"'s pid while it reports Android Auto in front; checked so a killed ":aa" does not stay "visible". */
    @Volatile private var aaPid = 0
    private var installed = false

    /** Main process: watches CarLink's own activities and listens for ":aa"'s reports. */
    fun installInMainProcess(app: Application) {
        if (installed) return
        installed = true
        val screens = ProjectionScreens { _, resumed, onMain -> setProjection(Engine.CARPLAY, resumed, onMain) }
        app.registerActivityLifecycleCallbacks(object : LifecycleAdapter() {
            override fun onActivityResumed(activity: Activity) =
                if (activity is CarPlayHostActivity) screens.resumed(activity) else countCarLinkScreen(activity, 1)
            override fun onActivityPaused(activity: Activity) =
                if (activity is CarPlayHostActivity) screens.paused(activity) else countCarLinkScreen(activity, -1)
        })
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val visible = intent.getBooleanExtra(EXTRA_VISIBLE, false)
                aaPid = if (visible) intent.getIntExtra(EXTRA_PID, 0) else 0
                setProjection(Engine.ANDROID_AUTO, visible, intent.getBooleanExtra(EXTRA_MAIN_DISPLAY, true))
            }
        }, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /**
     * ":aa" process: reports AapProjectionActivity's resume and pause to the main process, and hands
     * it the learned "CarLink controls" button instead of the phone (DiAuto's hostKey hook). Which key
     * that is comes from DiAuto's own preferences ([AaSessionSettings.CONTROLS_KEY], written at each
     * session start): CarLink's preferences are cached per process and would be stale here.
     */
    fun installInEngineProcess(app: Application) {
        val prefs = app.getSharedPreferences(com.andrerinas.openheadunit.utils.Settings.PREFS_NAME, Context.MODE_PRIVATE)
        com.andrerinas.openheadunit.HostIntegration.hostKey = { event ->
            when (controlsKeyToggles(prefs.getInt(AaSessionSettings.CONTROLS_KEY, 0), event.keyCode, event.action == KeyEvent.ACTION_UP, event.isCanceled)) {
                null -> false
                true -> { app.sendBroadcast(Intent(ACTION_CONTROLS_KEY).setPackage(app.packageName)); true }
                false -> true
            }
        }
        val screens = ProjectionScreens { _, resumed, onMain ->
            app.sendBroadcast(Intent(ACTION).setPackage(app.packageName)
                .putExtra(EXTRA_VISIBLE, resumed)
                .putExtra(EXTRA_MAIN_DISPLAY, onMain)
                .putExtra(EXTRA_PID, Process.myPid()))
        }
        app.registerActivityLifecycleCallbacks(object : LifecycleAdapter() {
            override fun onActivityResumed(activity: Activity) {
                if (activity is AapProjectionActivity) screens.resumed(activity)
            }
            override fun onActivityPaused(activity: Activity) {
                if (activity is AapProjectionActivity) screens.paused(activity)
            }
        })
    }

    /**
     * Drops Android Auto from the front set when the ":aa" process that reported it is gone (a
     * process killed while resumed never sends its pause).
     */
    fun forgetDeadEngineProcess(context: Context) {
        val pid = aaPid
        if (pid == 0 || Engine.ANDROID_AUTO !in _front.value.resumedProjections) return
        val alive = runCatching {
            context.getSystemService(ActivityManager::class.java)?.runningAppProcesses?.any { it.pid == pid }
        }.getOrNull() ?: true
        if (!alive) {
            aaPid = 0
            setProjection(Engine.ANDROID_AUTO, resumed = false, onMainDisplay = false)
        }
    }

    /** Activities of the main process other than the projection: CarLink's own screens. */
    private fun countCarLinkScreen(activity: Activity, change: Int) {
        if (!isCarLinkScreen(activity)) return
        _front.value = _front.value.let { it.copy(carLinkScreens = (it.carLinkScreens + change).coerceAtLeast(0)) }
    }

    private fun isCarLinkScreen(activity: Activity) = activity.javaClass.name.startsWith("com.carlink.app.")

    private fun setProjection(engine: Engine, resumed: Boolean, onMainDisplay: Boolean) {
        _front.value = _front.value.withProjection(engine, resumed, onMainDisplay)
    }

    private abstract class LifecycleAdapter : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
