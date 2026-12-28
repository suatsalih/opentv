/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import app.opentv.core.SizedLruCache
import app.opentv.player.FailedStreams
import app.opentv.player.FallbackScope
import app.opentv.player.StallDetector
import app.opentv.player.StreamCandidate
import app.opentv.player.fallbackScopeFor
import app.opentv.player.nextFallback
import app.opentv.player.zapDebounceMillis
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackPolicyTest {

    @Test
    fun stallsWhenNothingArrives() {
        val detector = StallDetector(idleLimitMillis = 3_000, hardLimitMillis = 30_000)
        assertThat(detector.sample(1_000, 0, true)).isFalse()
        assertThat(detector.sample(1_000, 0, true)).isFalse()
        assertThat(detector.sample(1_000, 0, true)).isTrue()
    }

    @Test
    fun arrivingDataResetsIdleTimeButNotTheHardLimit() {
        val detector = StallDetector(idleLimitMillis = 2_000, hardLimitMillis = 4_000)
        assertThat(detector.sample(1_000, 100, true)).isFalse()
        assertThat(detector.sample(1_000, 200, true)).isFalse()
        assertThat(detector.sample(1_000, 300, true)).isFalse()
        assertThat(detector.sample(1_000, 400, true)).isTrue()
    }

    @Test
    fun pausedTimeNeverStalls() {
        val detector = StallDetector(idleLimitMillis = 2_000, hardLimitMillis = 4_000)
        repeat(10) { assertThat(detector.sample(1_000, 0, false)).isFalse() }
    }

    @Test
    fun accountErrorsOnlyFallBackToAnotherProvider() {
        assertThat(fallbackScopeFor(403, false)).isEqualTo(FallbackScope.OTHER_SOURCE)
        assertThat(fallbackScopeFor(null, true)).isEqualTo(FallbackScope.OTHER_SOURCE)
        assertThat(fallbackScopeFor(404, false)).isEqualTo(FallbackScope.ANY)
        assertThat(fallbackScopeFor(null, false)).isEqualTo(FallbackScope.ANY)
    }

    private fun copy(id: Long, source: Long = 1, region: String? = "UK", feed: String = "f$id") =
        StreamCandidate(id, source, feed, region)

    @Test
    fun fallbackSkipsTriedDuplicateForeignAndFailedCopies() {
        val failed = copy(1)
        val all = listOf(failed, copy(2), copy(3, feed = "f1"), copy(4, region = "US"), copy(5), copy(6))
        val next = nextFallback(failed, all, setOf(1L, 2L), FallbackScope.ANY) { it == 5L }
        assertThat(next?.id).isEqualTo(6L)
    }

    @Test
    fun otherSourceScopeSkipsTheSameAccount() {
        val failed = copy(1)
        val all = listOf(failed, copy(2), copy(3, source = 2))
        assertThat(nextFallback(failed, all, setOf(1L), FallbackScope.OTHER_SOURCE)?.id).isEqualTo(3L)
        assertThat(nextFallback(failed, all.take(2), setOf(1L), FallbackScope.OTHER_SOURCE)).isNull()
    }

    @Test
    fun failuresAreForgottenAfterAWhile() {
        var now = 0L
        val failed = FailedStreams(ttlMillis = 100) { now }
        failed.mark(7)
        assertThat(failed.isFailed(7)).isTrue()
        now = 100
        assertThat(failed.isFailed(7)).isFalse()
    }

    @Test
    fun onlyRapidZapsAreDebounced() {
        assertThat(zapDebounceMillis(5_000)).isEqualTo(0L)
        assertThat(zapDebounceMillis(100)).isGreaterThan(0L)
    }

    @Test
    fun cacheEvictsLeastRecentlyUsedByItemCount() {
        val cache = SizedLruCache<String, Int>(maxItems = 4)
        cache.put("a", listOf(1, 2))
        cache.put("b", listOf(3, 4))
        cache.get("a")
        cache.put("c", listOf(5))
        assertThat(cache.get("b")).isNull()
        assertThat(cache.get("a")).isNotNull()
        cache.put("huge", List(5) { it })
        assertThat(cache.get("huge")).isNull()
    }
}
