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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Shared portal clients, one per source, so every screen uses the same signed-in session. */
internal object StalkerClients {
    private val lock = kotlinx.atomicfu.locks.SynchronizedObject()
    private val clients = mutableMapOf<String, StalkerClient>()

    fun forSession(session: ServerSession): StalkerClient = kotlinx.atomicfu.locks.synchronized(lock) {
        val c = session.iptv
        val key = "${session.connection.id}|${session.connection.address}|${c.mac}"
        clients.getOrPut(key) { StalkerClient(session.connection.address, c.mac, c.userAgent) }
    }

    fun forget(connectionId: String) = kotlinx.atomicfu.locks.synchronized(lock) { clients.keys.removeAll { it.startsWith("$connectionId|") } }
}

@OptIn(ExperimentalEncodingApi::class)
internal fun b64(text: String): String = Base64.UrlSafe.encode(text.encodeToByteArray()).trimEnd('=')

@OptIn(ExperimentalEncodingApi::class)
internal fun unb64(text: String): String =
    Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(text).decodeToString()

internal class StalkerProvider : ServerProvider {
    override val id: String = "stalker"
    override val displayName: String = "Stalker portal (MAC)"
    override val capabilities: Set<ServerCapability> = setOf(ServerCapability.SEARCH)
    override val minimumVersion: String = "1"
    override val signInFields = tv.oboy.app.features.servers.ServerSignInFields(
        address = "Portal address", addressHint = "http://example.com/c/",
        username = "MAC address", usernameRequired = true,
        password = "User agent (optional)", passwordSecret = false,
    )

    private val pages = IptvCache<PortalPage>(ttlMs = 30 * 60_000L)
    private val known = mutableMapOf<String, IptvTitle>()

    override suspend fun signIn(address: String, username: String, password: String): ServerSignIn {
        val mac = normalizeMac(username) ?: throw ServerException(ServerFailure.AUTH_REQUIRED, "Enter the MAC address, like 00:1A:79:12:34:56.")
        val client = StalkerClient(address, mac, password.takeIf { it.isNotBlank() })
        client.signIn()
        return ServerSignIn(
            address = client.portal,
            serverName = hostOf(client.portal),
            serverId = hostOf(client.portal),
            userId = mac,
            userName = mac,
            token = IptvCredentials(mac = mac, userAgent = password.trim()).encode(),
        )
    }

    override suspend fun signOut(session: ServerSession) {
        StalkerClients.forget(session.connection.id)
    }

    override suspend fun libraries(session: ServerSession): List<ServerLibrary> = coroutineScope {
        val client = StalkerClients.forSession(session)
        val vod = async { client.categories("vod") }
        val series = async { runCatching { client.categories("series") }.getOrDefault(emptyList()) }
        vod.await().mapIndexedNotNull { i, c ->
            val id = c["id"].str() ?: return@mapIndexedNotNull null
            ServerLibrary("v:$id", c["title"].str() ?: "Films", ServerMediaKind.MOVIE, selected = i < XtreamProvider.DEFAULT_ROWS)
        } + series.await().mapIndexedNotNull { i, c ->
            val id = c["id"].str() ?: return@mapIndexedNotNull null
            ServerLibrary("s:$id", c["title"].str() ?: "Series", ServerMediaKind.SERIES, selected = i < XtreamProvider.DEFAULT_ROWS)
        }
    }

    private suspend fun portalPage(session: ServerSession, type: String, category: String, page: Int): PortalPage =
        pages.get("${session.connection.id}|$type|$category|$page") {
            StalkerClients.forSession(session).page(type, category, page)
        }

    override suspend fun libraryPage(session: ServerSession, library: ServerLibrary, start: Int, limit: Int): ServerPage<ServerTitle> {
        val type = if (library.id.startsWith("s:")) "series" else "vod"
        val category = library.id.substringAfter(':')
        val first = portalPage(session, type, category, 1)
        val per = first.perPage.coerceAtLeast(1)
        val fromPage = start / per + 1
        val toPage = minOf((start + limit - 1) / per + 1, first.pages)
        val loaded = if (fromPage > toPage) emptyList() else coroutineScope {
            (fromPage..toPage).map { p -> async { if (p == 1) first else portalPage(session, type, category, p) } }.awaitAll()
        }
        val items = loaded.flatMap { it.items }
        val skip = start - (fromPage - 1) * per
        val titles = items.drop(skip.coerceAtLeast(0)).take(limit).mapNotNull { title(session, type, it) }
        return ServerPage(titles.map { it.serverTitle(session.connection.id) }, first.total)
    }

    override suspend fun search(
        session: ServerSession,
        kind: ServerMediaKind,
        libraries: List<ServerLibrary>,
        query: String,
        limit: Int,
    ): List<ServerTitle> {
        val type = if (kind == ServerMediaKind.SERIES) "series" else "vod"
        val client = StalkerClients.forSession(session)
        val found = runCatching { client.page(type, "*", 1, search = query).items }.getOrDefault(emptyList())
            .mapNotNull { title(session, type, it) }
            .filter { kind == ServerMediaKind.MIXED || it.kind == kind }
        return IptvSearch.rank(found, query) { it.name }.ifEmpty { found }.take(limit).map { it.serverTitle(session.connection.id) }
    }

