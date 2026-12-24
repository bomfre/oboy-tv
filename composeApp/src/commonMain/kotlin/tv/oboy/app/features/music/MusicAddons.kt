package tv.oboy.app.features.music

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import tv.oboy.app.features.servers.ServerStorage

/** The installed music addons, in the order they are asked for a song. */
object MusicAddons {
    internal const val STORAGE_KEY = "music.addons"
    private const val ADDON_TIMEOUT_MS = 20_000L
    private val serializer = ListSerializer(MusicAddon.serializer())
    private val _addons = MutableStateFlow(load())
    val addons: StateFlow<List<MusicAddon>> = _addons.asStateFlow()

    private fun load(): List<MusicAddon> = ServerStorage.read(STORAGE_KEY)
        ?.let { runCatching { musicJson.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

    fun reload() { _addons.value = load() }

    private fun change(transform: (List<MusicAddon>) -> List<MusicAddon>) {
        _addons.update(transform)
        ServerStorage.write(STORAGE_KEY, musicJson.encodeToString(serializer, _addons.value))
    }

    internal fun enabled(): List<MusicAddon> = _addons.value.filter { it.enabled }
    internal fun forSource(source: String): MusicAddon? = _addons.value.firstOrNull { it.source == source }

    /**
     * Adds the addon at [rawUrl]. Null means the link isn't a music addon, so it can be tried as a
     * film addon; a music addon that can't be used gives a failure saying why.
     */
    suspend fun addIfMusic(rawUrl: String): Result<MusicAddon>? {
        val base = MusicAddonProtocol.normalizeBase(rawUrl)
        val manifest = try {
            withTimeoutOrNull(ADDON_TIMEOUT_MS) { MusicAddonProtocol.getJson(MusicAddonProtocol.manifestUrl(base)) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        if (!MusicAddonProtocol.isMusicManifest(manifest)) return null
        if (_addons.value.any { it.url == base }) return Result.failure(MusicAddonException("This music addon is already added."))
        return runCatching { MusicAddonProtocol.parseManifest(base, manifest) }
            .onSuccess { addon -> change { it + addon } }
    }

    /** Reads the manifest again, so new catalogues and settings show up. */
    suspend fun refresh(url: String): Result<MusicAddon> = attempt {
        val manifest = withTimeoutOrNull(ADDON_TIMEOUT_MS) { MusicAddonProtocol.getJson(MusicAddonProtocol.manifestUrl(url)) }
            ?: throw MusicAddonException("The addon didn't answer.")
        val fresh = MusicAddonProtocol.parseManifest(url, manifest, _addons.value.firstOrNull { it.url == url })
        change { list -> list.map { if (it.url == url) fresh else it } }
        fresh
    }

    fun remove(url: String) = change { list -> list.filterNot { it.url == url } }
    fun setEnabled(url: String, enabled: Boolean) = change { list -> list.map { if (it.url == url) it.copy(enabled = enabled) else it } }
    fun setQuality(url: String, value: String?) = change { list -> list.map { if (it.url == url) it.copy(pickedQuality = value) else it } }

    fun move(url: String, by: Int) = change { list ->
        val from = list.indexOfFirst { it.url == url }
        val to = from + by
        if (from < 0 || to !in list.indices) list else list.toMutableList().also { it.add(to, it.removeAt(from)) }
    }

    private fun params(addon: MusicAddon) = MusicAddonProtocol.params(addon, MusicPreferences.settings.value.quality)

    internal suspend fun search(addon: MusicAddon, query: String, title: String = "", artist: String = ""): List<MusicSection> {
        val extra = buildMap {
            put("q", query)
            if (title.isNotEmpty()) put("title", title)
            if (artist.isNotEmpty()) put("artist", artist)
        }
        val root = MusicAddonProtocol.getJson(musicUrl(addon.url, listOf("search"), params(addon) + extra)) ?: return emptyList()
        fun items(key: String, kind: MusicItemKind) = root.list(key).mapNotNull { MusicAddonProtocol.item(addon.source, kind, it) }
        val name = addon.name
        return listOf(
            MusicSection("${addon.source}:tracks", "Songs from $name", tracks = root.list("tracks").mapNotNull { MusicAddonProtocol.track(addon.source, it) }),
            MusicSection("${addon.source}:artists", "Artists from $name", items = items("artists", MusicItemKind.ARTIST)),
            MusicSection("${addon.source}:albums", "Albums from $name", items = items("albums", MusicItemKind.ALBUM)),
            MusicSection("${addon.source}:playlists", "Playlists from $name", items = items("playlists", MusicItemKind.PLAYLIST)),
        ).filterNot { it.isEmpty }
    }

    /** The rows an addon offers for the Music page. */
    internal suspend fun catalog(addon: MusicAddon, catalog: MusicAddonCatalog): MusicSection? {
        val root = MusicAddonProtocol.getJson(musicUrl(addon.url, listOf("catalog", catalog.id), params(addon) + ("skip" to "0"))) ?: return null
        val rows = root.list("items")
        val tracks = rows.filter { MusicAddonProtocol.kindOf(it.text("type") ?: catalog.type) == null }
            .mapNotNull { MusicAddonProtocol.track(addon.source, it) }
        val items = rows.mapNotNull { o ->
            MusicAddonProtocol.kindOf(o.text("type") ?: catalog.type)?.let { MusicAddonProtocol.item(addon.source, it, o) }
        }
        return MusicSection("${addon.source}:catalog:${catalog.id}", catalog.name, tracks, items).takeUnless { it.isEmpty }
    }

    internal suspend fun page(item: MusicItem): MusicPageContent {
        val addon = forSource(item.source) ?: throw MusicAddonException("The addon this came from was removed.")
        val path = item.kind.name.lowercase()
        val root = MusicAddonProtocol.getJson(musicUrl(addon.url, listOf(path, item.id), params(addon)))
            ?: throw MusicAddonException("${addon.name} doesn't have this any more.")
        val full = MusicAddonProtocol.item(addon.source, item.kind, root)?.let {
            it.copy(artwork = it.artwork ?: item.artwork, subtitle = it.subtitle.ifEmpty { item.subtitle })
        } ?: item
        val rows = root.list("tracks").ifEmpty { root.list("topTracks") }
        val albums = root.list("albums").mapNotNull { MusicAddonProtocol.item(addon.source, MusicItemKind.ALBUM, it) }
        return MusicPageContent(
            item = full,
            tracks = rows.mapNotNull { o ->
                val t = MusicAddonProtocol.track(addon.source, o, full.takeIf { item.kind == MusicItemKind.ALBUM }) ?: return@mapNotNull null
                if (item.kind == MusicItemKind.ARTIST && t.artist.isEmpty()) t.copy(artist = full.title) else t
            },
            sections = listOf(MusicSection("albums", "Albums", items = albums)).filterNot { it.isEmpty },
        )
    }

    /**
     * Finds a playable link for [track]: from the addon it belongs to, else from each enabled addon
     * in order. [skip] holds the addons whose link already failed for this song.
     */
    internal suspend fun resolve(track: MusicTrack, skip: Set<String> = emptySet()): MusicStream? {
        val own = forSource(track.source)
        val order = listOfNotNull(own) + enabled().filter { it.source != own?.source }
        for (addon in order) {
            if (addon.source in skip) continue
            val stream = attempt {
                withTimeoutOrNull(ADDON_TIMEOUT_MS) {
                    val match = if (addon.source == track.source) track else find(addon, track)
                    match?.let { stream(addon, it) }
                }
            }.getOrNull()
            if (stream != null) return stream
        }
        return null
    }

    private suspend fun find(addon: MusicAddon, track: MusicTrack): MusicTrack? {
        if (addon.has("resolve")) {
            val request = buildMap {
                track.isrc?.let { put("isrc", it) }
                put("title", track.title)
                put("artist", track.artist)
                if (track.durationSec > 0) put("durationMs", (track.durationSec * 1000L).toString())
            }
            attempt { MusicAddonProtocol.getJson(musicUrl(addon.url, listOf("resolve"), params(addon) + request)) }
                .getOrNull()?.let { MusicAddonProtocol.track(addon.source, it.obj("item") ?: it) }
                ?.let { return it }
        }
        val query = "${MusicMatcher.baseTitle(track.title)} ${track.artist}".trim()
        val found = search(addon, query, track.title, track.artist).flatMap { it.tracks }
        return MusicMatcher.best(track, found)
    }

    private suspend fun stream(addon: MusicAddon, track: MusicTrack): MusicStream? {
        track.streamUrl?.let { return MusicStream(url = it, sourceName = addon.name, addonId = addon.source) }
        val root = MusicAddonProtocol.getJson(musicUrl(addon.url, listOf("stream", track.id), params(addon))) ?: return null
        return MusicAddonProtocol.stream(addon, root)
    }
}

/** [runCatching] that lets a cancelled job stay cancelled. */
internal suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}
