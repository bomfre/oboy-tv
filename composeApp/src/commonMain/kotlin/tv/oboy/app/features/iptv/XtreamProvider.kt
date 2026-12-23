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
import tv.oboy.app.features.tracking.TrackingExternalIds
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Xtream Codes API ("player_api.php"). */
internal class XtreamClient(val base: String, val username: String, val password: String) {
    internal fun api(action: String?, extra: Map<String, String> = emptyMap()): String = buildString {
        append(base).append("/player_api.php?username=").append(username.encodeURLParameter())
        append("&password=").append(password.encodeURLParameter())
        if (action != null) append("&action=").append(action)
        extra.forEach { (k, v) -> append('&').append(k).append('=').append(v.encodeURLParameter()) }
    }

    suspend fun account(): JsonElement = IptvHttp.getJson(api(null))
    suspend fun vodCategories() = IptvHttp.getJson(api("get_vod_categories")).objects()
    suspend fun seriesCategories() = IptvHttp.getJson(api("get_series_categories")).objects()
    suspend fun liveCategories() = IptvHttp.getJson(api("get_live_categories")).objects()
    suspend fun vod(categoryId: String? = null) =
        IptvHttp.getJson(api("get_vod_streams", categoryId?.let { mapOf("category_id" to it) } ?: emptyMap())).objects()
    suspend fun series(categoryId: String? = null) =
        IptvHttp.getJson(api("get_series", categoryId?.let { mapOf("category_id" to it) } ?: emptyMap())).objects()
    suspend fun live(categoryId: String? = null) =
        IptvHttp.getJson(api("get_live_streams", categoryId?.let { mapOf("category_id" to it) } ?: emptyMap())).objects()
    suspend fun vodInfo(id: String) = IptvHttp.getJson(api("get_vod_info", mapOf("vod_id" to id)))
    suspend fun seriesInfo(id: String) = IptvHttp.getJson(api("get_series_info", mapOf("series_id" to id)))
    suspend fun shortEpg(streamId: String, limit: Int = 4) =
        IptvHttp.getJson(api("get_short_epg", mapOf("stream_id" to streamId, "limit" to "$limit")))

    fun xmltvUrl() = "$base/xmltv.php?username=${username.encodeURLParameter()}&password=${password.encodeURLParameter()}"
    fun movieUrl(id: String, ext: String) = "$base/movie/$username/$password/$id.$ext"
    fun episodeUrl(id: String, ext: String) = "$base/series/$username/$password/$id.$ext"
    fun liveUrl(id: String, ext: String = "ts") = "$base/live/$username/$password/$id.$ext"
    fun catchupUrl(id: String, startUtc: String, minutes: Int) =
        "$base/timeshift/$username/$password/$minutes/$startUtc/$id.ts"
}

internal fun ServerSession.xtream() = XtreamClient(connection.address, iptv.username, iptv.password)

internal class XtreamProvider : ServerProvider {
    override val id: String = "xtream"
    override val displayName: String = "Xtream Codes"
    override val capabilities: Set<ServerCapability> = setOf(ServerCapability.SEARCH)
    override val minimumVersion: String = "1"
    override val signInFields = tv.oboy.app.features.servers.ServerSignInFields(
        address = "Server address", addressHint = "http://example.com:8080",
        username = "Username", usernameRequired = true, password = "Password",
    )

    private val lists = IptvCache<List<IptvTitle>>()

    override suspend fun signIn(address: String, username: String, password: String): ServerSignIn {
        val base = normalizeBaseUrl(address)?.removeSuffix("/player_api.php") ?: throw ServerException(ServerFailure.NOT_FOUND)
        val info = XtreamClient(base, username.trim(), password).account()
        val user = info["user_info"]
        if (user == null || user["auth"].int() == 0) throw ServerException(ServerFailure.AUTH_REQUIRED)
        val status = user["status"].str()
        if (status != null && !status.equals("Active", true)) {
            throw ServerException(ServerFailure.FORBIDDEN, "Account $status")
        }
        return ServerSignIn(
            address = base,
            serverName = info["server_info"]["url"].str() ?: hostOf(base),
            serverId = hostOf(base),
            userId = username.trim(),
            userName = username.trim(),
            token = IptvCredentials(username = username.trim(), password = password).encode(),
        )
    }

