/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.theme

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Text that is never cut off. It first shrinks to fit (down to [MIN_SCALE]). If it still doesn't
 * fit, a single line scrolls sideways and a block of lines scrolls upwards.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
    style: TextStyle = LocalTextStyle.current,
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp
    var scale by remember(text, screenWidth, maxLines) { mutableFloatStateOf(1f) }
    var scrolls by remember(text, screenWidth, maxLines) { mutableStateOf(false) }

    val size = when {
        fontSize.isSpecified -> fontSize
        style.fontSize.isSpecified -> style.fontSize
        else -> 14.sp
    }
    val lineHeight = if (style.lineHeight.isSpecified) style.lineHeight else size * 1.3f
    val scaled = style.copy(fontSize = size * scale, lineHeight = lineHeight * scale)

    val content: @Composable (Modifier, Int) -> Unit = { textModifier, lines ->
        Text(
            text = text,
            modifier = textModifier,
            color = color,
            fontStyle = fontStyle,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = lines,
            softWrap = maxLines > 1,
            style = scaled,
            onTextLayout = { layout ->
                if (!scrolls && layout.hasVisualOverflow) {
                    if (scale > MIN_SCALE) scale = (scale - SCALE_STEP).coerceAtLeast(MIN_SCALE)
                    else scrolls = true
                }
            },
        )
    }

    when {
        maxLines == 1 -> content(if (scrolls) modifier.basicMarquee() else modifier, 1)
        scrolls -> {
            val height = with(LocalDensity.current) { (lineHeight * scale).toDp() } * maxLines
            val scroll = rememberScrollState()
            AutoScroll(scroll, text)
            Box(modifier.heightIn(max = height).verticalScroll(scroll, enabled = false)) {
                content(Modifier, Int.MAX_VALUE)
            }
        }
        else -> content(modifier, maxLines)
    }
}

/** Slowly runs [scroll] to the end and back for as long as there is something hidden. */
@Composable
fun AutoScroll(scroll: ScrollState, key: Any?) {
    LaunchedEffect(key, scroll.maxValue) {
        scroll.scrollTo(0)
        while (scroll.maxValue > 0 && scroll.maxValue < Int.MAX_VALUE) {
            delay(PAUSE_MILLIS)
            while (scroll.value < scroll.maxValue) {
                scroll.scrollTo(scroll.value + 1)
                delay(STEP_MILLIS)
            }
            delay(PAUSE_MILLIS)
            scroll.scrollTo(0)
        }
    }
}

private const val MIN_SCALE = 0.75f
private const val SCALE_STEP = 0.07f
private const val PAUSE_MILLIS = 2_500L
private const val STEP_MILLIS = 40L
