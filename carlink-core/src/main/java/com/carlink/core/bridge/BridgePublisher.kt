package com.carlink.core.bridge

import android.os.Handler
import android.os.SystemClock

/**
 * Sends a state when it differs from the last one, at most once per [INTERVAL_MILLIS]; the newest state
 * always goes out. [changed] may be called from any thread; [read] and [send] run on [handler]'s.
 */
internal class BridgePublisher<T : Any>(
    private val handler: Handler,
    private val read: () -> T,
    /** How long until [read] is asked again without a change (a route or a pause that runs out); null: not. */
    private val recheckMillis: (T) -> Long?,
    private val send: (T) -> Unit,
) {
    private var last: T? = null
    private var sentAt = -INTERVAL_MILLIS
    private val run = Runnable(::publish)

    fun changed() {
        // Only the first of a burst schedules: a later one must not push the send further away.
        synchronized(this) {
            if (scheduled || stopped) return
            scheduled = true
        }
        handler.removeCallbacks(run)
        handler.postDelayed(run, (sentAt + INTERVAL_MILLIS - SystemClock.uptimeMillis()).coerceIn(0, INTERVAL_MILLIS))
    }

    /** Nothing is read or sent afterwards, also when [changed] was just running on another thread. */
    fun stop() {
        synchronized(this) { stopped = true }
        handler.removeCallbacks(run)
    }

    private var scheduled = false
    private var stopped = false

    private fun publish() {
        synchronized(this) {
            scheduled = false
            if (stopped) return
        }
        val state = read()
        if (state != last) {
            last = state
            sentAt = SystemClock.uptimeMillis()
            send(state)
        }
        recheckMillis(state)?.let { handler.postDelayed(run, it) }
    }

    companion object {
        const val INTERVAL_MILLIS = 250L
    }
}