    override suspend fun libraries(session: ServerSession): List<ServerLibrary> {
        val x = session.xtream()
        val vod = runCatching { x.vodCategories() }.getOrDefault(emptyList())
        val series = runCatching { x.seriesCategories() }.getOrDefault(emptyList())
        return vod.mapIndexedNotNull { i, c ->
            val id = c["category_id"].str() ?: return@mapIndexedNotNull null
            ServerLibrary("v:$id", c["category_name"].str() ?: "Films", ServerMediaKind.MOVIE, selected = i < DEFAULT_ROWS)
        } + series.mapIndexedNotNull { i, c ->
            val id = c["category_id"].str() ?: return@mapIndexedNotNull null
            ServerLibrary("s:$id", c["category_name"].str() ?: "Series", ServerMediaKind.SERIES, selected = i < DEFAULT_ROWS)
        }
    }

    private suspend fun titles(session: ServerSession, libraryId: String?): List<IptvTitle> {
        val key = "${session.connection.id}|${libraryId ?: "all"}"
        return lists.get(key) {
            val x = session.xtream()
            when {
                libraryId == null -> x.vod().mapNotNull(::movie) + x.series().mapNotNull(::show)
                libraryId.startsWith("v:") -> x.vod(libraryId.removePrefix("v:")).mapNotNull(::movie)
                libraryId.startsWith("s:") -> x.series(libraryId.removePrefix("s:")).mapNotNull(::show)
                else -> emptyList()
            }
        }
    }

    override suspend fun libraryPage(session: ServerSession, library: ServerLibrary, start: Int, limit: Int): ServerPage<ServerTitle> {
        val all = titles(session, library.id)
        val page = all.page(start, limit)
        return ServerPage(page.items.map { it.serverTitle(session.connection.id) }, page.totalCount)
    }

    override suspend fun search(
        session: ServerSession,
        kind: ServerMediaKind,
        libraries: List<ServerLibrary>,
        query: String,
        limit: Int,
    ): List<ServerTitle> {
        val all = titles(session, null).filter { it.kind == kind || kind == ServerMediaKind.MIXED }
        return IptvSearch.rank(all, query, { it.name }).take(limit).map { it.serverTitle(session.connection.id) }
    }

