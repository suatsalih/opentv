/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.channels

import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.Player
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import app.opentv.ui.theme.FitText
import app.opentv.ui.theme.AutoScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import app.opentv.R
import app.opentv.data.model.shownName
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.opentv.ui.ChannelsViewModel
import app.opentv.ui.theme.Button
import app.opentv.ui.theme.IconButton
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val FRAME_SETTLE_MILLIS = 60L
private const val FRAME_HOLD_MAX_MILLIS = 2500L

/**
 * The detail pane at the top of the guide.
 *
 * As focus moves down the channel list, [row] follows it and the pane shows that channel's
 * logo alongside what's on now, how far through it is, what's next, and a synopsis when the
 * guide carries one — the "info on the EPG" people ask for before they'll judge a guide.
 * Pressing it plays the channel full-screen.
 *
 * ## Inline video
 * When [previewPlayer] is non-null the highlighted channel plays, muted, inside the card. The
 * earlier version of this that locked up cheap boxes ran a *second* decoder behind the
 * full-screen one; here there is only ever this single, muted, debounced player — and the
 * caller ([HomeScreen]) stops it before handing off to full-screen and whenever the screen is
 * backgrounded, so the device never has two decoders alive at once. Low-end boxes can turn the
 * whole thing off in settings, in which case [previewPlayer] is null and this falls back to the
 * logo. The logo stays behind the video as the shutter, so a buffering or failed stream still
 * shows something rather than a black hole.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuidePreview(
    row: ChannelsViewModel.Row?,
    nowMillis: Long,
    onWatch: () -> Unit,
    onRefresh: () -> Unit,
    onAddSource: () -> Unit,
    previewPlayer: ExoPlayer?,
    /** Full screen's last picture, shown over the box until the preview has drawn its own. */
    heldFrame: ImageBitmap? = null,
    onFrameShown: () -> Unit = {},
    isRecording: Boolean = false,
    onRecord: () -> Unit = {},
    dayLabel: String = "",
    canGoPrevDay: Boolean = false,
    onPrevDay: () -> Unit = {},
    onNextDay: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    // Portrait phones stack the picture over the details; everything else puts them side by side.
    val narrow = configuration.screenWidthDp < 600
    val paneHeight = (configuration.screenHeightDp * 0.43f).dp.coerceIn(188.dp, 236.dp)

    val video: @Composable (Modifier) -> Unit = { size ->
        var focused by remember { mutableStateOf(false) }
        Box(
            size
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black)
                .then(
                    if (focused) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                    else Modifier,
                )
                .onFocusChanged { focused = it.isFocused }
                .clickable(interactionSource = null, indication = null, onClick = onWatch),
            contentAlignment = Alignment.Center,
        ) {
            // Logo sits behind everything as the fallback / shutter.
            if (row != null) {
                AsyncImage(
                    model = row.primary.logoUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(0.6f),
                )
            }

            // Live video on top of the logo when preview playback is on. The transparent
            // shutter means the logo behind shows through until the first frame arrives.
            if (previewPlayer != null && row != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.player = null },
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            player = previewPlayer
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                    },
                    update = { it.player = previewPlayer },
                )
            }
            if (heldFrame != null && row != null) {
                Image(
                    bitmap = heldFrame,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    contentScale = ContentScale.Fit,
                )
                val shown by rememberUpdatedState(onFrameShown)
                val scope = rememberCoroutineScope()
                DisposableEffect(previewPlayer) {
                    val listener = object : Player.Listener {
                        override fun onRenderedFirstFrame() {
                            // Rendered, but a beat away from the screen.
                            scope.launch { delay(FRAME_SETTLE_MILLIS); shown() }
                        }
                    }
                    previewPlayer?.addListener(listener)
                    onDispose { previewPlayer?.removeListener(listener) }
                }
                LaunchedEffect(heldFrame) { delay(FRAME_HOLD_MAX_MILLIS); shown() }
            }

            if (row != null) {
                if (previewPlayer != null || heldFrame != null) {
                    Text(
                        stringResource(R.string.guide_live_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .background(Color(0xFFE53935), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                // Channel name over a soft scrim: cheap stand-in for a frosted caption.
                Row(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                        .padding(start = 14.dp, end = 14.dp, top = 24.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FitText(
                        row.primary.number?.let { "$it · ${row.primary.shownName}" } ?: row.primary.shownName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    if (row.variants.size > 1) {
                        Spacer(Modifier.width(8.dp))
                        FitText(
                            stringResource(R.string.guide_qualities_count, row.variants.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    val details: @Composable ColumnScope.() -> Unit = {
        val nowProg = row?.now
        if (row == null) {
            Text(
                stringResource(R.string.guide_highlight_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
            )
        } else if (nowProg != null) {
            FitText(
                stringResource(
                    R.string.guide_now_title,
                    "${formatTime(nowProg.startUtcMillis)} – ${formatTime(nowProg.endUtcMillis)}",
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            FitText(
                nowProg.title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { nowProg.progressAt(nowMillis) },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            )
            nowProg.description?.takeIf { it.isNotBlank() }?.let { synopsis ->
                Spacer(Modifier.height(8.dp))
                FitText(
                    synopsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Portrait doesn't scroll here, so keep it short and let it scroll itself.
                    maxLines = if (narrow) 3 else Int.MAX_VALUE,
                )
            }
        } else {
            Text(
                stringResource(R.string.guide_no_info_channel),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        row?.next?.let { next ->
            Spacer(Modifier.height(4.dp))
            FitText(
                stringResource(R.string.guide_next_prefix, formatTime(next.startUtcMillis), next.title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }

    val actions: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (row != null) {
                // On a narrow screen the picture itself is the Watch button.
                if (!narrow) {
                    Button(onClick = onWatch) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.guide_watch_label))
                    }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = onRecord) {
                    // Red throughout — the record convention — but the glyph switches to a
                    // stop square while a recording is running, so a press visibly does
                    // something (● start → ■ stop) rather than looking inert.
                    Icon(
                        if (isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                        contentDescription = if (isRecording) stringResource(R.string.guide_cd_stop_recording) else stringResource(R.string.guide_cd_record_now),
                        tint = Color(0xFFE53935),
                    )
                }
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.guide_cd_refresh))
            }
            IconButton(onClick = onAddSource) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.guide_cd_add_source))
            }
            // ---- Day navigation (Sky Q-style): ‹ Today › ----------------------------
            // Only shown once the caller wires a label in; keeps older callers unchanged.
            if (dayLabel.isNotEmpty()) {
                // Kept together so the day never splits from its arrows.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevDay, enabled = canGoPrevDay) {
                        Icon(
                            Icons.Default.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.guide_prev_day),
                            tint = if (canGoPrevDay) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        )
                    }
                    FitText(
                        dayLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    IconButton(onClick = onNextDay) {
                        Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.guide_next_day),
                        )
                    }
                }
            }
        }
    }

    if (narrow) {
        Column(modifier.fillMaxWidth().padding(12.dp)) {
            video(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            Spacer(Modifier.height(10.dp))
            details()
            actions()
        }
    } else {
        BoxWithConstraints(modifier.fillMaxWidth()) {
        // The picture never takes more than its share, or the details beside it get squeezed into
        // a sliver when a TV shows the menu and the categories as well.
        val videoWidth = minOf((paneHeight - 20.dp) * (16f / 9f), maxWidth * 0.46f)
        Row(
            Modifier
                .fillMaxWidth()
                .height(paneHeight)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            video(Modifier.width(videoWidth).aspectRatio(16f / 9f))
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                // Scrolls by itself when a short screen can't show all the details at once.
                val detailScroll = rememberScrollState()
                AutoScroll(detailScroll, row?.now)
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(detailScroll, enabled = false)) { details() }
                actions()
            }
        }
        }
    }
}

private val previewTimeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

private fun formatTime(utcMillis: Long): String = previewTimeFormat.format(Date(utcMillis))
