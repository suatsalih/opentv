/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.player

import java.util.concurrent.atomic.AtomicInteger
import androidx.media3.session.MediaSession
import androidx.media3.common.MediaMetadata
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.ConnectException
import java.net.UnknownHostException
import okhttp3.OkHttpClient

/**
 * Owns the single [ExoPlayer] instance and everything about switching what it is playing.
 *
 * ## Why one player, reused
 *
 * The obvious implementation of "change channel" is release the player and build a new one.
 * On a low-end TV box that takes long enough that a user pressing channel-up four times in a
 * row can queue four constructions and four teardowns, and the codec ends up in a state where
 * nothing plays until the app is killed. That is the "changing channels too quickly causes
 * streams to fail" class of bug, and it is entirely self-inflicted.
 *
 * OpenTV keeps exactly one player for the lifetime of the screen and only ever swaps its
 * media item. Requests are debounced, and an in-flight switch is cancelled the moment a newer
 * one arrives, so holding channel-up costs one actual tune — the one the user stopped on.
 */
@OptIn(UnstableApi::class)
class PlayerController(
    context: Context,
    private val scope: CoroutineScope,
    httpClient: OkHttpClient,
    subtitlesEnabled: Boolean = true,
    /**
     * Tunes the player for the guide's muted preview pane: a shallow start buffer so a highlighted
     * channel shows a frame quickly, and a longer switch debounce so scrolling the channel list
     * does not tune to every channel passed over. The full-screen players leave this false and keep
     * the deep buffer that rides out a twitchy IPTV source.
     */
    private val preview: Boolean = false,
    /** Shows the first frame as soon as the preview would, keeping the full buffer behind it. */
    private val quickStart: Boolean = false,
    /**
     * Turns the live player into a shallow DVR: a retained back-buffer so the viewer can pause and
     * rewind live TV within the last few minutes. Off by default because holding minutes of video
     * in memory is a real cost on a cheap box; the recording player and preview never set it.
     */
    private val dvr: Boolean = false,
    /**
     * When set, `smb://` media (a recording on a NAS) is read through this source so it plays and
     * seeks in-app. Null for the live/VOD players, which never see an smb URI.
     */
    smbDataSourceFactory: androidx.media3.datasource.DataSource.Factory? = null,
    /**
     * When set, `optvrec://<id>` media (a recording still being written) is read through this
     * tail-following source so it can be watched while it records. Null everywhere except the
     * recording player.
     */
    growingDataSourceFactory: androidx.media3.datasource.DataSource.Factory? = null,
    /**
     * Playing a recording that is still being written (watch-while-recording). Playback is held a
     * cushion *behind* the file's growing edge (see the LIVE_REC_* constants) so the bursty arrival
     * of an IPTV source — worst when the recording is read back over SMB from a NAS, where each read
     * is a network round-trip — rides over the gaps instead of stalling on every one.
     */
    private val liveRecording: Boolean = false,
) {

    /** Channel-surf debounce for this controller — longer for the preview so browsing is calm. */
    private val switchDebounceMillis: Long
        get() = if (preview || browsing) PREVIEW_SWITCH_DEBOUNCE_MILLIS else SWITCH_DEBOUNCE_MILLIS

    /**
     * True while the guide preview is using this player: calmer channel-surf debounce, and no
     * media session, so a headset button can't freeze a preview that has no controls.
     */
    var browsing = false
        set(value) {
            field = value
            if (value) {
                mediaSession?.release()
                mediaSession = null
            } else if (mediaSession == null) {
                mediaSession = newSession()
            }
        }

    /** The live address the player is actually loaded with. */
    private var loadedUrl: String? = null

    sealed interface State {
        data object Idle : State
        /** [reconnecting] is set while a stalled or dropped stream is being reopened. */
        data class Buffering(val title: String, val reconnecting: Boolean = false) : State
        data class Playing(val title: String) : State
        /** Playback stopped and retries are exhausted. [message] is written for humans. */
        data class Error(
            val title: String,
            val message: String,
            val canRetry: Boolean,
            /** The failed [Request.url], so a screen can tell which tune this belongs to. */
            val url: String = "",
            /** Which other copies of the channel could be worth trying. */
            val scope: FallbackScope = FallbackScope.ANY,
        ) : State
    }

    data class Request(
        val url: String,
        val title: String,
        val userAgent: String,
        /** Live streams are never resumed; VOD is. */
        val startPositionMillis: Long = 0L,
        val isLive: Boolean = true,
        /** Mints a new address before a reconnect, for providers whose links expire. */
        val refreshUrl: (suspend () -> String)? = null,
    )

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** The current stream's tracks (audio/text/video), for the in-player pickers. */
    private val _tracks = MutableStateFlow(Tracks.EMPTY)
    val tracks: StateFlow<Tracks> = _tracks.asStateFlow()

    private var switchJob: Job? = null
    private var restartJob: Job? = null
    private var stableJob: Job? = null
    private var watchdogJob: Job? = null
    private var noVideoJob: Job? = null
    private var noVideoRetries = 0
    private var stalls = 0
    private var recoveries = 0
    private var liveWindowRecoveries = 0
    private var reachedReady = false
    /** Why the latest load failed; written on the loading thread. */
    @Volatile private var lastHttpStatus: Int? = null
    @Volatile private var serverUnreachable = false
    private var current: Request? = null
    private var consecutiveFailures = 0

    /**
     * Held so the User-Agent can be swapped per source before each tune.
     *
     * Providers commonly 403 any client whose UA they do not recognise, and the workaround —
     * "try a different User-Agent" — is useless unless the setting actually reaches the
     * player's HTTP layer. Setting it on the factory applies it to data sources created for
     * subsequent loads, which is exactly the granularity we need.
     */
    private val httpFactory = OkHttpDataSource.Factory(httpClient).apply {
        setDefaultRequestProperties(mapOf("User-Agent" to DEFAULT_USER_AGENT))
    }

    private val dataSourceFactory: androidx.media3.datasource.DataSource.Factory =
        DefaultDataSource.Factory(context, httpFactory).let { default ->
            val custom = buildMap<String, androidx.media3.datasource.DataSource.Factory> {
                if (smbDataSourceFactory != null) put("smb", smbDataSourceFactory)
                if (growingDataSourceFactory != null) put("optvrec", growingDataSourceFactory)
            }
            if (custom.isEmpty()) default else RoutingDataSourceFactory(default, custom)
        }

    /**
     * Retry policy tuned for IPTV rather than for CDNs.
     *
     * A provider under load returns 403, 429 or 500 for a few seconds and then serves the
     * stream perfectly well. ExoPlayer's default is to give up almost immediately on those,
     * which surfaces to the user as a channel that "doesn't work" but plays fine on the
     * second try. We retry them with backoff instead. 401 and 404 are not retried — those
     * genuinely will not fix themselves.
     */
    private val loadErrorPolicy = object : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val statusCode =
                (info.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode

            lastHttpStatus = statusCode
            val cause = info.exception.cause
            serverUnreachable = cause is UnknownHostException || cause is ConnectException

            return when (statusCode) {
                401, 404, 410 -> C_TIME_UNSET
                403, 405, 429, 500, 502, 503, 504 -> backoffFor(info.errorCount)
                null -> backoffFor(info.errorCount) // network blips
                else -> super.getRetryDelayMsFor(info)
            }
        }

        override fun getMinimumLoadableRetryCount(dataType: Int): Int = MAX_LOAD_RETRIES

        private fun backoffFor(errorCount: Int): Long =
            if (errorCount > MAX_LOAD_RETRIES) C_TIME_UNSET
            else minOf(INITIAL_BACKOFF_MILLIS * (1L shl (errorCount - 1)), MAX_BACKOFF_MILLIS)
    }

    /**
     * Held so captions can be turned on and off at runtime. Prefer the device language when
     * captions are on; [setSubtitlesEnabled] flips the text renderer off entirely.
     */
    private val trackSelector = DefaultTrackSelector(context).apply {
        parameters = buildUponParameters()
            .setPreferredTextLanguage(java.util.Locale.getDefault().language)
            .setSelectUndeterminedTextLanguage(true)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
            .build()
    }

    private val appContext = context.applicationContext

    val player: ExoPlayer = ExoPlayer.Builder(
        context,
        // If the preferred hardware decoder fails to start, try the device's next one. FFmpeg is
        // there for sound the device cannot decode itself, which would otherwise play silent.
        DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON),
    )
        .setSeekBackIncrementMs(SEEK_INCREMENT_MILLIS)
        .setSeekForwardIncrementMs(SEEK_INCREMENT_MILLIS)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(loadErrorPolicy),
        )
        .setTrackSelector(trackSelector)
        .setLoadControl(
            DefaultLoadControl.Builder()
                // Memory is capped to what this device can spare. Below the minimum duration,
                // loading carries on whatever the cap says, so a full buffer of rewind history
                // can never starve playback.
                .setTargetBufferBytes(
                    (Runtime.getRuntime().maxMemory() / 4)
                        .coerceIn(MIN_BUFFER_BYTES, MAX_BUFFER_BYTES).toInt(),
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .setBufferDurationsMs(
                    when {
                        preview -> PREVIEW_BUFFER_MILLIS
                        liveRecording -> LIVE_REC_MIN_BUFFER_MILLIS
                        else -> MIN_BUFFER_MILLIS
                    },
                    when {
                        preview -> PREVIEW_BUFFER_MILLIS
                        dvr -> DVR_BUFFER_MILLIS
                        liveRecording -> LIVE_REC_MAX_BUFFER_MILLIS
                        else -> BUFFER_MILLIS
                    },
                    when {
                        preview || quickStart -> PREVIEW_BUFFER_FOR_PLAYBACK_MILLIS
                        liveRecording -> LIVE_REC_BUFFER_FOR_PLAYBACK_MILLIS
                        else -> BUFFER_FOR_PLAYBACK_MILLIS
                    },
                    when {
                        preview -> PREVIEW_BUFFER_AFTER_REBUFFER_MILLIS
                        liveRecording -> LIVE_REC_BUFFER_AFTER_REBUFFER_MILLIS
                        else -> BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MILLIS
                    },
                )
                // Retain the last few minutes so pause/rewind of live TV has something to seek into.
                // Rewind history is held in memory, so a small device gets a shorter one.
                .apply {
                    if (dvr) {
                        val roomy = Runtime.getRuntime().maxMemory() >= ROOMY_HEAP_BYTES
                        setBackBuffer(if (roomy) DVR_BACK_BUFFER_MILLIS else SMALL_BACK_BUFFER_MILLIS, true)
                    }
                }
                .build(),
        )
        .build()
        .apply {
            // Stops the box's Wi-Fi and processor dozing off under a stream.
            setWakeMode(C.WAKE_MODE_NETWORK)
            addListener(object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    _tracks.value = tracks
                    retryIfNoPicture(tracks)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    val title = current?.title.orEmpty()
                    stableJob?.cancel()
                    if (playbackState != Player.STATE_BUFFERING) watchdogJob?.cancel()
                    _state.value = when (playbackState) {
                        Player.STATE_BUFFERING -> {
                            startWatchdog()
                            val reconnecting =
                                (_state.value as? State.Buffering)?.reconnecting == true
                            State.Buffering(title, reconnecting)
                        }
                        Player.STATE_READY -> {
                            reachedReady = true
                            startFreezeWatch()
                            // Only a stream that stays up earns a fresh retry budget; a dead
                            // channel can reach READY for a moment before ending again.
                            // READY alone proves nothing on live TV; the freeze watch
                            // refills the budget there, once the picture has actually moved.
                            if (current?.isLive != true || liveRecording) {
                                stableJob = scope.launch {
                                    delay(STABLE_PLAYBACK_MILLIS)
                                    refillRetryBudget()
                                }
                            }
                            State.Playing(title)
                        }
                        Player.STATE_IDLE -> _state.value
                        Player.STATE_ENDED -> onEnded()
                        else -> _state.value
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    // A switch is already on its way: this error belongs to the stream being left.
                    if (switchJob?.isActive == true) return
                    noVideoJob?.cancel()
                    // Falling out of the live window is not a fault: rejoin at the live edge.
                    if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
                        liveWindowRecoveries < MAX_LIVE_WINDOW_RECOVERIES
                    ) {
                        liveWindowRecoveries++
                        player.seekToDefaultPosition()
                        player.prepare()
                        return
                    }
                    consecutiveFailures++
                    val request = current
                    // One silent restart covers the common case of a provider dropping the
                    // connection when another device on the account starts streaming.
                    if (consecutiveFailures < MAX_AUTO_RESTARTS && request != null) {
                        _state.value = State.Buffering(request.title, reconnecting = true)
                        scheduleRestart(request)
                        return
                    }
                    val status =
                        (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                    _state.value = State.Error(
                        title = request?.title.orEmpty(),
                        message = PlaybackErrors.describe(error),
                        canRetry = false,
                        url = request?.url.orEmpty(),
                        scope = fallbackScopeFor(status ?: lastHttpStatus, serverUnreachable),
                    )
                    request?.let { recoverLater(it) }
                }
            })
        }

    /** Watches a live stream while it buffers, so a silent server cannot freeze the screen. */
    private fun startWatchdog() {
        watchdogJob?.cancel()
        val request = current ?: return
        if (!request.isLive || liveRecording) return
        val detector = StallDetector(
            idleLimitMillis = if (reachedReady) REBUFFER_STALL_MILLIS else STARTUP_STALL_MILLIS,
            hardLimitMillis = HARD_STALL_MILLIS,
        )
        watchdogJob = scope.launch {
            while (true) {
                delay(WATCHDOG_TICK_MILLIS)
                if (detector.sample(WATCHDOG_TICK_MILLIS, player.totalBufferedDuration, player.playWhenReady)) {
                    onStall(request)
                    break
                }
            }
        }
    }

    /** One reconnect, then give up on this copy so the screen can try another. */
    private fun onStall(request: Request) {
        noVideoJob?.cancel()
        if (current != request) return
        stalls++
        if (stalls <= MAX_STALL_RECONNECTS) {
            _state.value = State.Buffering(request.title, reconnecting = true)
            player.stop()
            scheduleRestart(request)
        } else {
            restartJob?.cancel()
            player.stop()
            _state.value = State.Error(
                title = request.title,
                message = "The stream stopped sending data.",
                canRetry = false,
                url = request.url,
                scope = fallbackScopeFor(lastHttpStatus, serverUnreachable),
            )
            recoverLater(request)
        }
    }

    /** Only a stream that stays up earns a fresh set of retries. */
    private fun refillRetryBudget() {
        consecutiveFailures = 0
        stalls = 0
        recoveries = 0
        liveWindowRecoveries = 0
    }

    /** A live picture that stops moving while the player still says READY is a stall too. */
    /**
     * Some providers now and then open a TV channel with sound only; connecting again usually
     * brings the picture. Bounded, because a radio channel never has one.
     */
    private fun retryIfNoPicture(tracks: Tracks) {
        noVideoJob?.cancel()
        val request = current ?: return
        if (!request.isLive || preview || liveRecording || noVideoRetries >= MAX_NO_VIDEO_RETRIES) return
        if (!tracks.containsType(C.TRACK_TYPE_AUDIO) || tracks.containsType(C.TRACK_TYPE_VIDEO)) return
        noVideoJob = scope.launch {
            delay(NO_VIDEO_MILLIS)
            if (current != request) return@launch
            noVideoRetries++
            _state.value = State.Buffering(request.title, reconnecting = true)
            scheduleRestart(request)
        }
    }

    private fun startFreezeWatch() {
        watchdogJob?.cancel()
        val request = current ?: return
        if (!request.isLive || liveRecording) return
        watchdogJob = scope.launch {
            var last = -1L
            var stuck = 0L
            var moving = 0L
            while (true) {
                delay(WATCHDOG_TICK_MILLIS)
                val position = player.currentPosition
                stuck = if (player.isPlaying && position == last) stuck + WATCHDOG_TICK_MILLIS else 0L
                moving = if (player.isPlaying && position != last) moving + WATCHDOG_TICK_MILLIS else 0L
                if (moving >= STABLE_PLAYBACK_MILLIS) refillRetryBudget()
                last = position
                if (stuck >= FREEZE_MILLIS) {
                    onStall(request)
                    break
                }
            }
        }
    }

    /**
     * Live TV never gives up for good. The error stays on screen, and the stream is tried again
     * after a growing pause until it returns or something else is chosen.
     */
    private fun recoverLater(request: Request) {
        if (!request.isLive) return
        restartJob?.cancel()
        recoveries++
        restartJob = scope.launch {
            delay((RECOVERY_STEP_MILLIS * recoveries).coerceAtMost(RECOVERY_MAX_MILLIS))
            if (current != request) return@launch
            start(request, debounce = false, playWhenReady = player.playWhenReady, reconnect = true)
        }
    }

    /** A live stream should never end, so restart it (bounded); anything else is just finished. */
    private fun onEnded(): State {
        val request = current
        if (request == null || !request.isLive) return State.Idle
        consecutiveFailures++
        if (consecutiveFailures >= MAX_AUTO_RESTARTS) {
            recoverLater(request)
            return State.Error(
                request.title,
                "The stream ended unexpectedly.",
                canRetry = false,
                url = request.url,
            )
        }
        scheduleRestart(request)
        return State.Buffering(request.title, reconnecting = true)
    }

    /** Restarts [request] without refilling the retry budget, keeping play/pause as it is. */
    private fun scheduleRestart(request: Request) {
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(AUTO_RESTART_DELAY_MILLIS)
            if (current != request) return@launch
            // A film or recording carries on from where it failed, not from where it started.
            val resume = player.currentPosition
            val next =
                if (!request.isLive && resume > 0) request.copy(startPositionMillis = resume) else request
            start(next, debounce = false, playWhenReady = player.playWhenReady, reconnect = true)
        }
    }

    /**
     * Switches playback.
     *
     * @param debounce when true (the default for channel surfing) the switch waits briefly so
     * that rapid presses collapse into a single tune. Pass false for a deliberate selection.
     */
    fun play(request: Request, debounce: Boolean = true, playWhenReady: Boolean = true) {
        // Already on this live stream (the preview going full screen, or coming back): carry on.
        if (request.isLive && request.url == loadedUrl && request.url == current?.url &&
            player.playerError == null &&
            (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
        ) {
            current = request
            player.playWhenReady = playWhenReady
            return
        }
        restartJob?.cancel()
        stableJob?.cancel()
        consecutiveFailures = 0
        stalls = 0
        recoveries = 0
        liveWindowRecoveries = 0
        noVideoJob?.cancel()
        noVideoRetries = 0
        start(request, debounce, playWhenReady)
    }

    private fun start(
        request: Request,
        debounce: Boolean,
        playWhenReady: Boolean,
        reconnect: Boolean = false,
    ) {
        // Cancelling here is what makes fast channel-changing safe: the previous switch never
        // reaches the player, so we never stack prepares.
        switchJob?.cancel()
        watchdogJob?.cancel()
        current = request

        switchJob = scope.launch {
            if (debounce) delay(switchDebounceMillis)

            httpFactory.setDefaultRequestProperties(mapOf("User-Agent" to request.userAgent))
            val url = request.refreshUrl?.takeIf { reconnect }?.invoke() ?: request.url
            ensureActive()
            // No live target offset is forced: the playlist's own (normally three segments back)
            // leaves far more slack against stalls than a fixed short one.
            val mediaItem = MediaItem.Builder()
                .setUri(url)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(request.title).build())
                .build()

            reachedReady = false
            lastHttpStatus = null
            serverUnreachable = false
            with(player) {
                // stop() rather than release(): keeps the codec and the surface alive.
                stop()
                clearMediaItems()
                setMediaItem(mediaItem)
                loadedUrl = request.url
                if (!request.isLive && request.startPositionMillis > 0) {
                    seekTo(request.startPositionMillis)
                }
                this.playWhenReady = playWhenReady
                prepare()
            }
            _state.value = State.Buffering(request.title, reconnect)
        }
    }

    fun retry() {
        current?.let { play(it, debounce = false) }
    }

    /**
     * The quick captions toggle. On is *not* merely "allow the text renderer" — that leaves it
     * to the selector to guess a language, which for a lot of IPTV streams guesses nothing and
     * the user sees no captions even though they turned them on. So On explicitly selects the
     * first available subtitle track; Off disables text entirely.
     */
    fun setSubtitlesEnabled(enabled: Boolean) {
        if (!enabled) {
            disableText()
            return
        }
        val firstText = _tracks.value.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
        if (firstText != null) {
            selectTrack(firstText, firstSupportedIndex(firstText))
        } else {
            // Nothing to select yet — allow the renderer so a track that arrives later can be
            // picked up, and re-assert once tracks change.
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
    }

    /** Force a specific audio or text track on (used by the in-player pickers). */
    fun selectTrack(group: Tracks.Group, trackIndex: Int) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
            .setTrackTypeDisabled(group.type, false)
            .build()
    }

    /** Turn subtitles off entirely. */
    fun disableText() {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    fun seekBackward() {
        if (player.isCurrentMediaItemSeekable) player.seekBack()
    }

    fun seekForward() {
        if (player.isCurrentMediaItemSeekable) player.seekForward()
    }

    val isSeekable: Boolean get() = player.isCurrentMediaItemSeekable

    private fun firstSupportedIndex(group: Tracks.Group): Int {
        for (i in 0 until group.length) if (group.isTrackSupported(i)) return i
        return 0
    }

    /**
     * Closes the connection but keeps the item and position, so prepare() carries on from there.
     * Pending retries are cancelled too, or one would reopen the stream in the background.
     */
    fun suspendStream() {
        loadedUrl = null
        restartJob?.cancel()
        stableJob?.cancel()
        watchdogJob?.cancel()
        noVideoJob?.cancel()
        player.stop()
    }

    fun stop() {
        loadedUrl = null
        noVideoJob?.cancel()
        switchJob?.cancel()
        restartJob?.cancel()
        stableJob?.cancel()
        watchdogJob?.cancel()
        current = null
        player.stop()
        player.clearMediaItems()
        _state.value = State.Idle
    }

    /**
     * Tells Android what is playing, so headset and media buttons, voice "pause" and the system's
     * now-playing controls reach the player. The muted guide preview stays out of it.
     */
    private var mediaSession: MediaSession? = if (preview) null else newSession()

    private fun newSession(): MediaSession =
        MediaSession.Builder(appContext, player).setId("opentv-${sessionIds.incrementAndGet()}").build()

    fun release() {
        mediaSession?.release()
        noVideoJob?.cancel()
        switchJob?.cancel()
        restartJob?.cancel()
        stableJob?.cancel()
        watchdogJob?.cancel()
        player.release()
    }

    private companion object {
        /** Two players can briefly coexist while screens change; each session needs its own id. */
        val sessionIds = AtomicInteger()

        const val DEFAULT_USER_AGENT = "OpenTV/0.1 (Android)"

        /** ExoPlayer's "do not retry" sentinel. */
        const val C_TIME_UNSET = androidx.media3.common.C.TIME_UNSET

        const val SWITCH_DEBOUNCE_MILLIS = 350L
        const val SEEK_INCREMENT_MILLIS = 15_000L
        const val INITIAL_BACKOFF_MILLIS = 500L
        const val MAX_BACKOFF_MILLIS = 8_000L
        const val MAX_LOAD_RETRIES = 5
        const val MAX_AUTO_RESTARTS = 3
        const val AUTO_RESTART_DELAY_MILLIS = 1_500L
        const val STABLE_PLAYBACK_MILLIS = 10_000L

        /**
         * Start after a short cushion so zapping feels quick, but rebuild a deeper one after a
         * rebuffer so a struggling source doesn't stutter on and off.
         */
        const val MIN_BUFFER_MILLIS = 15_000
        const val BUFFER_MILLIS = 50_000
        const val BUFFER_FOR_PLAYBACK_MILLIS = 1_000
        const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MILLIS = 5_000
        const val MIN_BUFFER_BYTES = 32L * 1024 * 1024
        const val MAX_BUFFER_BYTES = 96L * 1024 * 1024

        const val WATCHDOG_TICK_MILLIS = 1_000L
        const val STARTUP_STALL_MILLIS = 20_000L
        const val REBUFFER_STALL_MILLIS = 12_000L
        const val HARD_STALL_MILLIS = 45_000L
        const val MAX_STALL_RECONNECTS = 3
        const val FREEZE_MILLIS = 10_000L
        const val RECOVERY_STEP_MILLIS = 10_000L
        const val RECOVERY_MAX_MILLIS = 30_000L
        const val ROOMY_HEAP_BYTES = 384L * 1024 * 1024
        const val SMALL_BACK_BUFFER_MILLIS = 20_000
        const val MAX_LIVE_WINDOW_RECOVERIES = 3

        // DVR mode (pause & rewind live TV): keep about a minute behind the live edge to seek
        // into, and let the forward buffer grow to match so a pause of up to a minute
        // resumes cleanly. Deliberately bounded — this is memory the box has to find.
        const val DVR_BACK_BUFFER_MILLIS = 60_000
        const val DVR_BUFFER_MILLIS = 60_000

        // Watch-while-recording: hold playback a cushion *behind* the file's growing edge rather than
        // right on it. IPTV sources arrive in bursts, so a shallow buffer drains to nothing between
        // bursts and the picture stalls every second or two — worst over SMB to a NAS, where every
        // read is a network round-trip. Waiting for ~8s of reservoir before playback (and rebuilding
        // it after any stall) rides straight over those gaps; because playback and the recorder both
        // advance at 1x, that cushion holds without ever catching the edge again.
        const val LIVE_REC_MIN_BUFFER_MILLIS = 15_000
        const val LIVE_REC_MAX_BUFFER_MILLIS = 60_000
        const val LIVE_REC_BUFFER_FOR_PLAYBACK_MILLIS = 8_000
        const val LIVE_REC_BUFFER_AFTER_REBUFFER_MILLIS = 8_000

        // Guide-preview tuning: start fast and don't hoard buffer (the preview is muted and
        // low-stakes), and debounce so scrolling the list doesn't tune to every channel in
        // passing. The buffer must be at least both playback thresholds.
        const val NO_VIDEO_MILLIS = 3_000L
        const val MAX_NO_VIDEO_RETRIES = 2

        const val PREVIEW_BUFFER_MILLIS = 15_000
        const val PREVIEW_BUFFER_FOR_PLAYBACK_MILLIS = 1_000
        const val PREVIEW_BUFFER_AFTER_REBUFFER_MILLIS = 2_000
        const val PREVIEW_SWITCH_DEBOUNCE_MILLIS = 900L
    }
}
