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

    internal suspend fun search(addon: MusicAddon, query: String): List<MusicSection> {
        val root = MusicAddonProtocol.getJson(musicUrl(addon.url, listOf("search"), params(addon) + ("q" to query))) ?: return emptyList()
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
     * Finds a playable link for [track] by asking the addons in the order of [musicAddonOrder].
     * [failedLinks] counts the links of an addon that didn't play for this song: after one, a lower quality
     * is asked for, and after two the addon is passed over. [patient] gives addons that didn't answer a
     * second, longer chance, since a small server can need most of a minute to wake up. With [toKeep] the
     * link is for a download, so addons that only allow listening aren't asked.
     */
    internal suspend fun lookUp(
        track: MusicTrack,
        failedLinks: Map<String, Int> = emptyMap(),
        patient: Boolean = true,
        toKeep: Boolean = false,
    ): MusicLookup {
        val problems = linkedMapOf<String, String>()
        suspend fun ask(addon: MusicAddon, timeoutMs: Long): MusicStream? {
            val answer = attempt {
                withTimeoutOrNull(timeoutMs) { Answer(ask(addon, track, failedLinks[addon.source] ?: 0)) }
                    ?: throw MusicAddonException("It didn't answer in time.", status = null)
            }
            answer.getOrNull()?.stream?.let { return it }
            problems[addon.name] = when (val error = answer.exceptionOrNull()) {
                null -> MISSING
                is MusicAddonException -> error.message.orEmpty()
                else -> "It couldn't be reached."
            }
            return null
        }
        val (order, listenOnly) = musicAddonOrder(track, _addons.value, MusicPreferences.settings.value.strictAddonOrder)
            .partition { !toKeep || it.allowsDownloads }
        listenOnly.forEach { problems[it.name] = "It doesn't allow downloads." }
        val (usable, spent) = order.partition { (failedLinks[it.source] ?: 0) < 2 }
        spent.forEach { problems[it.name] = "It has the song, but its link doesn't play." }
        for (addon in usable) ask(addon, ADDON_TIMEOUT_MS)?.let { return MusicLookup(it) }
        if (patient) {
            for (addon in usable.filter { problems[it.name] !in setOf(MISSING, NOT_LOSSLESS) }) ask(addon, SLOW_ADDON_TIMEOUT_MS)?.let { return MusicLookup(it) }
        }
        return MusicLookup(null, problems)
    }

    /** Lets "answered, but has nothing" be told apart from "didn't answer". */
    private class Answer(val stream: MusicStream?)

    private suspend fun ask(addon: MusicAddon, track: MusicTrack, failedLinks: Int): MusicStream? {
        val qualities = MusicAddonProtocol.qualities(addon, MusicPreferences.settings.value.quality)
        val losslessOnly = addon.pickedQuality == null && MusicPreferences.settings.value.quality == MusicQuality.LOSSLESS_ONLY
        var problem: Exception? = null
        var match = track.takeIf { it.source == addon.source }
        for ((index, quality) in qualities.drop(failedLinks.coerceAtMost(qualities.lastIndex)).withIndex()) {
            // Only an addon that offers qualities can have a different list of songs for each.
            if (match == null && (index == 0 || addon.qualityOptions.isNotEmpty())) match = find(addon, track, quality)
            val found = match ?: continue
            try {
                val stream = stream(addon, found, quality, freshLink = failedLinks > 0) ?: continue
                if (losslessOnly && stream.lossless == false) throw MusicAddonException(NOT_LOSSLESS)
                return stream
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = e
            }
        }
        problem?.let { throw it }
        return null
    }

    /** What each song is called on each addon, so that playing it again doesn't search again. */
    private val matches = linkedMapOf<String, MusicTrack>()

    private suspend fun find(addon: MusicAddon, track: MusicTrack, quality: String): MusicTrack? {
        val key = "${addon.source}|${track.key}"
        matches[key]?.let { return it }
        return search(addon, track, addon.defaults + ("quality" to quality))?.also {
            if (matches.size >= MAX_MATCHES) matches.remove(matches.keys.first())
            matches[key] = it.copy(streamUrl = null)
        }
    }

    private suspend fun search(addon: MusicAddon, track: MusicTrack, params: Map<String, String>): MusicTrack? {
        if (addon.has("isrc") && track.isrc != null) {
            attempt { MusicAddonProtocol.getJson(musicUrl(addon.url, listOf("resolve-isrc"), params + ("isrc" to track.isrc))) }
                .getOrNull()?.text("trackId", "id")?.let { return track.copy(source = addon.source, id = it, streamUrl = null) }
        }
        if (addon.has("resolve")) {
            val request = buildMap {
                track.isrc?.let { put("isrc", it) }
                put("title", track.title)
                put("artist", track.artist)
                if (track.durationSec > 0) put("durationMs", (track.durationSec * 1000L).toString())
            }
            attempt { MusicAddonProtocol.getJson(musicUrl(addon.url, listOf("resolve"), params + request)) }
                .getOrNull()?.let { MusicAddonProtocol.track(addon.source, it.obj("item") ?: it) }
                ?.let { return it }
        }
        val title = MusicMatcher.searchTitle(track.title)
        // The title alone finds songs whose artist is written differently there; the match is still checked.
        for (query in listOf("$title ${track.artist}".trim(), title).distinct()) {
            val extra = mapOf("q" to query, "title" to track.title, "artist" to track.artist)
            val root = MusicAddonProtocol.getJsonPatiently(musicUrl(addon.url, listOf("search"), params + extra)) ?: continue
            MusicMatcher.best(track, root.list("tracks").mapNotNull { MusicAddonProtocol.track(addon.source, it) })?.let { return it }
        }
        return null
    }

    private suspend fun stream(addon: MusicAddon, track: MusicTrack, quality: String, freshLink: Boolean): MusicStream? {
        if (!freshLink) track.streamUrl?.let { return MusicStream(url = it, sourceName = addon.name, addonId = addon.source) }
        val root = MusicAddonProtocol.getJsonPatiently(musicUrl(addon.url, listOf("stream", track.id), addon.defaults + ("quality" to quality)))
            ?: return null
        return MusicAddonProtocol.stream(addon, root)
    }

    private const val MISSING = "It doesn't have this song."
    private const val NOT_LOSSLESS = "It has this song, but not in lossless."
    private const val MAX_MATCHES = 300
    private const val SLOW_ADDON_TIMEOUT_MS = 45_000L
}

/** A link for a song, or for each addon by name why there is none. */
internal data class MusicLookup(val stream: MusicStream?, val problems: Map<String, String> = emptyMap())

/**
 * The addons to ask for [track], first choice first. With [strict] off, the addon the song was found in goes
 * before the others. When that addon is switched off it is still the last resort: only it knows the song by id.
 */
internal fun musicAddonOrder(track: MusicTrack, addons: List<MusicAddon>, strict: Boolean): List<MusicAddon> {
    val own = addons.firstOrNull { it.source == track.source }
    val on = addons.filter { it.enabled }
    return when {
        own == null -> on
        !own.enabled -> on + own
        strict -> on
        else -> listOf(own) + (on - own)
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
