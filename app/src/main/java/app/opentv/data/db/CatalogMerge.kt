/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.data.db

import app.opentv.data.model.Episode
import app.opentv.data.model.Movie
import app.opentv.data.model.Series

/*
 * Joins a freshly fetched VOD catalogue to the rows already stored, by provider key.
 *
 * Each incoming row takes the existing row id (resume positions are keyed on it), keeps the
 * favourite flag, and keeps any metadata that was back-filled earlier and that the provider's
 * list does not carry.
 */

internal fun mergeMovies(existing: List<Movie>, incoming: List<Movie>): List<Movie> {
    val byKey = existing.associateBy { it.sourceId to it.streamId }
    return incoming.map { new ->
        val old = byKey[new.sourceId to new.streamId] ?: return@map new
        new.copy(
            id = old.id,
            favourite = old.favourite || new.favourite,
            posterUrl = new.posterUrl ?: old.posterUrl,
            rating = new.rating ?: old.rating,
            year = new.year ?: old.year,
            plot = new.plot ?: old.plot,
            durationSeconds = new.durationSeconds ?: old.durationSeconds,
            addedMillis = if (new.addedMillis != 0L) new.addedMillis else old.addedMillis,
            backdropUrl = new.backdropUrl ?: old.backdropUrl,
            cast = new.cast ?: old.cast,
            genre = new.genre ?: old.genre,
            tmdbId = new.tmdbId ?: old.tmdbId,
            director = new.director ?: old.director,
        )
    }
}

internal fun mergeSeries(existing: List<Series>, incoming: List<Series>): List<Series> {
    val byKey = existing.associateBy { it.sourceId to it.seriesId }
    return incoming.map { new ->
        val old = byKey[new.sourceId to new.seriesId] ?: return@map new
        new.copy(
            id = old.id,
            favourite = old.favourite || new.favourite,
            posterUrl = new.posterUrl ?: old.posterUrl,
            rating = new.rating ?: old.rating,
            year = new.year ?: old.year,
            plot = new.plot ?: old.plot,
            addedMillis = if (new.addedMillis != 0L) new.addedMillis else old.addedMillis,
            backdropUrl = new.backdropUrl ?: old.backdropUrl,
            cast = new.cast ?: old.cast,
            genre = new.genre ?: old.genre,
            tmdbId = new.tmdbId ?: old.tmdbId,
        )
    }
}

internal fun mergeEpisodes(existing: List<Episode>, incoming: List<Episode>): List<Episode> {
    val byKey = existing.associateBy { it.sourceId to it.episodeId }
    return incoming.map { new ->
        val old = byKey[new.sourceId to new.episodeId] ?: return@map new
        new.copy(
            id = old.id,
            plot = new.plot ?: old.plot,
            durationSeconds = new.durationSeconds ?: old.durationSeconds,
            stillUrl = new.stillUrl ?: old.stillUrl,
        )
    }
}
