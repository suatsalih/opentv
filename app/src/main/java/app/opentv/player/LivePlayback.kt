/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.player

import android.content.Context
import app.opentv.core.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * The guide preview and full-screen live TV share one player, so switching between them carries on
 * from the same frame. Two players meant a second connection, which replayed the last few seconds.
 *
 * Each screen [acquire]s it on entry and [release]s it on exit; the player is only freed when
 * neither is left. Main thread only.
 */
object LivePlayback {
    private var controller: PlayerController? = null
    private var scope: CoroutineScope? = null
    private var users = 0

    /** Set while one live screen passes the picture to the other, so the leaving one keeps it playing. */
    var handingOver = false

    fun acquire(context: Context): PlayerController {
        users++
        controller?.let { return it }
        val app = context.applicationContext
        val graph = ServiceLocator.get(app)
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        return PlayerController(
            app, newScope, graph.streamingHttpClient,
            subtitlesEnabled = graph.settings.subtitlesEnabled.value,
            dvr = graph.settings.livePauseEnabled.value,
            quickStart = true,
        ).also { controller = it }
    }

    fun release() {
        if (--users > 0) return
        users = 0
        handingOver = false
        controller?.release()
        controller = null
        scope?.cancel()
        scope = null
    }
}
