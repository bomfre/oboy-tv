package tv.oboy.app.features.sports

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import tv.oboy.app.features.iptv.AddonLiveTv
import tv.oboy.app.features.iptv.IptvNames
import tv.oboy.app.features.iptv.IptvSearch
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveGenre
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.iptv.iptvJson
import tv.oboy.app.features.servers.ServerStorage
import kotlin.time.Clock
import kotlin.time.Instant

data class SportsDayState(
    val offset: Int = 0,
    val events: List<SportEvent> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val loadedAtSec: Long = 0,
)

/** Scores of the competitions you picked, the teams you follow, and the channels that show a game. */
object SportsRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private const val PREFS_SETTINGS = "sports.settings"
    private const val PREFS_HOME_STYLE = "home.style"

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<SportsSettings> = _settings.asStateFlow()

    private val _homeStyle = MutableStateFlow(loadHomeStyle())
    val homeStyle: StateFlow<HomeStyle> = _homeStyle.asStateFlow()

    private val _day = MutableStateFlow(SportsDayState())
    val day: StateFlow<SportsDayState> = _day.asStateFlow()

    /** Games of followed teams from three days ago to six days ahead. */
    private val _followed = MutableStateFlow<List<SportEvent>>(emptyList())
    val followed: StateFlow<List<SportEvent>> = _followed.asStateFlow()

    private val teamCache = mutableMapOf<String, List<TeamInfo>>()
    private var dayJob: Job? = null
    private var liveJob: Job? = null
    private var followedAtSec = 0L

    private fun loadSettings(): SportsSettings =
        ServerStorage.read(PREFS_SETTINGS)?.let { runCatching { iptvJson.decodeFromString(SportsSettings.serializer(), it) }.getOrNull() }
            ?: SportsSettings()

    private fun loadHomeStyle(): HomeStyle =
        ServerStorage.read(PREFS_HOME_STYLE)?.let { v -> HomeStyle.entries.firstOrNull { it.name == v } } ?: HomeStyle.SPORTS

    /** Reads saved choices again, after a restore or a reset. */
    fun reload() {
        _settings.value = loadSettings()
        _homeStyle.value = loadHomeStyle()
        loadDay(_day.value.offset, force = true)
        refreshFollowed(force = true)
    }

    fun setHomeStyle(style: HomeStyle) {
        _homeStyle.value = style
        ServerStorage.write(PREFS_HOME_STYLE, style.name)
    }

    fun updateSettings(transform: (SportsSettings) -> SportsSettings) {
        val before = _settings.value
        val after = transform(before)
        _settings.value = after
        ServerStorage.write(PREFS_SETTINGS, iptvJson.encodeToString(SportsSettings.serializer(), after))
        if (after.enabledLeagues != before.enabledLeagues) loadDay(_day.value.offset, force = true)
        if (after.teams != before.teams) refreshFollowed(force = true)
    }

    fun toggleLeague(id: String) = updateSettings { s ->
        val now = s.enabledLeagues
        s.copy(leagues = if (id in now) now - id else now + id)
    }

    fun toggleTeam(team: TeamInfo) = updateSettings { s ->
        if (s.follows(team.league, team.id)) s.copy(teams = s.teams.filterNot { it.league == team.league && it.id == team.id })
        else s.copy(teams = s.teams + team)
    }

    // ---------------------------------------------------------------- dates

    private val zone get() = TimeZone.currentSystemDefault()
    fun nowSec(): Long = Clock.System.now().epochSeconds
    private fun today(): LocalDate = Clock.System.now().toLocalDateTime(zone).date
    private fun LocalDate.ymd(): String = toString().replace("-", "")
    fun dateOf(offset: Int): LocalDate = today().plus(offset, DateTimeUnit.DAY)
    private fun localDate(sec: Long): LocalDate = Instant.fromEpochSeconds(sec).toLocalDateTime(zone).date

    // --------------------------------------------------------------- scores

    /** Loads every enabled competition's games on the day [offset] days from today. */
    fun loadDay(offset: Int = _day.value.offset, force: Boolean = false) {
        val current = _day.value
        if (!force && current.offset == offset && current.events.isNotEmpty() && nowSec() - current.loadedAtSec < 60) return
        dayJob?.cancel()
        _day.value = current.copy(offset = offset, loading = true, error = null,
            events = if (current.offset == offset) current.events else emptyList())
        dayJob = scope.launch {
            val date = dateOf(offset)
            val enabled = Leagues.filter { it.id in _settings.value.enabledLeagues }
            // ESPN files games under US dates, so the day either side covers every time zone.
            val days = listOf(date.plus(-1, DateTimeUnit.DAY), date, date.plus(1, DateTimeUnit.DAY))
            val results = enabled.flatMap { league -> days.map { d -> league to d } }
                .map { (league, d) -> async { fetchDay(league, d) } }
                .awaitAll()
            val failures = results.count { it.isFailure }
            val events = results.flatMap { it.getOrDefault(emptyList()) }
                .filter { localDate(it.startSec) == date || (offset == 0 && it.state == MatchState.LIVE) }
                .distinctBy { it.key }
                .sortedWith(compareBy<SportEvent> { if (it.state == MatchState.LIVE) 0 else 1 }.thenBy { it.startSec })
            val error = when {
                enabled.isEmpty() -> "Pick at least one competition."
                events.isEmpty() && failures == results.size ->
                    "Couldn't reach the score service: " + (results.firstOrNull()?.exceptionOrNull()?.message ?: "no answer")
                else -> null
            }
            _day.value = SportsDayState(
                offset = offset,
                events = events,
                loading = false,
                error = error,
                loadedAtSec = nowSec(),
            )
        }
    }

    private val fetchLimit = Semaphore(8)
    private val dayCache = mutableMapOf<String, Pair<Long, List<SportEvent>>>()
    private val cacheLock = kotlinx.coroutines.sync.Mutex()

    /**
     * One competition's games on one date. ESPN no longer answers date ranges (it returns HTTP 400),
     * so each date is its own request. Past days are cached for longer than today and the future.
     */
    private suspend fun fetchDay(league: League, d: LocalDate, force: Boolean = false): Result<List<SportEvent>> {
        val key = "${league.id}/${d.ymd()}"
        val maxAge = if (d < today()) 1800 else 25
        if (!force) cacheLock.withLock { dayCache[key] }?.let { (at, list) -> if (nowSec() - at < maxAge) return Result.success(list) }
        return fetchLimit.withPermit {
            runCatching { EspnScores.scoreboard(league, d.ymd()) }
        }.onSuccess { list -> cacheLock.withLock { dayCache[key] = nowSec() to list } }
    }

    fun refreshFollowed(force: Boolean = false) {
        val teams = _settings.value.teams
        if (teams.isEmpty()) { _followed.value = emptyList(); return }
        if (!force && nowSec() - followedAtSec < 90) return
        followedAtSec = nowSec()
        scope.launch {
            val s = _settings.value
            val leagues = teams.mapNotNull { leagueById(it.league) }.distinct()
            // Today's and nearby scoreboards carry the freshest live scores.
            val dates = (-1..1).map { today().plus(it, DateTimeUnit.DAY) }
            val boards = leagues.flatMap { l -> dates.map { d -> async { fetchDay(l, d).getOrDefault(emptyList()) } } }
            // Each team's own schedule: its last results and its next games, however far away.
            val schedules = teams.flatMap { t ->
                val league = leagueById(t.league) ?: return@flatMap emptyList()
                listOf(false, true).map { fixtures -> async { teamSchedule(league, t.id, fixtures) } }
            }
            val fresh = boards.awaitAll().flatten().filter(s::followsEvent)
            val fromSchedules = schedules.awaitAll().flatten().filter(s::followsEvent)
            val byKey = LinkedHashMap<String, SportEvent>()
            fromSchedules.forEach { byKey[it.key] = it }
            fresh.forEach { byKey[it.key] = it }
            val events = byKey.values.sortedBy { it.startSec }
            if (events.isNotEmpty() || _followed.value.isEmpty()) {
                val before = _followed.value
                _followed.value = events
                SportsAlerts.onFollowedUpdated(before, events)
            }
        }
    }

    private val scheduleCache = mutableMapOf<String, Pair<Long, List<SportEvent>>>()

    private suspend fun teamSchedule(league: League, teamId: String, fixtures: Boolean): List<SportEvent> {
        val key = "${league.id}/$teamId/$fixtures"
        cacheLock.withLock { scheduleCache[key] }?.let { (at, list) -> if (nowSec() - at < 600) return list }
        val list = fetchLimit.withPermit { runCatching { EspnScores.teamSchedule(league, teamId, fixtures) }.getOrNull() } ?: return emptyList()
        val trimmed = if (fixtures) list.sortedBy { it.startSec }.take(8) else list.sortedByDescending { it.startSec }.take(8)
        cacheLock.withLock { scheduleCache[key] = nowSec() to trimmed }
        return trimmed
    }

    /** Your teams' last results (newest first). */
    fun recentResults(limit: Int = 10): List<SportEvent> =
        _followed.value.filter { it.state == MatchState.POST }.sortedByDescending { it.startSec }.take(limit)

    /** Your teams' live games, then the next ones. */
    fun liveAndUpcoming(limit: Int = 10): List<SportEvent> =
        _followed.value.filter { it.state != MatchState.POST }
            .sortedWith(compareBy<SportEvent> { if (it.state == MatchState.LIVE) 0 else 1 }.thenBy { it.startSec }).take(limit)

    /** Keeps scores fresh while a sports page is on screen: every 30 s when games are live, else every 5 min. */
    fun startLiveUpdates() {
        if (liveJob?.isActive == true) return
        liveJob = scope.launch {
            while (isActive) {
                val anyLive = _day.value.events.any { it.state == MatchState.LIVE } ||
                    _followed.value.any { it.state == MatchState.LIVE }
                delay(if (anyLive) 30_000 else 300_000)
                loadDay(_day.value.offset, force = true)
                refreshFollowed(force = true)
            }
        }
    }

    fun stopLiveUpdates() { liveJob?.cancel(); liveJob = null }

    suspend fun detail(e: SportEvent): MatchDetail = EspnScores.summary(e.league, e.id)

    suspend fun teams(league: League): List<TeamInfo> =
        teamCache[league.id] ?: EspnScores.teams(league).also { teamCache[league.id] = it }

    // --------------------------------------------------------- channel match

    private fun names(side: Side): List<String> =
        listOfNotNull(side.short, side.name, side.abbr?.takeIf { it.length >= 3 })
            .map(IptvSearch::fold).filter { it.length >= 3 }.distinct()

    /**
     * Channels that show [e], without waiting for the network: event channels and broadcasters by name, then the
     * ones [GameChannels] found by what they are showing. Never a channel your playlists and addons don't have.
     */
    fun quickChannelsFor(e: SportEvent, all: List<LiveChannel> = LiveTvRepository.allChannels()): List<LiveChannel> =
        (namedChannels(e, all) + GameChannels.foundFor(e)).distinctBy { it.id }

    /** Channels named after the game or its broadcasters. */
    internal fun namedChannels(e: SportEvent, all: List<LiveChannel>): List<LiveChannel> {
        val print = fingerprint(all)
        quickCache[e.key]?.takeIf { it.first == print }?.let { return it.second }
        val out = LinkedHashMap<String, LiveChannel>()
        val homeNames = e.home?.let(::names).orEmpty()
        val awayNames = e.away?.let(::names).orEmpty()
        val keywords = (e.league.keywords + e.league.name).map(IptvSearch::fold)
        for (ch in all) {
            val name = foldedName(ch)
            val hit = if (e.headToHead) homeNames.any(name::contains) && awayNames.any(name::contains)
            else keywords.any { it.length >= 3 && name.contains(it) } && LiveGenre.of(ch.group) == LiveGenre.SPORTS
            if (hit) out.getOrPut(LiveTvRepository.favouriteKey(ch)) { ch }
        }
        for (b in e.broadcasts) {
            val key = IptvNames.channelKey(b)
            if (key.length < 3) continue
            for (ch in all) if (ch.key == key || ch.key.startsWith(key)) out.getOrPut(LiveTvRepository.favouriteKey(ch)) { ch }
        }
        val list = out.values.toList()
        quickCache[e.key] = print to list
        return list
    }

    /** Changes when the channels do: addon lists swap games without changing in length. */
    private fun fingerprint(all: List<LiveChannel>): Int {
        lastPrint?.let { (list, print) -> if (list === all) return print }
        var h = all.size
        for (ch in all) h = h * 31 + ch.id.hashCode() * 17 + ch.name.hashCode()
        lastPrint = all to h
        return h
    }

    private var lastPrint: Pair<List<LiveChannel>, Int>? = null
    private val quickCache = mutableMapOf<String, Pair<Int, List<LiveChannel>>>()
    private val foldCache = mutableMapOf<String, String>()
    private fun foldedName(ch: LiveChannel): String = foldCache.getOrPut(ch.name) { IptvSearch.fold(ch.name) }

    /** Live channels of the sports genre, for the Channels tab. */
    fun sportsChannels(): List<LiveChannel> {
        val all = LiveTvRepository.allChannels()
        val chosen = _settings.value.sportsChannelKeys
        return if (chosen != null) {
            val set = chosen.toSet()
            all.filter { it.key in set || it.id in set }
        } else {
            all.filter { LiveGenre.of(it.group) == LiveGenre.SPORTS }
        }
    }

    /**
     * Every channel found to show [e], after checking what your sports channels are showing. An addon's copy of a
     * channel is listed beside your playlist's, because it may work when the other doesn't.
     */
    suspend fun channelsFor(e: SportEvent, limit: Int = 40): List<LiveChannel> {
        val all = LiveTvRepository.allChannels()
        if (all.isEmpty()) return emptyList()
        return (namedChannels(e, all) + GameChannels.search(e, all))
            .flatMap { ch -> listOf(ch) + ch.alternatives.filter { AddonLiveTv.isAddon(it.connectionId) } }
            .distinctBy { it.id }
            .take(limit)
    }

    /** Games of your competitions and teams from yesterday to tomorrow. */
    internal suspend fun gamesAround(): List<SportEvent> = coroutineScope {
        val enabled = Leagues.filter { it.id in _settings.value.enabledLeagues }
        val days = (-1..1).map { today().plus(it, DateTimeUnit.DAY) }
        val boards = enabled.flatMap { l -> days.map { d -> async { fetchDay(l, d).getOrDefault(emptyList()) } } }.awaitAll()
        (boards.flatten() + _followed.value).distinctBy { it.key }.sortedBy { it.startSec }
    }
}
