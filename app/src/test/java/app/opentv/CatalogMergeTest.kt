/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import app.opentv.data.db.mergeEpisodes
import app.opentv.data.db.mergeMovies
import app.opentv.data.db.mergeSeries
import app.opentv.data.model.Episode
import app.opentv.data.model.Movie
import app.opentv.data.model.Series
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CatalogMergeTest {

    private fun movie(streamId: String, name: String = "Film") = Movie(
        sourceId = 1, streamId = streamId, name = name, categoryId = null, posterUrl = null,
        rating = null, year = null, plot = null, durationSeconds = null,
        containerExtension = "mp4", streamUrl = "http://example.com/$streamId.mp4",
    )

    @Test
    fun `a known movie keeps its id, favourite and enriched fields`() {
        val stored = movie("1").copy(id = 42, favourite = true, plot = "Plot", cast = "Cast")

        val merged = mergeMovies(listOf(stored), listOf(movie("1", "New name"), movie("2")))

        assertThat(merged[0]).isEqualTo(stored.copy(name = "New name"))
        assertThat(merged[1]).isEqualTo(movie("2"))
    }

    @Test
    fun `values the provider does send win over stored ones`() {
        val stored = movie("1").copy(id = 42, plot = "Old")

        val merged = mergeMovies(listOf(stored), listOf(movie("1").copy(plot = "New")))

        assertThat(merged.single().plot).isEqualTo("New")
    }

    @Test
    fun `series and episodes keep their row ids`() {
        val series = Series(
            sourceId = 1, seriesId = "s", name = "Show", categoryId = null, posterUrl = null,
            rating = null, year = null, plot = null,
        )
        val episode = Episode(
            sourceId = 1, seriesId = "s", episodeId = "e", season = 1, episodeNumber = 1,
            title = "Pilot", plot = null, durationSeconds = null, stillUrl = null,
            streamUrl = "http://example.com/e.mp4",
        )

        val mergedSeries = mergeSeries(
            listOf(series.copy(id = 7, favourite = true, genre = "Drama")), listOf(series),
        ).single()
        val mergedEpisode = mergeEpisodes(
            listOf(episode.copy(id = 9, plot = "Plot")), listOf(episode),
        ).single()

        assertThat(mergedSeries).isEqualTo(series.copy(id = 7, favourite = true, genre = "Drama"))
        assertThat(mergedEpisode).isEqualTo(episode.copy(id = 9, plot = "Plot"))
    }
}
