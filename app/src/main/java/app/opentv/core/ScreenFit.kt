/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.core

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * Makes a TV of any size and resolution draw the same picture.
 *
 * TV boxes report all sorts of densities, so the same layout came out too big on some screens.
 * On a TV the density is worked out from the real resolution instead: the screen is always
 * [DESIGN_WIDTH_DP] x [DESIGN_HEIGHT_DP] (the Android TV canvas), or a little more on one side
 * if it isn't 16:9. Done on the activity's context so dialogs and menus follow too.
 */
object ScreenFit {
    const val DESIGN_WIDTH_DP = 960
    const val DESIGN_HEIGHT_DP = 540

    /** The setting's "work it out for me" value. */
    const val AUTO = -1

    /** TVs often crop the outer edge of the picture; this much on each side keeps menus visible. */
    const val AUTO_TV_PERCENT = 5

    const val MAX_PERCENT = 10

    fun tvDensityDpi(widthPx: Int, heightPx: Int): Int {
        val long = max(widthPx, heightPx)
        val short = min(widthPx, heightPx)
        // Rounded down, so the screen is never a hair smaller than the canvas.
        return min(long * 160 / DESIGN_WIDTH_DP, short * 160 / DESIGN_HEIGHT_DP)
    }

    fun wrapForTv(context: Context): Context {
        val metrics = context.resources.displayMetrics
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) return context
        val dpi = tvDensityDpi(metrics.widthPixels, metrics.heightPixels)
        val config = Configuration(context.resources.configuration)
        config.densityDpi = dpi
        config.screenWidthDp = metrics.widthPixels * 160 / dpi
        config.screenHeightDp = metrics.heightPixels * 160 / dpi
        config.smallestScreenWidthDp = min(config.screenWidthDp, config.screenHeightDp)
        return context.createConfigurationContext(config)
    }
}

/**
 * The margin screens keep clear of the edges when the screen-fit setting is automatic. Video stays
 * full screen; only menus and controls move in. Zero when a size was picked by hand, because then
 * the whole app, video included, is already inset.
 */
val LocalUiMargin = compositionLocalOf { PaddingValues(0.dp) }
