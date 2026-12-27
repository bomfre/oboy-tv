package tv.oboy.app.features.iptv

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import tv.oboy.app.features.addons.AddonCatalog
import tv.oboy.app.features.addons.AddonManifest
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.addons.ManagedAddon
import tv.oboy.app.features.addons.buildAddonResourceUrl
import tv.oboy.app.features.addons.fetchAddonResponseText
import tv.oboy.app.features.addons.requiredExtraNames
import tv.oboy.app.features.addons.requiresExtra
import tv.oboy.app.features.addons.supportsResource
import tv.oboy.app.features.catalog.buildCatalogUrl
import tv.oboy.app.features.catalog.supportsPagination
import tv.oboy.app.features.streams.StreamItem
import tv.oboy.app.features.streams.StreamParser
import tv.oboy.app.features.streams.YouTubeStreamResolver

const val ADDON_LIVE_PROVIDER = "addon"
private const val ID_PREFIX = "addon:"

/** Live channels and live events from installed addons, as one more kind of Live TV source. */
internal object AddonLiveTv {
    private const val MAX_PAGES = 20
    private const val MAX_GENRES = 60
    private const val PARALLEL = 4

    private val liveTypes = setOf(
        "tv", "channel", "channels", "tvchannel", "tvchannels", "live", "livetv", "iptv",
        "event", "events", "liveevent", "liveevents", "sport", "sports", "livesport", "livesports", "match", "matches",
    )
    private val eventTypes = setOf(
        "event", "events", "liveevent", "liveevents", "sport", "sports", "livesport", "livesports", "match", "matches",
    )
    private val liveName = Regex("(?i)\\b(iptv|live[ _-]?(tv|channels?|sports?|events?|matches))\\b")

    /** Ids of films and shows: some addons file TV shows under "tv". */
    private val titleId = Regex("(?i)^(tt\\d+|(tmdb|tvdb|imdb|trakt|kitsu|mal|anilist)[:_-].*)$")
    private val everything = setOf("all", "any", "none", "all channels", "everything")

    fun sourceId(manifestUrl: String) = ID_PREFIX + manifestUrl
    fun isAddon(connectionId: String) = connectionId.startsWith(ID_PREFIX)

    private fun typeKey(type: String) = type.lowercase().filter { it.isLetter() }

    /** The addon's catalogs that list live channels or events and can be opened without typing a search. */
    fun liveCatalogs(manifest: AddonManifest): List<AddonCatalog> {
        val youTube = manifest.idPrefixes.any { it.startsWith("yt_id") } || manifest.id.contains("youtube", ignoreCase = true)
        return manifest.catalogs.filter { c ->
            val type = typeKey(c.type)
            val live = type in liveTypes || liveName.containsMatchIn(c.name) || liveName.containsMatchIn(c.id)
            live && !(youTube && type.startsWith("channel")) &&
                c.requiredExtraNames().all { it.equals("genre", true) || it.equals("skip", true) }
        }
    }

    /** Switched-on addons with live channels, in your addon order. */
    fun addons(): List<ManagedAddon> =
        AddonRepository.uiState.value.addons
            .filter { a -> a.isActive && a.manifest?.let { liveCatalogs(it).isNotEmpty() } == true }
            .distinctBy { it.manifestUrl }

    // -------------------------------------------------------------- channels