    private fun origin(session: ServerSession): String {
        val p = session.connection.address
        return p.substringBefore("://") + "://" + p.substringAfter("://").substringBefore('/')
    }

    private fun abs(session: ServerSession, url: String?): String? {
        val u = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (u.startsWith("http")) return u
        return origin(session) + (if (u.startsWith("/")) "" else "/") + u
    }

    private fun title(session: ServerSession, type: String, v: JsonObject): IptvTitle? {
        val id = v["id"].str() ?: return null
        val name = v["name"].str() ?: v["o_name"].str() ?: return null
        val isSeries = type == "series" || v["is_series"].int() == 1
        val cmd = v["cmd"].str()
        val itemId = when {
            type == "series" -> "s~$id"
            isSeries -> "vs~$id"
            else -> "m~$id~${b64(cmd ?: "/media/$id.mpg")}"
        }
        val t = IptvTitle(
            id = itemId,
            kind = if (isSeries) ServerMediaKind.SERIES else ServerMediaKind.MOVIE,
            name = IptvNames.cleanTitle(name),
            poster = abs(session, v["screenshot_uri"].str()) ?: abs(session, v["cover_big"].str()),
            plot = v["description"].str(),
            year = v["year"].int()?.takeIf { it > 1900 } ?: yearOf(v["year"].str()),
            rating = v["rating_imdb"].double() ?: v["rating_kinopoisk"].double(),
            genres = XtreamProvider.splitGenres(v["genres_str"].str()),
        )
        IptvMetaStore.remember(session.connection.id, t)
        return t
    }

    override suspend fun details(session: ServerSession, itemId: String): ServerItemDetails {
        val connectionId = session.connection.id
        val base = IptvMetaStore.recall(connectionId, itemId)
            ?: IptvTitle(itemId, if (itemId.startsWith("m~")) ServerMediaKind.MOVIE else ServerMediaKind.SERIES, "Untitled")
        IptvMetaStore.keep(connectionId, base)
        if (base.kind == ServerMediaKind.MOVIE) return ServerItemDetails(base.details(connectionId), base.ids())

        val client = StalkerClients.forSession(session)
        val type = if (itemId.startsWith("s~")) "series" else "vod"
        val movieId = itemId.split('~')[1]
        val seasons = client.page(type, "", 1, movieId = movieId).items
        val videos = mutableListOf<MetaVideo>()
        for ((si, s) in seasons.withIndex()) {
            val seasonNo = Regex("\\d+").find(s["name"].str() ?: "")?.value?.toIntOrNull() ?: (si + 1)
            val numbers = (s["series"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it.int() }.orEmpty()
            val seasonCmd = s["cmd"].str()
            if (numbers.isNotEmpty() && seasonCmd != null) {
                numbers.forEach { n ->
                    videos += MetaVideo(
                        id = ServerItemRef(connectionId, "e~$type~$n~${b64(seasonCmd)}").encode(),
                        title = "Episode $n",
                        season = seasonNo,
                        episode = n,
                        thumbnail = abs(session, s["screenshot_uri"].str()),
                    )
                }
            } else {
                val seasonId = s["id"].str() ?: continue
                runCatching { client.seasonEpisodes(type, movieId, seasonId) }.getOrDefault(emptyList()).forEachIndexed { ei, e ->
                    val cmd = e["cmd"].str() ?: return@forEachIndexed
                    val n = e["series_number"].int() ?: e["episode_number"].int() ?: (ei + 1)
                    videos += MetaVideo(
                        id = ServerItemRef(connectionId, "e~$type~0~${b64(cmd)}").encode(),
                        title = e["name"].str() ?: "Episode $n",
                        season = seasonNo,
                        episode = n,
                        overview = e["description"].str(),
                        thumbnail = abs(session, e["screenshot_uri"].str()),
                    )
                }
            }
        }
        return ServerItemDetails(base.details(connectionId, videos), base.ids())
    }

    override suspend fun candidates(session: ServerSession, itemId: String): List<ServerCandidate> =
        singleCandidate(session.connection.id, itemId, session.connection.name, null)

    override suspend fun preparePlayback(session: ServerSession, request: ServerPlaybackRequest): ServerPlaybackSession {
        val client = StalkerClients.forSession(session)
        val parts = request.target.item.itemId.split('~')
        val url = when (parts.firstOrNull()) {
            "m" -> client.createLink("vod", unb64(parts[2]))
            "e" -> {
                val n = parts[2].toIntOrNull()?.takeIf { it > 0 }
                client.createLink(parts[1], unb64(parts[3]), series = n)
            }
            else -> throw ServerException(ServerFailure.NOT_FOUND)
        }
        return directPlayback(request.target, url, client.playbackHeaders())
    }
}
