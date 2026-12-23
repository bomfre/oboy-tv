package tv.oboy.app.features.iptv

import tv.oboy.app.features.details.MetaDetails
import tv.oboy.app.features.details.MetaVideo
import tv.oboy.app.features.home.MetaPreview
import tv.oboy.app.features.servers.ServerCandidate
import tv.oboy.app.features.servers.ServerItemRef
import tv.oboy.app.features.servers.ServerMediaFacts
import tv.oboy.app.features.servers.ServerMediaKind
import tv.oboy.app.features.servers.ServerPage
import tv.oboy.app.features.servers.ServerPlayMethod
import tv.oboy.app.features.servers.ServerPlaybackSession
import tv.oboy.app.features.servers.ServerPlaybackTarget
import tv.oboy.app.features.servers.ServerSession
import tv.oboy.app.features.servers.ServerTitle
import tv.oboy.app.features.tracking.TrackingExternalIds
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.time.Clock

/** What an IPTV source keeps as its "token": the sign-in details, stored with the app's other secrets. */
@Serializable
internal data class IptvCredentials(
    val username: String = "",
    val password: String = "",
    val mac: String = "",
    val userAgent: String = "",
) {
    fun encode(): String = iptvJson.encodeToString(serializer(), this)

    companion object {
        fun decode(token: String): IptvCredentials =
            runCatching { iptvJson.decodeFromString(serializer(), token) }.getOrDefault(IptvCredentials())
    }
}

internal val ServerSession.iptv: IptvCredentials get() = IptvCredentials.decode(token)

/** A film or show as an IPTV source lists it. */
internal data class IptvTitle(
    val id: String,
    val kind: ServerMediaKind,
    val name: String,
    val poster: String? = null,
    val backdrop: String? = null,
    val plot: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val tmdb: Long? = null,
    val imdb: String? = null,
    val added: Long? = null,
)

internal fun IptvTitle.preview(connectionId: String): MetaPreview = MetaPreview(
    id = ServerItemRef(connectionId, id).encode(),
    type = kind.contentType,
    name = name,
    poster = poster,
    banner = backdrop,
    description = plot,
    releaseInfo = year?.toString(),
    imdbRating = rating?.takeIf { it > 0 }?.let { ((it * 10).toInt() / 10.0).toString() },
    genres = genres,
)

internal fun IptvTitle.serverTitle(connectionId: String): ServerTitle =
    ServerTitle(preview(connectionId), TrackingExternalIds(imdb = imdb, tmdb = tmdb))

internal fun IptvTitle.details(connectionId: String, videos: List<MetaVideo> = emptyList(), runtime: String? = null) =
    MetaDetails(
        id = ServerItemRef(connectionId, id).encode(),
        type = kind.contentType,
        name = name,
        imdbId = imdb,
        poster = poster,
        background = backdrop ?: poster,
        description = plot,
        releaseInfo = year?.toString(),
        imdbRating = rating?.takeIf { it > 0 }?.let { ((it * 10).toInt() / 10.0).toString() },
        runtime = runtime,
        genres = genres,
        videos = videos,
    )

internal fun <T> List<T>.page(start: Int, limit: Int): ServerPage<T> =
    ServerPage(drop(start.coerceAtLeast(0)).take(limit.coerceAtLeast(0)), size)

internal fun singleCandidate(connectionId: String, itemId: String, label: String, container: String?): List<ServerCandidate> =
    listOf(
        ServerCandidate(
            target = ServerPlaybackTarget(ServerItemRef(connectionId, itemId), mediaSourceId = itemId),
            title = label,
            description = container?.uppercase(),
            filename = null,
            sizeBytes = null,
            media = ServerMediaFacts(resolution = ServerMediaFacts.lines(label)),
        ),
    )

internal fun directPlayback(
    target: ServerPlaybackTarget,
    url: String,
    headers: Map<String, String> = emptyMap(),
) = ServerPlaybackSession(
    target = target,
    mediaSourceId = target.mediaSourceId ?: target.item.itemId,
    url = url,
    headers = headers,
    subtitles = emptyList(),
    playSessionId = null,
    playMethod = ServerPlayMethod.DIRECT_PLAY,
)

/** A small time-limited cache, one load at a time per key, so pages of one category share one download. */
internal class IptvCache<T>(private val ttlMs: Long = 15 * 60_000L) {
    private val mutex = Mutex()
    private val entries = mutableMapOf<String, Pair<Long, T>>()
    private val locks = mutableMapOf<String, Mutex>()

    suspend fun get(key: String, load: suspend () -> T): T {
        val lock = mutex.withLock {
            val now = Clock.System.now().toEpochMilliseconds()
            entries[key]?.let { (at, value) -> if (now - at < ttlMs) return value }
            locks.getOrPut(key) { Mutex() }
        }
        return lock.withLock {
            mutex.withLock { entries[key] }?.let { (at, value) ->
                if (Clock.System.now().toEpochMilliseconds() - at < ttlMs) return@withLock value
            }
            val value = load()
            mutex.withLock { entries[key] = Clock.System.now().toEpochMilliseconds() to value }
            value
        }
    }

    suspend fun clear(prefix: String) = mutex.withLock { entries.keys.removeAll { it.startsWith(prefix) } }
}

internal fun normalizeBaseUrl(address: String): String? {
    var a = address.trim().trimEnd('/')
    if (a.isEmpty()) return null
    if (!a.startsWith("http://", true) && !a.startsWith("https://", true)) a = "http://$a"
    return a
}

internal fun hostOf(url: String): String =
    url.substringAfter("://").substringBefore('/').substringBefore('?')
