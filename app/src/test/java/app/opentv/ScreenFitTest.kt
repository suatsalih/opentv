/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import app.opentv.core.ScreenFit
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenFitTest {
    @Test
    fun everyResolutionDrawsTheSameCanvas() {
        for ((w, h) in listOf(1280 to 720, 1920 to 1080, 2560 to 1440, 3840 to 2160)) {
            val dpi = ScreenFit.tvDensityDpi(w, h)
            assertEquals(ScreenFit.DESIGN_WIDTH_DP, w * 160 / dpi)
            assertEquals(ScreenFit.DESIGN_HEIGHT_DP, h * 160 / dpi)
        }
    }

    @Test
    fun otherShapesNeverGetLessRoomThanTheCanvas() {
        for ((w, h) in listOf(1920 to 1200, 2560 to 1080, 1024 to 768)) {
            val dpi = ScreenFit.tvDensityDpi(w, h)
            assert(w * 160 / dpi >= ScreenFit.DESIGN_WIDTH_DP - 1)
            assert(h * 160 / dpi >= ScreenFit.DESIGN_HEIGHT_DP - 1)
        }
    }
}
