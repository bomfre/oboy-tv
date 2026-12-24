package tv.oboy.app.features.iptv

import tv.oboy.app.features.details.MetaVideo
import tv.oboy.app.features.servers.ServerCandidate
import tv.oboy.app.features.servers.ServerCapability
import tv.oboy.app.features.servers.ServerException
import tv.oboy.app.features.servers.ServerFailure
import tv.oboy.app.features.servers.ServerItemDetails
import tv.oboy.app.features.servers.ServerItemRef
import tv.oboy.app.features.servers.ServerLibrary
import tv.oboy.app.features.servers.ServerMediaKind
import tv.oboy.app.features.servers.ServerPage
import tv.oboy.app.features.servers.ServerPlaybackRequest
import tv.oboy.app.features.servers.ServerPlaybackSession
import tv.oboy.app.features.servers.ServerProvider
import tv.oboy.app.features.servers.ServerSession
import tv.oboy.app.features.servers.ServerSignIn
import tv.oboy.app.features.servers.ServerTitle

enum class M3uKind { LIVE, MOVIE, SERIES }

data class M3uEntry(
    val name: String,
    val url: String,
    val group: String?,
    val logo: String?,
    val tvgId: String?,
    val tvgName: String?,
    val catchupDays: Int,
    val number: Int?,
    val kind: M3uKind,
    val userAgent: String? = null,
)

data class M3uPlaylist(val entries: List<M3uEntry>, val guides: List<String>)

object M3uParser {
    private val attr = Regex("([\\w-]+)=\"([^\"]*)\"")
    private val movieExt = Regex("\\.(mp4|mkv|avi|mov|wmv|m4v|webm)(\\?|$)", RegexOption.IGNORE_CASE)
    private val episode = Regex("\\bS\\d{1,2}\\s?E\\d{1,3}\\b", RegexOption.IGNORE_CASE)
    private val split = Regex("^(.*?)[\\s._-]*S(\\d{1,2})\\s?E(\\d{1,3})", RegexOption.IGNORE_CASE)

