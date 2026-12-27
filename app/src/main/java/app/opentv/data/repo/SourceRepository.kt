/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.data.repo

import app.opentv.data.db.SourceDao
import app.opentv.data.model.LiveStreamFormat
import app.opentv.data.model.Source
import app.opentv.data.model.SourceKind
import app.opentv.data.remote.StalkerApi
import app.opentv.data.remote.XtreamApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class SourceRepository(
    private val dao: SourceDao,
    private val api: XtreamApi,
    private val stalkerApi: StalkerApi,
) {
    fun observeAll(): Flow<List<Source>> = dao.observeAll()

    suspend fun enabled(): List<Source> = dao.enabled()

    suspend fun byId(id: Long): Source? = dao.byId(id)

    suspend fun save(source: Source): Long = withContext(Dispatchers.IO) {
        // Only on first save: converting a source that already has channels would re-key them.
        val draft = if (source.id == 0L) preferXtream(source) else source
        val normalised = draft.copy(url = normaliseUrl(draft.url, draft.kind))
        if (source.id == 0L) dao.insert(normalised)
        else {
            dao.update(normalised)
            source.id
        }
    }

    /** Checks the details work before the user is committed to them. */
    suspend fun test(draft: Source): Result<String> = withContext(Dispatchers.IO) {
        val source = if (draft.id == 0L) preferXtream(draft) else draft
        runCatching {
            when (source.kind) {
                SourceKind.XTREAM -> {
                    val info = api.authenticate(
                        source.copy(url = normaliseUrl(source.url, source.kind)),
                    )
                    buildString {
                        append("Connected")
                        info.username?.let { append(" as $it") }
                        info.maxConnections?.let { append(" · $it connection(s)") }
                        info.expiryMillis?.let {
                            append(" · expires ${java.text.DateFormat.getDateInstance().format(java.util.Date(it))}")
                        }
                    }
                }
                SourceKind.M3U -> "Playlist address looks valid. It will be checked on first sync."
                SourceKind.STALKER -> {
                    stalkerApi.handshakeTest(source.copy(url = normaliseUrl(source.url, source.kind)))
                    "Portal accepted the MAC address. Loading channels…"
                }
            }
        }
    }

    /** The Xtream account behind a playlist link, but only if the server really answers as one. */
    private suspend fun preferXtream(source: Source): Source {
        val account = asXtreamIfPossible(source)
        if (account === source) return source
        return try {
            api.authenticate(account)
            account
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            source
        }
    }

    companion object {
        /**
         * Providers often hand out an Xtream account as a `get.php?username=…&password=…`
         * playlist link. Added as a playlist it gives live channels only, so use the account
         * behind the link instead, which also has movies and series.
         */
        fun asXtreamIfPossible(source: Source): Source {
            if (source.kind != SourceKind.M3U) return source
            val link = normaliseUrl(source.url, SourceKind.M3U).toHttpUrlOrNull() ?: return source
            // The API is only ever called at the server root, so a link under a folder stays a playlist.
            if (!link.encodedPath.equals("/get.php", ignoreCase = true)) return source
            val username = link.queryParameter("username")?.takeIf { it.isNotBlank() } ?: return source
            val password = link.queryParameter("password")?.takeIf { it.isNotBlank() } ?: return source
            // These links default to MPEG-TS, spelled "ts", "mpegts" or left out.
            val hls = link.queryParameter("output")?.lowercase() in setOf("m3u8", "hls")
            return source.copy(
                kind = SourceKind.XTREAM,
                url = link.toString().substringBefore('?').substringBeforeLast('/'),
                username = username,
                password = password,
                liveFormat = if (hls) LiveStreamFormat.HLS else LiveStreamFormat.MPEG_TS,
            )
        }

        /**
         * Users paste all sorts of things. Accept them all rather than making someone guess
         * the format: a trailing slash, a missing scheme, or a full `get.php` URL copied out
         * of a provider's welcome email.
         *
         * For an Xtream source we want the bare host, so API paths are stripped. For an M3U
         * source the URL *is* the playlist — stripping the path there would destroy it, which
         * is why [kind] is not optional.
         *
         * Pure and static so it can be tested without standing up the repository.
         */
        fun normaliseUrl(raw: String, kind: SourceKind): String {
            var url = raw.trim()
            if (url.isEmpty()) return url
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                url = "http://$url"
            }
            if (kind == SourceKind.M3U) return url
            // A Stalker portal URL is the portal path itself (e.g. .../stalker_portal or .../c) —
            // stripping Xtream API paths would be wrong; just tidy the trailing slash.
            if (kind == SourceKind.STALKER) return url.trimEnd('/')

            url = url.substringBefore("/player_api.php")
                .substringBefore("/panel_api.php")
                .substringBefore("/get.php")
                .substringBefore("/xmltv.php")
            return url.trimEnd('/')
        }
    }
}