    /** Every channel of [addon], in the order of its catalogs and their categories. */
    suspend fun channels(
        addon: ManagedAddon,
        fetch: suspend (String) -> String = { fetchAddonResponseText(it, forceRefresh = true) },
    ): List<LiveChannel> = coroutineScope {
        val manifest = addon.manifest ?: return@coroutineScope emptyList()
        val gate = Semaphore(PARALLEL)
        val lists = liveCatalogs(manifest).map { c -> async { runCatchingLive { catalog(addon, c, gate, fetch) } } }.awaitAll()
        if (lists.isNotEmpty() && lists.all { it.isFailure }) throw lists.first().exceptionOrNull()!!
        lists.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.id }
    }

    private suspend fun catalog(
        addon: ManagedAddon,
        catalog: AddonCatalog,
        gate: Semaphore,
        fetch: suspend (String) -> String,
    ): List<LiveChannel> = coroutineScope {
        val genreExtra = catalog.extra.firstOrNull { it.name.trim().equals("genre", true) }
        val needsGenre = catalog.requiresExtra("genre")
        val options = genreExtra?.options.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val categories = options.filter { it.lowercase() !in everything }.take(MAX_GENRES)

        val whole = if (needsGenre) Result.success(emptyList()) else runCatchingLive { pages(addon, catalog, null, gate, fetch) }
        val items = whole.getOrDefault(emptyList())
        // Ask category by category when that is the only way in, or the only way to learn the categories.
        val perCategory = when {
            categories.isEmpty() && needsGenre -> listOfNotNull(genreExtra?.defaultValue ?: options.firstOrNull())
            needsGenre || !catalog.supportsPagination() || items.any { it.genre == null } -> categories
            else -> emptyList()
        }
        val sorted = perCategory.map { g -> async { runCatchingLive { pages(addon, catalog, g, gate, fetch) to g } } }.awaitAll()
        val failure = whole.exceptionOrNull() ?: sorted.firstNotNullOfOrNull { it.exceptionOrNull() }
        val byCategory = sorted.mapNotNull { it.getOrNull() }.flatMap { (list, g) ->
            val name = g.takeIf { it.lowercase() !in everything }
            list.map { channel(addon, catalog, it, name) }
        }
        val rest = items.map { channel(addon, catalog, it, null) }
        val all = (byCategory + rest).distinctBy { it.id }
        if (all.isEmpty() && failure != null) throw failure
        all
    }

    internal data class Item(
        val id: String, val type: String, val name: String, val logo: String?, val genre: String?, val about: String?,
    )

    private suspend fun pages(
        addon: ManagedAddon,
        catalog: AddonCatalog,
        genre: String?,
        gate: Semaphore,
        fetch: suspend (String) -> String,
    ): List<Item> {
        val out = LinkedHashMap<String, Item>()
        var skip = 0
        for (page in 0 until MAX_PAGES) {
            val url = buildCatalogUrl(
                manifestUrl = addon.manifestUrl, type = catalog.type, catalogId = catalog.id,
                genre = genre, search = null, skip = skip.takeIf { it > 0 },
            )
            val metas = try {
                parseItems(gate.withPermit { fetch(url) }, catalog.type)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Later pages that fail don't cost the ones already here.
                if (page == 0) throw e else break
            }
            val before = out.size
            metas.second.forEach { out.getOrPut(it.id) { it } }
            skip += metas.first
            if (metas.first == 0 || out.size == before || !catalog.supportsPagination()) break
        }
        return out.values.toList()
    }

    /** How many entries the page had, and the ones that are live channels or events. */
    internal fun parseItems(payload: String, catalogType: String): Pair<Int, List<Item>> {
        val metas = iptvJson.parseToJsonElement(payload)["metas"].objects()
        return metas.size to metas.mapNotNull { m ->
            val id = m["id"].str() ?: return@mapNotNull null
            val name = m["name"].str() ?: m["title"].str() ?: return@mapNotNull null
            if (titleId.matches(id)) return@mapNotNull null
            Item(
                id = id, type = m["type"].str() ?: catalogType, name = name,
                logo = m["logo"].str() ?: m["poster"].str() ?: m["background"].str(),
                genre = (m["genres"] ?: m["genre"]).firstText(),
                about = listOfNotNull(m["description"].str(), m["releaseInfo"].str()).distinct()
                    .joinToString("\n").take(400).ifBlank { null },
            )
        }
    }

    private fun JsonElement?.firstText(): String? = when (this) {
        is JsonArray -> firstNotNullOfOrNull { it.str() }
        else -> str()
    }

    /** Sports stay together: a category such as "Cardinals" of a sports catalog is still filed under Sports. */
    internal fun groupName(catalog: AddonCatalog, category: String?): String {
        val sports = typeKey(catalog.type) in eventTypes ||
            LiveGenre.of(catalog.name) == LiveGenre.SPORTS || LiveGenre.of(catalog.id) == LiveGenre.SPORTS
        val group = category ?: catalog.name
        return if (sports && LiveGenre.of(group) != LiveGenre.SPORTS) "Sports · $group" else group
    }

    private fun channel(addon: ManagedAddon, catalog: AddonCatalog, item: Item, category: String?): LiveChannel {
        val source = sourceId(addon.manifestUrl)
        val ref = "${item.type}|${item.id}"
        return LiveChannel(
            id = "$source|$ref", connectionId = source, sourceName = addon.displayTitle, name = item.name,
            logo = item.logo, group = groupName(catalog, category ?: item.genre), number = null,
            key = IptvNames.channelKey(item.name), ref = ref, about = item.about,
        )
    }

    // --------------------------------------------------------------- streams

    private val streamCache = IptvCache<List<StreamItem>>(ttlMs = 5 * 60_000L)

    /** What the addons offer for [channel] right now. [fresh] asks again: links often stop working after a while. */
    suspend fun streams(channel: LiveChannel, fresh: Boolean = false): List<StreamItem> {
        if (fresh) streamCache.clear(channel.id)
        return streamCache.get(channel.id) { loadStreams(channel) }
    }

    private suspend fun loadStreams(channel: LiveChannel): List<StreamItem> {
        val type = channel.ref.substringBefore('|')
        val id = channel.ref.substringAfter('|')
        val active = AddonRepository.uiState.value.addons.filter { it.isActive }
        val own = active.firstOrNull { sourceId(it.manifestUrl) == channel.connectionId }
            ?: throw IllegalStateException("This addon was removed or switched off.")
        val ownManifest = own.manifest!!
        var failure: Throwable? = null

        suspend fun ask(addon: ManagedAddon, videoId: String): List<StreamItem> = runCatchingLive {
            parseStreams(fetchAddonResponseText(buildAddonResourceUrl(addon.manifestUrl, "stream", type, videoId), true), addon)
        }.onFailure { failure = it }.getOrDefault(emptyList())

        if (ownManifest.resources.any { it.name == "stream" }) ask(own, id).ifNotEmpty { return it }

        // Some addons put the links, or the id to ask for, in the channel's own page.
        if (ownManifest.resources.any { it.name == "meta" }) {
            val meta = runCatchingLive {
                iptvJson.parseToJsonElement(fetchAddonResponseText(buildAddonResourceUrl(own.manifestUrl, "meta", type, id), true))["meta"]
            }.getOrNull()
            val video = meta["videos"].objects().firstOrNull()
            for (holder in listOfNotNull(meta as? JsonObject, video)) {
                if (holder["streams"] is JsonArray) parseStreams(holder.toString(), own).ifNotEmpty { return it }
            }
            video["id"].str()?.takeIf { it != id }?.let { v -> ask(own, v).ifNotEmpty { return it } }
        }

        // Another addon may know this id.
        active.filter { it.manifestUrl != own.manifestUrl && it.manifest?.namesStreamsFor(type, id) == true }
            .forEach { a -> ask(a, id).ifNotEmpty { return it } }
        failure?.let { throw it }
        return emptyList()
    }

    private fun AddonManifest.namesStreamsFor(type: String, id: String) =
        supportsResource("stream", type, id) && resources.any { r -> r.name == "stream" && r.idPrefixes.any(id::startsWith) }

    private fun parseStreams(payload: String, addon: ManagedAddon): List<StreamItem> =
        StreamParser.parse(payload, addonName = addon.displayTitle, addonId = "addon:${addon.manifest?.id}:${addon.manifestUrl}")

    private inline fun <T> List<T>.ifNotEmpty(block: (List<T>) -> Unit) { if (isNotEmpty()) block(this) }

    fun canPlay(stream: StreamItem): Boolean =
        stream.playableDirectUrl != null || stream.youTubeIdToResolve != null

    /** The stream you picked for [channel], or the first that plays inside the app. */
    suspend fun playable(channel: LiveChannel): StreamItem {
        val all = streams(channel, fresh = true)
        val usable = all.filter(::canPlay)
        val ordered = listOfNotNull(channel.streamIndex?.let(usable::getOrNull)) + usable
        for (stream in ordered) {
            if (stream.playableDirectUrl != null) return stream
            runCatchingLive { YouTubeStreamResolver.Default.resolve(stream) }.getOrNull()
                ?.takeIf { it.playableDirectUrl != null }?.let { return it }
        }
        throw IllegalStateException(
            if (all.isEmpty()) "The addon has no stream for it right now." else "The addon only has links that open outside the app.",
        )
    }

    /** Like runCatching, but lets a cancelled load stop. */
    private suspend fun <T> runCatchingLive(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