    override suspend fun details(session: ServerSession, itemId: String): ServerItemDetails {
        val x = session.xtream()
        val connectionId = session.connection.id
        return when {
            itemId.startsWith("m:") -> {
                val (id, ext) = itemId.removePrefix("m:").split(':', limit = 2).let { it[0] to (it.getOrNull(1) ?: "mp4") }
                val info = runCatching { x.vodInfo(id) }.getOrNull()
                val i = info["info"]
                val base = (info["movie_data"] as? JsonObject)?.let(::movie) ?: IptvTitle("m:$id:$ext", ServerMediaKind.MOVIE, i["name"].str() ?: "Film")
                val title = base.copy(
                    id = "m:$id:$ext",
                    name = i["name"].str() ?: base.name,
                    plot = i["plot"].str() ?: i["description"].str() ?: base.plot,
                    backdrop = backdrop(i["backdrop_path"]) ?: base.backdrop,
                    poster = i["movie_image"].str() ?: i["cover_big"].str() ?: base.poster,
                    year = yearOf(i["releasedate"].str() ?: i["release_date"].str()) ?: base.year,
                    rating = i["rating"].double() ?: base.rating,
                    genres = splitGenres(i["genre"].str()).ifEmpty { base.genres },
                    tmdb = i["tmdb_id"].long() ?: base.tmdb,
                )
                ServerItemDetails(title.details(connectionId, runtime = i["duration"].str()), title.ids())
            }
            itemId.startsWith("s:") -> {
                val id = itemId.removePrefix("s:")
                val info = x.seriesInfo(id)
                val i = info["info"]
                val title = (i as? JsonObject)?.let(::show)?.copy(id = itemId)
                    ?: IptvTitle(itemId, ServerMediaKind.SERIES, "Series")
                val videos = mutableListOf<MetaVideo>()
                val episodes = info["episodes"]
                (episodes as? JsonObject)?.forEach { (season, list) ->
                    list.objects().forEach { e -> episodeVideo(connectionId, season.toIntOrNull(), e)?.let(videos::add) }
                }
                if (videos.isEmpty()) episodes.objects().forEach { e -> episodeVideo(connectionId, e["season"].int(), e)?.let(videos::add) }
                videos.sortWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 }))
                ServerItemDetails(title.details(connectionId, videos), title.ids())
            }
            else -> throw ServerException(ServerFailure.NOT_FOUND)
        }
    }

    private fun episodeVideo(connectionId: String, season: Int?, e: JsonObject): MetaVideo? {
        val id = e["id"].str() ?: return null
        val ext = e["container_extension"].str() ?: "mp4"
        val info = e["info"]
        return MetaVideo(
            id = ServerItemRef(connectionId, "e:$id:$ext").encode(),
            title = e["title"].str() ?: "Episode ${e["episode_num"].int() ?: ""}".trim(),
            released = info["releasedate"].str() ?: info["air_date"].str(),
            thumbnail = info["movie_image"].str(),
            season = e["season"].int() ?: season,
            episode = e["episode_num"].int(),
            overview = info["plot"].str(),
            runtime = info["duration_secs"].int()?.div(60),
            rating = info["rating"].double(),
        )
    }

    override suspend fun candidates(session: ServerSession, itemId: String): List<ServerCandidate> {
        val ext = itemId.substringAfterLast(':', "mp4")
        return singleCandidate(session.connection.id, itemId, session.connection.name, ext)
    }

    override suspend fun preparePlayback(session: ServerSession, request: ServerPlaybackRequest): ServerPlaybackSession {
        val itemId = request.target.item.itemId
        val x = session.xtream()
        val parts = itemId.split(':')
        val url = when (parts.firstOrNull()) {
            "m" -> x.movieUrl(parts[1], parts.getOrNull(2) ?: "mp4")
            "e" -> x.episodeUrl(parts[1], parts.getOrNull(2) ?: "mp4")
            else -> throw ServerException(ServerFailure.NOT_FOUND)
        }
        return directPlayback(request.target, url)
    }

    companion object {
        const val DEFAULT_ROWS = 6

        fun movie(o: JsonObject): IptvTitle? {
            val id = o["stream_id"].str() ?: return null
            val ext = o["container_extension"].str() ?: "mp4"
            val name = o["name"].str() ?: o["title"].str() ?: return null
            return IptvTitle(
                id = "m:$id:$ext",
                kind = ServerMediaKind.MOVIE,
                name = IptvNames.cleanTitle(name),
                poster = o["stream_icon"].str() ?: o["cover"].str(),
                year = o["year"].int() ?: yearOf(name),
                rating = o["rating"].double(),
                tmdb = o["tmdb"].long() ?: o["tmdb_id"].long(),
                added = o["added"].long(),
            )
        }

        fun show(o: JsonObject): IptvTitle? {
            val id = o["series_id"].str()
            val name = o["name"].str() ?: o["title"].str() ?: return null
            return IptvTitle(
                id = "s:${id ?: name}",
                kind = ServerMediaKind.SERIES,
                name = IptvNames.cleanTitle(name),
                poster = o["cover"].str(),
                backdrop = backdrop(o["backdrop_path"]),
                plot = o["plot"].str(),
                year = yearOf(o["releaseDate"].str() ?: o["release_date"].str() ?: o["year"].str()),
                rating = o["rating"].double(),
                genres = splitGenres(o["genre"].str()),
                tmdb = o["tmdb"].long() ?: o["tmdb_id"].long(),
            )
        }

        private fun backdrop(v: JsonElement?): String? =
            if (v is kotlinx.serialization.json.JsonArray) v.firstOrNull().str() else v.str()

        fun splitGenres(text: String?): List<String> =
            text?.split(',', '/', '|')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    }
}

internal fun IptvTitle.ids() = TrackingExternalIds(imdb = imdb, tmdb = tmdb)
