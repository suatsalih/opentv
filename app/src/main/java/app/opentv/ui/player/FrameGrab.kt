/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.player

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private const val GRAB_WIDTH = 960
// Normally a frame or two. Longer only while a phone is mid-turn and the surface is being resized,
// when a copy can fail and has to be asked for again; the video keeps playing meanwhile.
private const val GRAB_TIMEOUT_MILLIS = 500L
private const val GRAB_RETRY_MILLIS = 30L

/** A copy of the picture now on screen, or null if it can't be had quickly. */
@OptIn(UnstableApi::class)
suspend fun grabFrame(view: PlayerView?): ImageBitmap? {
    val size = view?.player?.videoSize ?: return null
    if (size.width <= 0 || size.height <= 0) return null
    val ratio = size.width * size.pixelWidthHeightRatio / size.height
    val height = (GRAB_WIDTH / ratio).toInt().coerceIn(1, GRAB_WIDTH * 2)
    val surface = view.videoSurfaceView
    return runCatching {
        when {
            surface is TextureView -> surface.getBitmap(GRAB_WIDTH, height)
            surface is SurfaceView && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                surface.holder.surface.isValid -> {
                val bitmap = Bitmap.createBitmap(GRAB_WIDTH, height, Bitmap.Config.ARGB_8888)
                withTimeoutOrNull(GRAB_TIMEOUT_MILLIS) {
                    while (!copyInto(bitmap, surface)) delay(GRAB_RETRY_MILLIS)
                    bitmap
                }
            }
            else -> null
        }
    }.getOrNull()?.asImageBitmap()
}

@RequiresApi(Build.VERSION_CODES.N)
private suspend fun copyInto(bitmap: Bitmap, surface: SurfaceView): Boolean =
    suspendCancellableCoroutine { done ->
        runCatching {
            PixelCopy.request(surface, bitmap, { result ->
                if (done.isActive) done.resume(result == PixelCopy.SUCCESS)
            }, Handler(Looper.getMainLooper()))
        }.onFailure { if (done.isActive) done.resume(false) }
    }
