/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.core

import android.os.Handler
import android.os.Looper
import kotlin.system.exitProcess

/**
 * Ends the process once the app has been closed, so nothing is left running. It waits for a
 * recording or an alarm still being handled. Booked recordings, reminders and guide refreshes are
 * held by Android itself and are unaffected.
 */
object AppExit {

    private const val DELAY_MILLIS = 500L
    private const val AFTER_WORK_MILLIS = 3_000L
    private val handler by lazy { Handler(Looper.getMainLooper()) }

    private var activities = 0
    private var holds = 0
    private var closed = false

    /** True while a capture may be in progress. */
    private var recording = false

    private val end = Runnable { if (mayEnd()) exitProcess(0) }

    @Synchronized
    fun activityCreated() {
        activities++
        closed = false
    }

    /** [finishing] is false when the screen is only being rebuilt, say for a new language. */
    @Synchronized
    fun activityDestroyed(finishing: Boolean) {
        activities--
        if (finishing && activities == 0) closed = true
        schedule()
    }

    @Synchronized
    fun setRecording(active: Boolean) {
        recording = active
        schedule()
    }

    /** Keeps the process alive while an alarm is handled; pair with [release]. */
    @Synchronized
    fun hold() {
        holds++
    }

    @Synchronized
    fun release() {
        holds--
        // Android woke the app just for this alarm: nothing needs it afterwards.
        if (activities == 0) closed = true
        schedule()
    }

    /**
     * A background refresh has finished. If the app isn't open it was started only for that, so it
     * ends too, after a moment for the result to be recorded.
     */
    @Synchronized
    fun backgroundWorkDone() {
        if (activities == 0) closed = true
        if (mayEnd()) handler.postDelayed(end, AFTER_WORK_MILLIS)
    }

    @Synchronized
    internal fun mayEnd(): Boolean = closed && activities == 0 && holds == 0 && !recording

    private fun schedule() {
        if (mayEnd()) handler.postDelayed(end, DELAY_MILLIS)
    }
}