    /** Parses M3U / M3U8; tolerates CRLF, a missing #EXTM3U, #EXTGRP and attributes in any order. */
    fun parse(text: String): M3uPlaylist {
        val entries = ArrayList<M3uEntry>()
        val guides = mutableListOf<String>()
        var attrs = emptyMap<String, String>()
        var title: String? = null
        var extGroup: String? = null
        var userAgent: String? = null
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTM3U") -> attr.findAll(line).forEach { m ->
                    val k = m.groupValues[1].lowercase()
                    if (k == "url-tvg" || k == "x-tvg-url" || k == "tvg-url") {
                        guides += m.groupValues[2].split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    }
                }
                line.startsWith("#EXTINF") -> {
                    attrs = attr.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    var inQuotes = false
                    var comma = -1
                    line.forEachIndexed { i, c ->
                        if (c == '"') inQuotes = !inQuotes
                        if (c == ',' && !inQuotes) comma = i
                    }
                    title = if (comma >= 0) line.substring(comma + 1).trim() else null
                }
                line.startsWith("#EXTGRP:") -> extGroup = line.substring(8).trim()
                line.startsWith("#EXTVLCOPT:http-user-agent=", ignoreCase = true) -> userAgent = line.substringAfter('=').trim()
                line.startsWith("#") -> Unit
                else -> {
                    val name = title?.takeIf { it.isNotEmpty() } ?: attrs["tvg-name"] ?: line.substringAfterLast('/')
                    val group = (attrs["group-title"] ?: extGroup)?.takeIf { it.isNotEmpty() }
                    entries += M3uEntry(
                        name = name,
                        url = line,
                        group = group,
                        logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() },
                        tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() },
                        tvgName = attrs["tvg-name"],
                        catchupDays = (attrs["catchup-days"] ?: attrs["tvg-rec"])?.toIntOrNull() ?: 0,
                        number = (attrs["tvg-chno"] ?: attrs["channel-number"])?.toIntOrNull(),
                        kind = guessKind(line, name, group),
                        userAgent = attrs["user-agent"] ?: userAgent,
                    )
                    attrs = emptyMap(); title = null; extGroup = null; userAgent = null
                }
            }
        }
        return M3uPlaylist(entries, guides)
    }

    private fun guessKind(url: String, name: String, group: String?): M3uKind {
        val u = url.lowercase()
        if ("/series/" in u) return M3uKind.SERIES
        if ("/movie/" in u) return M3uKind.MOVIE
        val g = group.orEmpty().lowercase()
        if (episode.containsMatchIn(name) || "series" in g || "séries" in g) return M3uKind.SERIES
        if (movieExt.containsMatchIn(u) || "movie" in g || "vod" in g || "film" in g) return M3uKind.MOVIE
        return M3uKind.LIVE
    }

    /** "Show Name S01E02" → (show, season, episode). */
    fun splitEpisode(name: String): Triple<String, Int, Int>? {
        val m = split.find(name) ?: return null
        return Triple(m.groupValues[1].trim(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
    }
}

/** Downloaded playlists, shared by films, series and live TV. */
internal object M3uPlaylists {
    private val cache = IptvCache<M3uPlaylist>(ttlMs = 6 * 60 * 60_000L)

    suspend fun get(connectionId: String, url: String, userAgent: String?): M3uPlaylist =
        cache.get("$connectionId|$url") {
            val text = IptvHttp.getText(url, userAgent?.takeIf { it.isNotBlank() }?.let { mapOf("User-Agent" to it) } ?: emptyMap())
            M3uParser.parse(text).also { XmltvGuide.rememberPlaylistGuides(connectionId, it.guides) }
        }

    suspend fun refresh(connectionId: String) = cache.clear("$connectionId|")
}

internal class M3uProvider : ServerProvider {
    override val id: String = "m3u"
    override val displayName: String = "M3U playlist"
    override val capabilities: Set<ServerCapability> = setOf(ServerCapability.SEARCH)
    override val minimumVersion: String = "1"
    override val signInFields = tv.oboy.app.features.servers.ServerSignInFields(
        address = "Playlist link (M3U)", addressHint = "http://example.com/playlist.m3u",
        username = "Name (optional)", usernameRequired = false,
        password = "User agent (optional)", passwordSecret = false,
    )

    override suspend fun signIn(address: String, username: String, password: String): ServerSignIn {
        val url = address.trim().let { if ("://" in it) it else "http://$it" }
        val list = runCatching { M3uParser.parse(IptvHttp.getText(url)) }
            .getOrElse { throw if (it is ServerException) it else ServerException(ServerFailure.UNREACHABLE, it.message) }
        if (list.entries.isEmpty()) throw ServerException(ServerFailure.NOT_FOUND, "No channels or titles in this playlist.")
        val name = username.trim().ifEmpty { hostOf(url) }
        return ServerSignIn(
            address = url,
            serverName = name,
            serverId = url,
            userId = name,
            userName = name,
            token = IptvCredentials(userAgent = password.trim()).encode(),
        )
    }

    private suspend fun playlist(session: ServerSession) =
        M3uPlaylists.get(session.connection.id, session.connection.address, session.iptv.userAgent)

    override suspend fun libraries(session: ServerSession): List<ServerLibrary> {
        val list = playlist(session)
        val movies = list.entries.filter { it.kind == M3uKind.MOVIE }.mapNotNull { it.group ?: "Films" }.distinct()
        val series = list.entries.filter { it.kind == M3uKind.SERIES }.mapNotNull { it.group ?: "Series" }.distinct()
        return movies.mapIndexed { i, g -> ServerLibrary("v~${b64(g)}", g, ServerMediaKind.MOVIE, selected = i < XtreamProvider.DEFAULT_ROWS) } +
            series.mapIndexed { i, g -> ServerLibrary("s~${b64(g)}", g, ServerMediaKind.SERIES, selected = i < XtreamProvider.DEFAULT_ROWS) }
    }

    private fun movieTitle(e: M3uEntry) = IptvTitle(
        id = "m~${b64(e.url)}",
        kind = ServerMediaKind.MOVIE,
        name = IptvNames.cleanTitle(e.name),
        poster = e.logo,
        year = yearOf(e.name),
    )

    private fun shows(entries: List<M3uEntry>): List<IptvTitle> =
        entries.groupBy { M3uParser.splitEpisode(it.name)?.first ?: it.name }.map { (show, eps) ->
            IptvTitle("s~${b64(show)}", ServerMediaKind.SERIES, IptvNames.cleanTitle(show), poster = eps.first().logo)
        }

    private suspend fun titles(session: ServerSession, libraryId: String?): List<IptvTitle> {
        val list = playlist(session).entries
        val group = libraryId?.substringAfter('~')?.let(::unb64)
        val inGroup = { e: M3uEntry, fallback: String -> group == null || (e.group ?: fallback) == group }
        val out = mutableListOf<IptvTitle>()
        if (libraryId == null || libraryId.startsWith("v~")) out += list.filter { it.kind == M3uKind.MOVIE && inGroup(it, "Films") }.map(::movieTitle)
        if (libraryId == null || libraryId.startsWith("s~")) out += shows(list.filter { it.kind == M3uKind.SERIES && inGroup(it, "Series") })
        out.forEach { IptvMetaStore.remember(session.connection.id, it) }
        return out
    }

    override suspend fun libraryPage(session: ServerSession, library: ServerLibrary, start: Int, limit: Int): ServerPage<ServerTitle> {
        val page = titles(session, library.id).page(start, limit)
        return ServerPage(page.items.map { it.serverTitle(session.connection.id) }, page.totalCount)
    }

    override suspend fun search(
        session: ServerSession,
        kind: ServerMediaKind,
        libraries: List<ServerLibrary>,
        query: String,
        limit: Int,
    ): List<ServerTitle> = IptvSearch.rank(titles(session, null).filter { kind == ServerMediaKind.MIXED || it.kind == kind }, query) { it.name }
        .take(limit).map { it.serverTitle(session.connection.id) }

    override suspend fun details(session: ServerSession, itemId: String): ServerItemDetails {
        val connectionId = session.connection.id
        if (itemId.startsWith("m~")) {
            val url = unb64(itemId.substringAfter('~'))
            val e = playlist(session).entries.firstOrNull { it.url == url }
            val t = e?.let(::movieTitle) ?: IptvMetaStore.recall(connectionId, itemId)
                ?: IptvTitle(itemId, ServerMediaKind.MOVIE, url.substringAfterLast('/'))
            IptvMetaStore.keep(connectionId, t)
            return ServerItemDetails(t.details(connectionId), t.ids())
        }
        if (!itemId.startsWith("s~")) throw ServerException(ServerFailure.NOT_FOUND)
        val show = unb64(itemId.substringAfter('~'))
        val eps = playlist(session).entries.filter {
            it.kind == M3uKind.SERIES && (M3uParser.splitEpisode(it.name)?.first ?: it.name) == show
        }
        val t = IptvTitle(itemId, ServerMediaKind.SERIES, IptvNames.cleanTitle(show), poster = eps.firstOrNull()?.logo)
        IptvMetaStore.keep(connectionId, t)
        val videos = eps.mapIndexed { i, e ->
            val s = M3uParser.splitEpisode(e.name)
            MetaVideo(
                id = ServerItemRef(connectionId, "e~${b64(e.url)}").encode(),
                title = e.name,
                season = s?.second ?: 1,
                episode = s?.third ?: (i + 1),
                thumbnail = e.logo,
            )
        }.sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 }))
        return ServerItemDetails(t.details(connectionId, videos), t.ids())
    }

    override suspend fun candidates(session: ServerSession, itemId: String): List<ServerCandidate> =
        singleCandidate(session.connection.id, itemId, session.connection.name, unb64(itemId.substringAfter('~')).substringAfterLast('.', "").take(4))

    override suspend fun preparePlayback(session: ServerSession, request: ServerPlaybackRequest): ServerPlaybackSession {
        val url = unb64(request.target.item.itemId.substringAfter('~'))
        val ua = session.iptv.userAgent.takeIf { it.isNotBlank() }
        return directPlayback(request.target, url, ua?.let { mapOf("User-Agent" to it) } ?: emptyMap())
    }
}
