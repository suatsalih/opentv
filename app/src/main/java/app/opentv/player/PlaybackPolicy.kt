/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.player

/*
 * The decisions behind stall recovery, quality fallback and zapping, kept free of Android and
 * media3 types so they can be unit tested.
 */

/** Which other copies of a channel are worth trying after one has failed. */
enum class FallbackScope {
    /** The stream itself is at fault: any other quality or provider copy may work. */
    ANY,

    /** The account or server is at fault: only a copy from a different provider may work. */
    OTHER_SOURCE,
}

/** 401/403/429 and unreachable servers fail every stream on the same account. */
fun fallbackScopeFor(httpStatus: Int?, serverUnreachable: Boolean): FallbackScope =
    if (serverUnreachable || httpStatus == 401 || httpStatus == 403 || httpStatus == 429) {
        FallbackScope.OTHER_SOURCE
    } else {
        FallbackScope.ANY
    }

/**
 * Decides when buffering has become a stall: nothing new has arrived for [idleLimitMillis], or
 * buffering has gone on for [hardLimitMillis] even though data is trickling in. Time spent paused
 * does not count.
 */
class StallDetector(private val idleLimitMillis: Long, private val hardLimitMillis: Long) {
    private var idle = 0L
    private var total = 0L
    private var bestBuffered = 0L

    /** Feed one sample taken [elapsedMillis] after the previous one; true means stalled. */
    fun sample(elapsedMillis: Long, bufferedMillis: Long, wantsToPlay: Boolean): Boolean {
        if (!wantsToPlay) {
            idle = 0
            total = 0
            return false
        }
        total += elapsedMillis
        if (bufferedMillis > bestBuffered) {
            bestBuffered = bufferedMillis
            idle = 0
        } else {
            idle += elapsedMillis
        }
        return idle >= idleLimitMillis || total >= hardLimitMillis
    }
}

/** One playable copy of a logical channel. */
data class StreamCandidate(
    val id: Long,
    val sourceId: Long,
    /** Identifies the actual feed, so the same stream listed twice is not tried twice. */
    val feed: String,
    /** Country prefix of the name, if any. */
    val region: String?,
)

/**
 * The next copy to try after [failed], from [candidates] ordered best first. Copies already
 * [tried], feeds already tried, other countries' feeds and recently failed ones are skipped.
 */
fun nextFallback(
    failed: StreamCandidate,
    candidates: List<StreamCandidate>,
    tried: Set<Long>,
    scope: FallbackScope,
    recentlyFailed: (Long) -> Boolean = { false },
): StreamCandidate? {
    val triedFeeds = candidates.filter { it.id in tried }.map { it.feed }.toSet() + failed.feed
    return candidates.firstOrNull {
        it.id != failed.id &&
            it.id !in tried &&
            it.feed !in triedFeeds &&
            (scope == FallbackScope.ANY || it.sourceId != failed.sourceId) &&
            (it.region == null || failed.region == null || it.region == failed.region) &&
            !recentlyFailed(it.id)
    }
}

/**
 * Streams that recently failed, so the best copy that actually plays is chosen first. Held in
 * memory only, and forgotten after [ttlMillis] because provider outages pass.
 */
class FailedStreams(
    private val ttlMillis: Long = 10 * 60 * 1000L,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val failedAt = HashMap<Long, Long>()

    @Synchronized
    fun mark(id: Long) {
        failedAt[id] = clock()
    }

    @Synchronized
    fun clear(id: Long) {
        failedAt.remove(id)
    }

    @Synchronized
    fun isFailed(id: Long): Boolean {
        val at = failedAt[id] ?: return false
        if (clock() - at < ttlMillis) return true
        failedAt.remove(id)
        return false
    }

    companion object {
        /** Shared by every player screen for the life of the process. */
        val session = FailedStreams()
    }
}

/**
 * A lone channel up/down tunes at once. Presses in quick succession (or a held button) wait until
 * they stop, so only the channel landed on opens a connection.
 */
fun zapDebounceMillis(sinceLastZapMillis: Long): Long =
    if (sinceLastZapMillis >= 600L) 0L else 300L
