/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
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

    /**
     * The full-screen player that currently owns the picture, if any. While it does, the guide
     * neither tunes nor stops the player. Compose state, so the guide reacts when it gets it back.
     */
    private var fullScreenOwner by mutableStateOf<Any?>(null)
    val fullScreen: Boolean get() = fullScreenOwner != null

    /**
     * Holds the picture between the guide asking for full screen and that screen appearing. The
     * guide is paused in that gap and would otherwise stop the stream, forcing a reconnect.
     */
    val pendingFullScreen = Any()

    /**
     * The last picture full screen showed. It covers the preview box until the preview's own video
     * has drawn, so the change never shows a blank box.
     */
    var lastFrame by mutableStateOf<ImageBitmap?>(null)

    fun claim(owner: Any) {
        fullScreenOwner = owner
    }

    /** Only the current owner can give it up, so a screen fading out can't undo its successor. */
    fun handBack(owner: Any) {
        if (fullScreenOwner === owner) fullScreenOwner = null
    }

    fun ownedBy(owner: Any) = fullScreenOwner === owner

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
        fullScreenOwner = null
        lastFrame = null
        controller?.release()
        controller = null
        scope?.cancel()
        scope = null
    }
}
