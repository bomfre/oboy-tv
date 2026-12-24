package tv.oboy.app.features.music

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import tv.oboy.app.features.addons.httpRequestRaw

/**
 * The built-in catalogue: charts, albums, artists and search from Deezer's public listing, which
 * needs no account. It gives names, pictures and 30-second samples; full songs come from music addons.
 */
internal object MusicCatalogue {
    private const val BASE = "https://api.deezer.com"

    private suspend fun get(vararg path: String, params: Map<String, String> = emptyMap()): JsonObject {
        val response = httpRequestRaw(
            method = "GET", url = musicUrl(BASE, path.toList(), params),
            headers = mapOf("Accept" to "application/json"), body = "", maxResponseBodyBytes = 4 * 1024 * 1024,
        )
        val root = runCatching { musicJson.parseToJsonElement(response.body) }.getOrNull() as? JsonObject
        if (response.status !in 200..299 || root == null) throw MusicAddonException("The music catalogue didn't answer (${response.status}).")
        root.obj("error")?.let { throw MusicAddonException(it.text("message") ?: "The music catalogue answered with an error.") }
        return root
    }

    fun track(o: JsonObject, album: MusicItem? = null): MusicTrack? {
        val id = o.text("id") ?: return null
        return MusicTrack(
            source = CATALOGUE_SOURCE,
            id = id,
            title = o.text("title") ?: return null,
            artist = o.obj("artist")?.text("name") ?: album?.subtitle.orEmpty(),
            album = o.obj("album")?.text("title") ?: album?.title.orEmpty(),
            durationSec = o.number("duration")?.toInt() ?: 0,
            artwork = o.obj("album")?.text("cover_big", "cover_medium") ?: album?.artwork,
            isrc = o.text("isrc"),
            artistId = o.obj("artist")?.text("id"),
            previewUrl = o.text("preview"),
        )
    }

    fun album(o: JsonObject, artist: String = ""): MusicItem? = MusicItem(
        kind = MusicItemKind.ALBUM, source = CATALOGUE_SOURCE,
        id = o.text("id") ?: return null, title = o.text("title") ?: return null,
        subtitle = o.obj("artist")?.text("name") ?: artist.ifEmpty { o.text("release_date")?.take(4).orEmpty() },
        artwork = o.text("cover_big", "cover_medium"),
    )

    fun artist(o: JsonObject): MusicItem? = MusicItem(
        kind = MusicItemKind.ARTIST, source = CATALOGUE_SOURCE,
        id = o.text("id") ?: return null, title = o.text("name") ?: return null,
        artwork = o.text("picture_big", "picture_medium"),
    )

    fun playlist(o: JsonObject): MusicItem? = MusicItem(
        kind = MusicItemKind.PLAYLIST, source = CATALOGUE_SOURCE,
        id = o.text("id") ?: return null, title = o.text("title") ?: return null,
        subtitle = o.text("nb_tracks")?.let { "$it songs" }.orEmpty(),
        artwork = o.text("picture_big", "picture_medium"),
    )

    /** The chart rows, for everything ([genreId] 0) or one genre. */
    suspend fun charts(genreId: String = "0"): List<MusicSection> = coroutineScope {
        val limit = mapOf("limit" to "50")
        val tracks = async { get("chart", genreId, "tracks", params = limit).list("data").mapNotNull { track(it) } }
        val albums = async { runCatching { get("chart", genreId, "albums", params = limit).list("data").mapNotNull { album(it) } }.getOrDefault(emptyList()) }
        val artists = async { runCatching { get("chart", genreId, "artists", params = limit).list("data").mapNotNull(::artist) }.getOrDefault(emptyList()) }
        val playlists = async { runCatching { get("chart", genreId, "playlists", params = limit).list("data").mapNotNull(::playlist) }.getOrDefault(emptyList()) }
        listOf(
            MusicSection("chart:tracks", "Top songs", tracks = tracks.await()),
            MusicSection("chart:albums", "Top albums", items = albums.await()),
            MusicSection("chart:artists", "Popular artists", items = artists.await()),
            MusicSection("chart:playlists", "Playlists", items = playlists.await()),
        ).filterNot { it.isEmpty }
    }

