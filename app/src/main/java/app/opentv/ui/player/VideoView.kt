/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.player

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import app.opentv.R

/**
 * The full-screen video view. Plain is a SurfaceView, the cheapest path from decoder to screen.
 * [vivid] uses a TextureView with a colour filter on it: the same sizing and aspect handling, with
 * richer colour and a little more contrast.
 */
@OptIn(UnstableApi::class)
fun videoView(context: Context, vivid: Boolean): PlayerView {
    if (!vivid) return PlayerView(context)
    val view = LayoutInflater.from(context).inflate(R.layout.player_view_texture, null) as PlayerView
    (view.videoSurfaceView as? TextureView)?.setLayerPaint(vividPaint())
    return view
}

private fun vividPaint(saturation: Float = 1.22f, contrast: Float = 1.08f): Paint {
    val matrix = ColorMatrix().apply { setSaturation(saturation) }
    // Contrast pivots on mid grey; the small lift offsets most of its darkening of shadows.
    val offset = 128f * (1 - contrast) + 6f
    matrix.postConcat(
        ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, offset,
                0f, contrast, 0f, 0f, offset,
                0f, 0f, contrast, 0f, offset,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    return Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
}
