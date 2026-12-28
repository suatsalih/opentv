/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import app.opentv.BuildConfig
import java.io.File

/**
 * Keeps the reason the app last died, on this device only, so it can be shown on the next launch.
 * A television has no other easy way to get at it.
 */
object CrashReport {

    private const val FILE = "last_crash.txt"
    private const val PREFS = "crash_report"
    private const val KEY_SEEN = "seen_exit"
    private const val MAX_CHARS = 6_000

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Never let the report get in the way of the crash itself; an OOM may well fail here.
            runCatching {
                File(app.filesDir, FILE).writeText(
                    "Thread ${thread.name}\n${error.stackTraceToString()}".take(MAX_CHARS),
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The report to show, or null when the app last closed normally. */
    fun pending(context: Context): String? = runCatching {
        val trace = File(context.filesDir, FILE).takeIf { it.exists() }?.readText()
        // Native crashes, out-of-memory kills and freezes never reach the handler above.
        val exit = if (Build.VERSION.SDK_INT >= 30) systemExit(context) else null
        val body = listOfNotNull(exit, trace).joinToString("\n\n")
        if (body.isEmpty()) return null
        "OpenTV ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL} · " +
            "Android ${Build.VERSION.RELEASE}\n\n$body"
    }.getOrNull()

    fun dismiss(context: Context) {
        File(context.filesDir, FILE).delete()
        if (Build.VERSION.SDK_INT >= 30) {
            val newest = context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()?.timestamp ?: return
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(KEY_SEEN, newest).apply()
        }
    }

    /**
     * Whether an exit is worth telling the viewer about. Android, and Xiaomi's cleaner in
     * particular, routinely kills apps in the background (reason "signaled", SIGKILL, or "low
     * memory"); that is not a crash. The same kill while the app is on screen is one.
     */
    internal fun isUnexpected(reason: Int, importance: Int): Boolean = when (reason) {
        ApplicationExitInfo.REASON_CRASH,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_ANR,
        -> true
        ApplicationExitInfo.REASON_LOW_MEMORY,
        ApplicationExitInfo.REASON_SIGNALED,
        -> importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        else -> false
    }

    @androidx.annotation.RequiresApi(30)
    private fun systemExit(context: Context): String? {
        val seen = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_SEEN, 0L)
        val exit = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 5)
            .firstOrNull {
                it.timestamp > seen && isUnexpected(it.reason, it.importance)
            } ?: return null
        return "Android exit reason ${exit.reason}, status ${exit.status}, " +
            "importance ${exit.importance}, memory ${exit.pss / 1024} MB: ${exit.description.orEmpty()}"
    }
}
