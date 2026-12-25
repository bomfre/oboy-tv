package tv.oboy.app.features.iptv

import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.addons.ManagedAddon
import tv.oboy.app.features.servers.ServerConnection
import tv.oboy.app.features.servers.ServerRepository
import tv.oboy.app.features.servers.ServerStorage
import tv.oboy.app.features.streams.StreamItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject

val IPTV_PROVIDER_IDS = setOf("xtream", "stalker", "m3u")

data class LiveChannel(
    val id: String,
    val connectionId: String,
    val sourceName: String,
    val name: String,
    val logo: String?,
    val group: String,
    val number: Int?,
    val key: String,
    /** Xtream stream id, Stalker cmd, the M3U link, or an addon's "type|id". */
    val ref: String,
    val epgId: String? = null,
    val catchupDays: Int = 0,
    val userAgent: String? = null,
    /** The same channel from other sources, tried when this one fails (combined playlist). */
    val alternatives: List<LiveChannel> = emptyList(),
    /** Set when replaying a past programme (catch-up) instead of watching live. */
    val catchup: LiveProgramme? = null,
    /** What an addon says about the channel; often the game or show that is on. */
    val about: String? = null,
    /** Which of the addon's streams you picked; null = the first that plays. */
    val streamIndex: Int? = null,
)

data class LiveSource(val connectionId: String, val name: String, val providerId: String)

/** Somewhere channels come from: an IPTV account, or an addon with live channels. */
internal data class LiveFeed(
    val id: String,
    val name: String,
    val address: String,
    val providerId: String,
    val connection: ServerConnection? = null,
    val addon: ManagedAddon? = null,
)

/** The game a channel is showing now. [competition] is null when it isn't one of your competitions. */
data class GameOnChannel(val title: String, val competition: String?)

/** A link that plays now, and the headers it needs. [stream] is set for addon channels. */
data class LiveLink(val url: String, val headers: Map<String, String>, val stream: StreamItem? = null)

enum class LiveLayout { LIST, GRID }

/** What the Live TV tab is showing: the start page, or one list of channels. */
sealed interface LiveView {
    data object Home : LiveView
    data object All : LiveView
    data object Favourites : LiveView
    data object LiveSports : LiveView
    data class Genre(val genre: LiveGenre) : LiveView
    data class Folder(val name: String) : LiveView
    data class Category(val group: String) : LiveView

    val title: String
        get() = when (this) {
            Home -> "Live TV"
            All -> "All channels"
            Favourites -> "Favourites"
            LiveSports -> "Live sports now"
            is Genre -> genre.label
            is Folder -> name
            is Category -> LiveTvRepository.groupLabel(group)
        }
}

data class LiveTvUiState(
    val sources: List<LiveSource> = emptyList(),
    /** null = all sources combined into one playlist. */
    val selectedSource: String? = null,
    val groups: List<Pair<String, Int>> = emptyList(),
    /** null = all channels; [FAVOURITES] = favourites. */
    val selectedGroup: String? = null,
    val query: String = "",
    val channels: List<LiveChannel> = emptyList(),
    val favourites: Set<String> = emptySet(),
    val loading: Boolean = false,
    val loadingMessage: String? = null,
    val errors: Map<String, String> = emptyMap(),
    val layout: LiveLayout = LiveLayout.LIST,
    val view: LiveView = LiveView.Home,
    /** Your own channel folders: name to channel keys, in the order you added them. */
    val folders: Map<String, List<String>> = emptyMap(),
    val totalChannels: Int = 0,
    val categoryCount: Int = 0,
    val genreCounts: List<Pair<LiveGenre, Int>> = emptyList(),
    /** Every category of the chosen source(s), in playlist order, with its channel count. */
    val categories: List<Pair<String, Int>> = emptyList(),
    /** Categories pinned to the Library and the top of Live TV. */
    val pinned: List<String> = emptyList(),
    /** Channels found to be showing a live game, by [LiveTvRepository.favouriteKey]. */
    val gamesOn: Map<String, GameOnChannel> = emptyMap(),
) {
    companion object {
        const val FAVOURITES = "\u0000fav"
    }
}

object LiveTvRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(LiveTvUiState())
    val state: StateFlow<LiveTvUiState> = _state.asStateFlow()

    /** Channels per source. Replaced whole (never changed in place) so the UI thread can read it while loading runs. */
    private var loaded: Map<String, List<LiveChannel>> = emptyMap()
    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var backgroundJob: Job? = null

    private const val PREFS_FAVOURITES = "iptv.live.favourites"
    private const val PREFS_PINNED = "iptv.live.pinned"
    private const val PREFS_CUSTOM = "iptv.live.custom"

    private val _custom = MutableStateFlow(LiveCustom())
    /** Your changes to the playlists: hidden or renamed categories, their order, and hidden channels. */
    val custom: StateFlow<LiveCustom> = _custom.asStateFlow()
    private var customLoaded = false

    private fun customNow(): LiveCustom {
        if (!customLoaded) {
            customLoaded = true
            _custom.value = ServerStorage.read(PREFS_CUSTOM)?.let {
                runCatching { iptvJson.decodeFromString(LiveCustom.serializer(), it) }.getOrNull()
            } ?: LiveCustom()
        }
        return _custom.value
    }

    fun updateCustom(transform: (LiveCustom) -> LiveCustom) {
        val next = transform(customNow())
        _custom.value = next
        ServerStorage.write(PREFS_CUSTOM, iptvJson.encodeToString(LiveCustom.serializer(), next))
        recompute()
    }

    /** A category's name as shown: your name for it, or the cleaned-up one. */
    fun groupLabel(group: String): String =
        customNow().renamed[group] ?: NameTranslations.group(group) ?: IptvNames.cleanCategory(group)

    /** Every loaded channel, before hiding and translating. */
    fun allChannelsUnfiltered(): List<LiveChannel> = combine(_state.value.sources.mapNotNull { loaded[it.connectionId] })

    fun hideGroup(group: String) = updateCustom { it.copy(hiddenGroups = it.hiddenGroups + group) }
    fun unhideGroup(group: String) = updateCustom { it.copy(hiddenGroups = it.hiddenGroups - group) }
    fun renameGroup(group: String, name: String) = updateCustom {
        it.copy(renamed = if (name.isBlank()) it.renamed - group else it.renamed + (group to name.trim()))
    }
    fun hideChannel(channel: LiveChannel) = updateCustom { it.copy(hiddenChannels = it.hiddenChannels + favouriteKey(channel)) }
    fun unhideChannel(key: String) = updateCustom { it.copy(hiddenChannels = it.hiddenChannels - key) }

    /** Moves a category up (-1) or down (+1) in the list. */
    fun moveGroup(group: String, delta: Int) {
        val current = orderedGroups(_state.value.categories.map { it.first })
        val i = current.indexOf(group).takeIf { it >= 0 } ?: return
        val j = (i + delta).coerceIn(0, current.lastIndex)
        if (i == j) return
        val list = current.toMutableList().apply { add(j, removeAt(i)) }
        updateCustom { it.copy(order = list) }
    }

    private fun orderedGroups(groups: List<String>): List<String> {
        val order = customNow().order
        if (order.isEmpty()) return groups
        val rank = order.withIndex().associate { it.value to it.index }
        return groups.sortedBy { rank[it] ?: (order.size + groups.indexOf(it)) }
    }

    private fun visible(list: List<LiveChannel>): List<LiveChannel> {
        val c = customNow()
        val shown = if (c.hiddenGroups.isEmpty() && c.hiddenChannels.isEmpty()) list
        else list.filter { it.group !in c.hiddenGroups && favouriteKey(it) !in c.hiddenChannels }
        if (!NameTranslations.channelsOn) return shown
        return shown.map { ch -> NameTranslations.channel(ch.name)?.let { ch.copy(name = it) } ?: ch }
    }

    private fun loadPinned(): List<String> =
        ServerStorage.read(PREFS_PINNED)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    /** Pins a whole category to the Library and the top of Live TV, or unpins it. */
    fun togglePinned(group: String) {
        val now = _state.value.pinned
        val next = if (group in now) now - group else now + group
        ServerStorage.write(PREFS_PINNED, next.joinToString("\n"))
        _state.update { it.copy(pinned = next) }
    }

    /** Channels of one category across every source. */
    fun channelsInCategory(group: String): List<LiveChannel> = allChannels().filter { it.group == group }

    /** Adds every channel of a category to Favourites. */
    fun favouriteCategory(group: String) {
        val keys = channelsInCategory(group).map(::favouriteKey)
        val next = _state.value.favourites + keys
        ServerStorage.write(PREFS_FAVOURITES, next.joinToString("\n"))
        _state.update { it.copy(favourites = next) }
        recompute()
    }

    /** Adds every channel of a category to a folder (made if it doesn't exist). */
    fun addCategoryToFolder(group: String, folder: String) {
        val clean = folder.trim().ifEmpty { return }
        val current = _state.value.folders
        val keys = (current[clean].orEmpty() + channelsInCategory(group).map(::favouriteKey)).distinct()
        saveFolders(current + (clean to keys))
    }

    private const val PREFS_LAYOUT = "iptv.live.layout"
    private const val PREFS_FOLDERS = "iptv.live.folders"
    private val foldersSerializer = kotlinx.serialization.builtins.MapSerializer(
        kotlinx.serialization.serializer<String>(),
        kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()),
    )

    private fun loadFolders(): Map<String, List<String>> =
        ServerStorage.read(PREFS_FOLDERS)?.let { runCatching { iptvJson.decodeFromString(foldersSerializer, it) }.getOrNull() }
            .orEmpty()

    private fun saveFolders(folders: Map<String, List<String>>) {
        ServerStorage.write(PREFS_FOLDERS, iptvJson.encodeToString(foldersSerializer, folders))
        _state.update { it.copy(folders = folders) }
        recompute()
    }

    fun createFolder(name: String, first: LiveChannel? = null) {
        val clean = name.trim().ifEmpty { return }
        val current = _state.value.folders
        val keys = current[clean].orEmpty() + listOfNotNull(first?.let(::favouriteKey))
        saveFolders(current + (clean to keys.distinct()))
    }

    fun deleteFolder(name: String) {
        saveFolders(_state.value.folders - name)
        if (_state.value.view == LiveView.Folder(name)) open(LiveView.Home)
    }

    fun toggleInFolder(name: String, channel: LiveChannel) {
        val key = favouriteKey(channel)
        val current = _state.value.folders
        val keys = current[name].orEmpty()
        saveFolders(current + (name to if (key in keys) keys - key else keys + key))
    }

    /** Channels of a folder or of favourites, in saved order (for the Library). */
    fun channelsFor(keys: Collection<String>): List<LiveChannel> {
        val all = combine(_state.value.sources.mapNotNull { loaded[it.connectionId] })
        val byKey = all.associateBy { favouriteKey(it) }
        return keys.mapNotNull { byKey[it] }
    }

    fun open(view: LiveView) {
        _state.update { it.copy(view = view, selectedGroup = null) }
        recompute()
    }

    /** Every IPTV source's channels, locked ones included (for the parental controls page). */
    fun allChannels(connectionId: String): List<LiveChannel> = loaded[connectionId].orEmpty()

    /** Shows or hides channels after parental controls change. */
    fun parentalChanged() = recompute()

    fun iptvConnections(): List<ServerConnection> =
        ServerRepository.enabledConnections().filter { it.providerId in IPTV_PROVIDER_IDS }

    /** Your IPTV accounts, then your addons with live channels. */
    private fun feeds(): List<LiveFeed> =
        iptvConnections().map { LiveFeed(it.id, it.name, it.address, it.providerId, connection = it) } +
            AddonLiveTv.addons().map {
                LiveFeed(AddonLiveTv.sourceId(it.manifestUrl), it.displayTitle, it.manifestUrl, ADDON_LIVE_PROVIDER, addon = it)
            }

    /** Addons list the day's events, so their lists are kept for less time than a playlist. */
    private const val ADDON_MAX_AGE_SEC = 30 * 60L
    private const val ADDON_LOAD_TIMEOUT_MS = 120_000L
    private fun maxAge(feed: LiveFeed): Long? {
        val chosen = LiveTvBehaviour.maxAgeSec()
        return if (feed.addon == null) chosen else minOf(chosen ?: ADDON_MAX_AGE_SEC, ADDON_MAX_AGE_SEC)
    }

    private var watchingAddons = false

    /** Loads channels again when an addon is added, removed, switched, renamed or locked. */
    private fun watchAddons() {
        if (watchingAddons) return
        watchingAddons = true
        scope.launch {
            AddonRepository.uiState
                .map { AddonLiveTv.addons().map { a -> Triple(a.manifestUrl, a.displayTitle, a.manifest?.catalogs) } }
                .distinctUntilChanged()
                .collect { loadJob?.join(); refresh() }
        }
    }
    /** Reads favourites, folders and category changes again, after they came from your account. */
    fun reloadChoices() {
        customLoaded = false
        customNow()
        val favourites = ServerStorage.read(PREFS_FAVOURITES)?.split('\n')?.filter { it.isNotBlank() }?.toSet().orEmpty()
        _state.update { it.copy(favourites = favourites, folders = loadFolders(), pinned = loadPinned()) }
        recompute()
    }

    /**
     * Loads channels for every IPTV source and live addon not loaded yet (or all of them when [force]).
     * Saved channel lists are shown straight away; lists older than the chosen refresh interval are refreshed quietly behind them.
     */
    fun refresh(force: Boolean = false) {
        watchAddons()
        if (loadJob?.isActive == true && !force) return
        loadJob?.cancel()
        loadJob = scope.launch {
            val connections = feeds()
            val favs = ServerStorage.read(PREFS_FAVOURITES)?.split('\n')?.filter { it.isNotBlank() }?.toSet().orEmpty()
            val layout = runCatching { LiveLayout.valueOf(ServerStorage.read(PREFS_LAYOUT) ?: "LIST") }.getOrDefault(LiveLayout.LIST)
            _state.update {
                it.copy(
                    sources = connections.map { c -> LiveSource(c.id, c.name, c.providerId) },
                    favourites = favs,
                    folders = loadFolders(),
                    pinned = loadPinned(),
                    layout = layout,
                    selectedSource = it.selectedSource?.takeIf { s -> connections.any { c -> c.id == s } },
                )
            }
            val ids = connections.map { it.id }.toSet()
            loaded = loaded.filterKeys { it in ids }
            val stale = mutableListOf<LiveFeed>()
            if (!force) {
                connections.filter { it.id !in loaded }.forEach { c ->
                    val cached = LiveChannelCache.read(c) ?: return@forEach
                    loaded = loaded + (c.id to cached.second)
                    loadedAt[c.id] = kotlin.time.Clock.System.now().epochSeconds - cached.first
                    val maxAge = maxAge(c)
                    if (maxAge != null && cached.first > maxAge) stale += c
                }
            }
            val toLoad = connections.filter { force || it.id !in loaded }
            if (toLoad.isEmpty()) {
                recompute()
                if (stale.isNotEmpty()) quietReload(stale)
                return@launch
            }
            if (loaded.isNotEmpty()) recompute()
            _state.update { it.copy(loading = loaded.isEmpty() || force, loadingMessage = "Loading channels") }
            val errors = fetch(toLoad)
            _state.update { it.copy(loading = false, loadingMessage = null, errors = errors) }
            if (stale.isNotEmpty()) quietReload(stale)
        }
    }

    /** Reloads, in the background, any list older than the refresh interval (the timer in [LiveTvBehaviour]). */
    private val loadedAt = mutableMapOf<String, Long>()

    fun refreshStale() {
        if (loadJob?.isActive == true || backgroundJob?.isActive == true) return
        val now = kotlin.time.Clock.System.now().epochSeconds
        val stale = feeds().filter { c -> c.id in loaded && maxAge(c)?.let { now - (loadedAt[c.id] ?: 0L) > it } == true }
        if (stale.isNotEmpty()) quietReload(stale)
    }

    private fun quietReload(connections: List<LiveFeed>) {
        backgroundJob?.cancel()
        backgroundJob = scope.launch {
            fetch(connections)
        }
    }

    /**
     * Downloads the channel lists, shows each as it arrives (a slow source doesn't hold up the others),
     * and saves them for the next start. Gives the errors by source name.
     */
    private suspend fun fetch(connections: List<LiveFeed>): Map<String, String> {
        val errors = mutableMapOf<String, String>()
        val lock = Mutex()
        coroutineScope {
            connections.forEach { c ->
                launch {
                    val result = try {
                        Result.success(load(c))
                    } catch (e: Exception) {
                        ensureActive()
                        Result.failure(e)
                    }
                    lock.withLock {
                        result.onSuccess {
                            loaded = loaded + (c.id to it)
                            loadedAt[c.id] = kotlin.time.Clock.System.now().epochSeconds
                            runCatching { LiveChannelCache.write(c, it) }
                        }.onFailure { e ->
                            errors[c.name] = if (e is TimeoutCancellationException) "Took too long to answer" else e.message ?: "Couldn't load channels"
                        }
                        recompute()
                    }
                }
            }
        }
        return errors
    }

    private suspend fun load(feed: LiveFeed): List<LiveChannel> {
        feed.addon?.let { addon -> return withTimeout(ADDON_LOAD_TIMEOUT_MS) { AddonLiveTv.channels(addon) } }
        val c = feed.connection ?: return emptyList()
        val session = ServerRepository.session(c.id) ?: return emptyList()
        return when (c.providerId) {
            "xtream" -> coroutineScope {
                val x = session.xtream()
                val cats = async { runCatching { x.liveCategories() }.getOrDefault(emptyList()) }
                val streams = x.live()
                val names = cats.await().associate { (it["category_id"].str() ?: "") to (it["category_name"].str() ?: "Other") }
                streams.mapNotNull { s -> xtreamChannel(c, s, names) }
            }
            "stalker" -> coroutineScope {
                val client = StalkerClients.forSession(session)
                val genres = async { runCatching { client.categories("itv") }.getOrDefault(emptyList()) }
                val channels = client.allChannels()
                val names = genres.await().associate { (it["id"].str() ?: "") to (it["title"].str() ?: "Other") }
                channels.mapNotNull { ch ->
                    val id = ch["id"].str() ?: return@mapNotNull null
                    val cmd = ch["cmd"].str() ?: return@mapNotNull null
                    val name = ch["name"].str() ?: "Channel"
                    LiveChannel(
                        id = "${c.id}|$id", connectionId = c.id, sourceName = c.name, name = name,
                        logo = ch["logo"].str()?.let { l -> if (l.startsWith("http")) l else null },
                        group = names[ch["tv_genre_id"].str()] ?: "Other",
                        number = ch["number"].int(), key = IptvNames.channelKey(name), ref = cmd,
                        epgId = "stalker:$id", catchupDays = if (ch["tv_archive"].int() == 1) ch["tv_archive_duration"].int()?.div(24) ?: 0 else 0,
                    )
                }
            }
            "m3u" -> M3uPlaylists.get(c.id, c.address, session.iptv.userAgent).entries
                .filter { it.kind == M3uKind.LIVE }
                .mapIndexed { i, e ->
                    LiveChannel(
                        id = "${c.id}|$i", connectionId = c.id, sourceName = c.name, name = e.name, logo = e.logo,
                        group = e.group ?: "Other", number = e.number, key = IptvNames.channelKey(e.tvgName ?: e.name),
                        ref = e.url, epgId = e.tvgId, catchupDays = e.catchupDays,
                        userAgent = e.userAgent ?: session.iptv.userAgent.takeIf { it.isNotBlank() },
                    )
                }
            else -> emptyList()
        }
    }

    private fun xtreamChannel(c: ServerConnection, s: JsonObject, groups: Map<String, String>): LiveChannel? {
        val id = s["stream_id"].str() ?: return null
        val name = s["name"].str() ?: return null
        return LiveChannel(
            id = "${c.id}|$id", connectionId = c.id, sourceName = c.name, name = name,
            logo = s["stream_icon"].str(), group = groups[s["category_id"].str()] ?: "Other",
            number = s["num"].int(), key = IptvNames.channelKey(name), ref = id,
            epgId = s["epg_channel_id"].str(),
            catchupDays = if (s["tv_archive"].int() == 1) s["tv_archive_duration"].int() ?: 0 else 0,
        )
    }

    fun selectSource(connectionId: String?) {
        _state.update { it.copy(selectedSource = connectionId, selectedGroup = null) }
        recompute()
    }

    fun selectGroup(group: String?) {
        _state.update { it.copy(selectedGroup = group) }
        recompute()
    }

    fun search(query: String) {
        _state.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = scope.launch {
            if (query.isNotBlank()) kotlinx.coroutines.delay(120)
            recompute()
        }
    }

    fun setLayout(layout: LiveLayout) {
        ServerStorage.write(PREFS_LAYOUT, layout.name)
        _state.update { it.copy(layout = layout) }
    }

    fun toggleFavourite(channel: LiveChannel) {
        val key = favouriteKey(channel)
        val next = _state.value.favourites.let { if (key in it) it - key else it + key }
        ServerStorage.write(PREFS_FAVOURITES, next.joinToString("\n"))
        _state.update { it.copy(favourites = next) }
        recompute()
    }

    /** Favourites follow the channel, not one source's copy of it, so they survive the combined view. */
    fun favouriteKey(channel: LiveChannel) = channel.key.ifEmpty { channel.id }

    /** Channels from every IPTV source that match [query], best first (for the app-wide search). */
    /** Every channel of every source, combined (empty until the lists load). */
    fun allChannels(): List<LiveChannel> {
        if (loaded.isEmpty() && feeds().isNotEmpty()) refresh()
        return visible(combine(_state.value.sources.mapNotNull { loaded[it.connectionId] }))
    }

    /** Hidden channels, so they can be shown again. */
    fun hiddenChannels(): List<LiveChannel> {
        val keys = customNow().hiddenChannels
        return combine(_state.value.sources.mapNotNull { loaded[it.connectionId] }).filter { favouriteKey(it) in keys }
    }

    fun searchAll(query: String, limit: Int = 30): List<LiveChannel> {
        if (query.isBlank()) return emptyList()
        if (loaded.isEmpty() && feeds().isNotEmpty()) refresh()
        val pc = tv.oboy.app.features.parental.ParentalControls
        val all = combine(_state.value.sources.mapNotNull { loaded[it.connectionId] })
            .filter { !pc.isSourceLocked(it.connectionId) && !pc.isCategoryLocked(it.connectionId, it.group) && !pc.isChannelLocked(favouriteKey(it)) }
        return IptvSearch.rank(all, query) { it.name }.take(limit)
    }

    /** Tells Live sports now which channels were found to be showing a game. */
    fun setGamesOn(games: Map<String, GameOnChannel>) {
        if (_state.value.gamesOn == games) return
        _state.update { it.copy(gamesOn = games) }
        if (_state.value.view == LiveView.LiveSports) recompute()
    }

    /**
     * The channel of an account with its own guide that is the same as [channel], so an addon or
     * M3U copy without a guide can show what's on.
     */
    internal fun guideTwin(channel: LiveChannel): LiveChannel? =
        if (channel.key.isEmpty()) null else guideIndex[channel.key]

    private var guideIndex: Map<String, LiveChannel> = emptyMap()
    private var guideIndexFor: Map<String, List<LiveChannel>>? = null

    private fun indexGuides() {
        val now = loaded
        if (guideIndexFor === now) return
        val guided = iptvConnections().filter { it.providerId != "m3u" }
        val index = HashMap<String, LiveChannel>()
        guided.forEach { c -> now[c.id].orEmpty().forEach { ch -> if (ch.key.isNotEmpty()) index.getOrPut(ch.key) { ch } } }
        guideIndex = index
        guideIndexFor = now
    }

    private fun recompute() {
        indexGuides()
        while (!recomputeOnce()) Unit
    }

    /** False when a choice changed on another thread meanwhile: the list just made is for the old choice. */
    private fun recomputeOnce(): Boolean {
        val s = _state.value
        val rawBase: List<LiveChannel> = if (s.selectedSource == null) {
            combine(s.sources.mapNotNull { loaded[it.connectionId] })
        } else {
            loaded[s.selectedSource].orEmpty()
        }
        val pc = tv.oboy.app.features.parental.ParentalControls
        val base = visible(rawBase).filter { !pc.isSourceLocked(it.connectionId) && !pc.isCategoryLocked(it.connectionId, it.group) && !pc.isChannelLocked(favouriteKey(it)) }
        val allGroups = base.groupingBy { it.group }.eachCount()
        val genreOfGroup = allGroups.keys.associateWith { LiveGenre.of(it) }
        val genreCounts = allGroups.entries
            .groupBy({ genreOfGroup.getValue(it.key) }, { it.value })
            .mapValues { it.value.sum() }
            .toList()
            .sortedWith(compareBy<Pair<LiveGenre, Int>> { it.first == LiveGenre.OTHER }.thenByDescending { it.second })
        val inView: List<LiveChannel> = when (val v = s.view) {
            LiveView.Home, LiveView.All -> base
            LiveView.Favourites -> base.filter { favouriteKey(it) in s.favourites }
            LiveView.LiveSports -> liveSports(base, s.gamesOn) { genreOfGroup[it] == LiveGenre.SPORTS }
            is LiveView.Genre -> base.filter { genreOfGroup[it.group] == v.genre }
            is LiveView.Category -> base.filter { it.group == v.group }
            is LiveView.Folder -> {
                val keys = s.folders[v.name].orEmpty()
                val byKey = base.associateBy { favouriteKey(it) }
                keys.mapNotNull { byKey[it] }
            }
        }
        val groups = inView.groupingBy { it.group }.eachCount().toList()
        val inGroup = when (s.selectedGroup) {
            null -> inView
            LiveTvUiState.FAVOURITES -> inView.filter { favouriteKey(it) in s.favourites }
            else -> inView.filter { it.group == s.selectedGroup }
        }
        val shown = when {
            s.query.isNotBlank() -> IptvSearch.rank(inGroup, s.query) { it.name }
            s.view == LiveView.Home -> emptyList()
            else -> inGroup
        }
        var fresh = true
        _state.update {
            fresh = it.view == s.view && it.query == s.query && it.selectedGroup == s.selectedGroup &&
                it.selectedSource == s.selectedSource && it.sources == s.sources && it.favourites == s.favourites && it.folders == s.folders && it.gamesOn == s.gamesOn
            if (!fresh) it else it.copy(
                groups = groups, channels = shown, totalChannels = base.size,
                categoryCount = allGroups.size, genreCounts = genreCounts,
                categories = orderedGroups(allGroups.keys.toList()).map { g -> g to allGroups.getValue(g) },
            )
        }
        return fresh
    }

    /** One playlist from every source: copies of a channel become one entry, the others kept as backups. */
    private fun combine(lists: List<List<LiveChannel>>): List<LiveChannel> {
        if (lists.size <= 1) return lists.firstOrNull().orEmpty()
        val byKey = LinkedHashMap<String, MutableList<LiveChannel>>()
        lists.forEach { list -> list.forEach { ch -> byKey.getOrPut(ch.key.ifEmpty { ch.id }) { mutableListOf() }.add(ch) } }
        return byKey.values.map { copies -> copies.first().copy(alternatives = copies.drop(1)) }
    }

    /** A link that plays now, and the headers it needs. */
    suspend fun resolve(channel: LiveChannel): Pair<String, Map<String, String>> = resolveLink(channel).let { it.url to it.headers }

    /** Like [resolve], with everything the addon said about the stream. */
    suspend fun resolveLink(channel: LiveChannel): LiveLink {
        if (!AddonLiveTv.isAddon(channel.connectionId)) return resolveAccount(channel).let { LiveLink(it.first, it.second) }
        val stream = AddonLiveTv.playable(channel)
        return LiveLink(stream.playableDirectUrl!!, stream.behaviorHints.proxyHeaders?.request.orEmpty(), stream)
    }

    private suspend fun resolveAccount(channel: LiveChannel): Pair<String, Map<String, String>> {
        val c = ServerRepository.connection(channel.connectionId)
            ?: throw IllegalStateException("This source was removed.")
        val session = ServerRepository.session(c.id) ?: throw IllegalStateException("Sign in to this source again.")
        return when (c.providerId) {
            "xtream" -> {
                val x = session.xtream()
                val past = channel.catchup
                val start = past?.startRaw?.let(LiveGuide::xtreamTimeshiftStart)
                if (past != null && start != null) {
                    x.catchupUrl(channel.ref, start, ((past.endSec - past.startSec) / 60).toInt().coerceAtLeast(1)) to emptyMap()
                } else {
                    x.liveUrl(channel.ref, "ts") to emptyMap()
                }
            }
            "stalker" -> StalkerClients.forSession(session).let { client ->
                val link = runCatching { client.createLink("itv", channel.ref) }.getOrNull()
                    ?: StalkerClient.cleanCmd(channel.ref).takeIf { "://" in it && !it.contains("localhost") }
                    ?: throw IllegalStateException("The portal didn't give a link for this channel.")
                link to client.playbackHeaders()
            }
            else -> channel.ref to (channel.userAgent?.let { mapOf("User-Agent" to it) } ?: emptyMap())
        }
    }
}

/**
 * Channels showing live sport: first the ones found to be showing a game, competition by competition,
 * then sports channels whose name says so. A found game's competition stands in for the category.
 */
internal fun liveSports(
    channels: List<LiveChannel>,
    games: Map<String, GameOnChannel>,
    isSports: (String) -> Boolean,
): List<LiveChannel> {
    val (found, others) = channels.partition { LiveTvRepository.favouriteKey(it) in games }
    val byGame = found.map { it to games.getValue(LiveTvRepository.favouriteKey(it)) }
        .sortedWith(compareBy({ it.second.competition == null }, { it.second.competition.orEmpty() }, { it.second.title }))
        .map { (ch, game) -> game.competition?.let { ch.copy(group = it) } ?: ch }
    return byGame + others.filter { isSports(it.group) && LiveGenre.looksLikeLiveEvent(it.name) }
}

@kotlinx.serialization.Serializable
data class LiveCustom(
    val hiddenGroups: Set<String> = emptySet(),
    val renamed: Map<String, String> = emptyMap(),
    val order: List<String> = emptyList(),
    val hiddenChannels: Set<String> = emptySet(),
)