    suspend fun genres(): MusicSection = MusicSection(
        "genres", "Genres",
        items = get("genre").list("data").mapNotNull { o ->
            val id = o.text("id")?.takeIf { it != "0" } ?: return@mapNotNull null
            MusicItem(MusicItemKind.GENRE, CATALOGUE_SOURCE, id, o.text("name") ?: return@mapNotNull null, artwork = o.text("picture_medium"))
        },
    )

    suspend fun search(query: String): List<MusicSection> = coroutineScope {
        val params = mapOf("q" to query, "limit" to "25")
        val tracks = async { get("search", "track", params = params).list("data").mapNotNull { track(it) } }
        val albums = async { runCatching { get("search", "album", params = params).list("data").mapNotNull { album(it) } }.getOrDefault(emptyList()) }
        val artists = async { runCatching { get("search", "artist", params = params).list("data").mapNotNull(::artist) }.getOrDefault(emptyList()) }
        val playlists = async { runCatching { get("search", "playlist", params = params).list("data").mapNotNull(::playlist) }.getOrDefault(emptyList()) }
        listOf(
            MusicSection("search:tracks", "Songs", tracks = tracks.await()),
            MusicSection("search:artists", "Artists", items = artists.await()),
            MusicSection("search:albums", "Albums", items = albums.await()),
            MusicSection("search:playlists", "Playlists", items = playlists.await()),
        ).filterNot { it.isEmpty }
    }

    suspend fun page(item: MusicItem): MusicPageContent = when (item.kind) {
        MusicItemKind.ALBUM -> {
            val o = get("album", item.id)
            val full = album(o) ?: item
            MusicPageContent(full, tracks = o.obj("tracks")?.list("data").orEmpty().mapNotNull { track(it, full) })
        }
        MusicItemKind.PLAYLIST -> {
            val o = get("playlist", item.id)
            MusicPageContent(playlist(o) ?: item, tracks = o.obj("tracks")?.list("data").orEmpty().mapNotNull { track(it) })
        }
        MusicItemKind.ARTIST -> coroutineScope {
            val top = async { get("artist", item.id, "top", params = mapOf("limit" to "50")).list("data").mapNotNull { track(it) } }
            val albums = async {
                runCatching { get("artist", item.id, "albums", params = mapOf("limit" to "50")).list("data").mapNotNull { album(it) } }.getOrDefault(emptyList())
            }
            val full = if (item.artwork == null) runCatching { artist(get("artist", item.id)) }.getOrNull() ?: item else item
            MusicPageContent(full, top.await(), listOf(MusicSection("albums", "Albums", items = albums.await())).filterNot { it.isEmpty })
        }
        MusicItemKind.GENRE -> {
            val sections = charts(item.id)
            MusicPageContent(item, sections.firstOrNull()?.tracks.orEmpty(), sections.filter { it.tracks.isEmpty() })
        }
    }

    /** Songs that go with [track], for when the queue runs out. */
    suspend fun similar(track: MusicTrack): List<MusicTrack> {
        val artistId = track.artistId
            ?: get("search", "artist", params = mapOf("q" to track.artist, "limit" to "1")).list("data").firstOrNull()?.text("id")
            ?: return emptyList()
        return get("artist", artistId, "radio", params = mapOf("limit" to "25")).list("data").mapNotNull { track(it) }
    }

    /** A fresh sample link: saved songs don't keep theirs because it expires. */
    suspend fun preview(track: MusicTrack): String? {
        if (track.source != CATALOGUE_SOURCE) return null
        return get("track", track.id).text("preview")
    }
}
