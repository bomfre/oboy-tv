package tv.oboy.app.features.sports

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tv.oboy.app.features.iptv.AddonLiveTv
import tv.oboy.app.features.iptv.GameOnChannel
import tv.oboy.app.features.iptv.IptvSearch
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveGenre
import tv.oboy.app.features.iptv.LiveGuide
import tv.oboy.app.features.iptv.LiveProgramme
import tv.oboy.app.features.iptv.LiveTvRepository

/** Whether a text (a programme, a channel's description, a stream's name) is about a game. */
internal object GameText {
    private val notLive = Regex(
        "\\b(highlights?|replays?|classics?|rewind|full match|review|magazine|preview|best of|resumen|rediffusion|diferido|wiederholung|repeat)\\b",
    )
    private val liveWord = Regex("\\b(live|en vivo|directo|en direct|ao vivo|diretta)\\b")

    /** Folded, with the short forms of team names that guides like written out, between spaces so whole words match. */
    fun fold(text: String): String = (" " + IptvSearch.fold(text) + " ")
        .replace(" utd ", " united ")
        .replace(" man united ", " manchester united ")
        .replace(" man city ", " manchester city ")

    private fun names(side: Side): List<String> = buildList {
        add(side.name)
        add(side.short)
        if (side.name.contains("Tottenham", ignoreCase = true)) add("Spurs")
    }.map(::fold).filter { it.length >= 5 }.distinct()

    private fun mentions(folded: String, side: Side?): Boolean {
        side ?: return false
        return names(side).any(folded::contains) ||
            side.abbr?.takeIf { it.length >= 3 }?.let { folded.contains(fold(it)) } == true
    }

    private fun mentionsByName(folded: String, side: Side?): Boolean = side != null && names(side).any(folded::contains)

    fun isRecording(text: String): Boolean = notLive.containsMatchIn(fold(text))

    fun isAbout(e: SportEvent, text: String): Boolean {
        val folded = fold(text)
        if (notLive.containsMatchIn(folded)) return false
        val competition = (e.league.keywords + e.league.name).map(::fold).any { it.length >= 4 && folded.contains(it) }
        if (!e.headToHead) return competition
        if (mentions(folded, e.home) && mentions(folded, e.away)) return true
        // One team alone also fits a documentary or a club channel, so something must say it's a game.
        val one = mentionsByName(folded, e.home) || mentionsByName(folded, e.away)
        return one && (competition || liveWord.containsMatchIn(folded))
    }
}

/**
 * Finds the channels that show a game by what they say they are showing: the guide of the moment, an addon's
 * description of the channel, and the names of its streams. The picture itself isn't looked at.
 */
internal object GameChannels {
    /** Channels asked over the network in one round; the next round goes on with the ones not asked yet. */
    private const val ASK_PER_ROUND = 60
    private const val FRESH_SEC = 10 * 60L
    private const val SOON_SEC = 3 * 3600L

    private class Seen(val atSec: Long, val programmes: List<LiveProgramme>, val streams: String?)

    private val lock = Mutex()
    private val round = Mutex()
    private val seen = mutableMapOf<String, Seen>()
    private val sportsGroups = mutableMapOf<String, Boolean>()

    /** Channels found by their contents, per game. Replaced whole, so any thread can read it. */
    private var found: Map<String, List<LiveChannel>> = emptyMap()

    /** Channels whose guide, description or streams name [e], from the last check. */
    fun foundFor(e: SportEvent): List<LiveChannel> = found[e.key].orEmpty()

    private fun key(ch: LiveChannel) = LiveTvRepository.favouriteKey(ch)

    /** [ch] and its copies in addons, which have descriptions and streams of their own. */
    private fun copies(ch: LiveChannel): List<LiveChannel> =
        listOf(ch) + ch.alternatives.filter { AddonLiveTv.isAddon(it.connectionId) }

    private suspend fun sportsChannels(all: List<LiveChannel>): List<LiveChannel> {
        val chosen = SportsRepository.settings.value.sportsChannelKeys?.toSet()
        return lock.withLock {
            all.filter { ch ->
                copies(ch).any { c -> sportsGroups.getOrPut(c.group) { LiveGenre.of(c.group) == LiveGenre.SPORTS } } ||
                    (chosen != null && (ch.key in chosen || ch.id in chosen))
            }
        }
    }

    /** Reads what sports channels are showing, the ones not read for longest first. */
    private suspend fun read(channels: List<LiveChannel>) = coroutineScope {
        val now = SportsRepository.nowSec()
        val due = lock.withLock {
            channels.map { it to seen[it.id] }
                .filter { (_, s) -> s == null || now - s.atSec > FRESH_SEC }
                .sortedWith(compareBy({ (ch, _) -> copies(ch).none { AddonLiveTv.isAddon(it.connectionId) } }, { (_, s) -> s?.atSec ?: 0L }))
                .sortedBy { (_, s) -> s != null }
                .take(ASK_PER_ROUND).map { it.first }
        }
        val gate = Semaphore(6)
        due.map { ch ->
            async {
                gate.withPermit {
                    val programmes = if (LiveGuide.supports(ch)) withTimeoutOrNull(20_000) { LiveGuide.nowNext(ch) }.orEmpty() else emptyList()
                    val addon = copies(ch).firstOrNull { AddonLiveTv.isAddon(it.connectionId) }
                    // With a guide there is no need to ask the addon to find links.
                    val streams = if (addon == null || programmes.isNotEmpty()) null else streamNames(addon)
                    lock.withLock { seen[ch.id] = Seen(SportsRepository.nowSec(), programmes, streams) }
                }
            }
        }.awaitAll()
    }

    private suspend fun streamNames(ch: LiveChannel): String? = withTimeoutOrNull(20_000) {
        try {
            AddonLiveTv.streams(ch).joinToString("\n") { listOfNotNull(it.name, it.title, it.description).distinct().joinToString(" ") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }?.ifBlank { null }

    /** The texts that say what [ch] shows at [atSec]. */
    private fun texts(ch: LiveChannel, s: Seen?, atSec: Long): List<String> = buildList {
        copies(ch).forEach { c -> add(c.name); c.about?.let { add("${c.name}\n$it") } }
        s?.programmes?.firstOrNull { it.isOn(atSec) }?.let { add(it.title + "\n" + it.description.orEmpty()) }
        // One line per stream: two streams of different games mustn't read as one game.
        s?.streams?.lines()?.let(::addAll)
    }

    private suspend fun match(e: SportEvent, sports: List<LiveChannel>): List<LiveChannel> {
        val at = maxOf(SportsRepository.nowSec(), e.startSec)
        val snapshot = lock.withLock { seen.toMap() }
        return sports.filter { ch -> texts(ch, snapshot[ch.id], at).any { GameText.isAbout(e, it) } }
    }

    private fun canCheck(e: SportEvent, now: Long) =
        e.state == MatchState.LIVE || (e.state == MatchState.PRE && e.startSec - now < SOON_SEC)

    /** Looks for [e] now, reading more channels first. */
    suspend fun search(e: SportEvent, all: List<LiveChannel>): List<LiveChannel> = withContext(Dispatchers.Default) {
        if (!canCheck(e, SportsRepository.nowSec())) return@withContext emptyList()
        val sports = sportsChannels(all)
        round.withLock { read(sports) }
        match(e, sports).also { list -> lock.withLock { found = found + (e.key to list) } }
    }

    /** One check of every live game and the ones about to start. */
    suspend fun checkOnce() = withContext(Dispatchers.Default) {
        val all = LiveTvRepository.allChannels()
        if (all.isEmpty()) return@withContext
        val now = SportsRepository.nowSec()
        val games = SportsRepository.gamesAround().filter { canCheck(it, now) }
        val sports = sportsChannels(all)
        publish(games, sports, all)
        round.withLock { read(sports) }
        publish(games, sports, all)
    }

    private suspend fun publish(games: List<SportEvent>, sports: List<LiveChannel>, all: List<LiveChannel>) {
        val byGame = games.associate { it.key to match(it, sports) }
        lock.withLock { found = byGame }
        val now = SportsRepository.nowSec()
        val on = LinkedHashMap<String, GameOnChannel>()
        // A programme that starts a little before kick-off is the game's.
        games.filter { it.state == MatchState.LIVE || it.startSec - now < 15 * 60 }.forEach { e ->
            val title = if (e.headToHead) "${e.home!!.short} vs ${e.away!!.short}" else e.name
            SportsRepository.namedChannels(e, all).plus(byGame[e.key].orEmpty())
                .forEach { ch -> on.getOrPut(key(ch)) { GameOnChannel(title, e.leagueName) } }
        }
        // Live sport outside your competitions, when the guide says so.
        val snapshot = lock.withLock { seen.toMap() }
        sports.forEach { ch ->
            val programme = snapshot[ch.id]?.programmes?.firstOrNull { it.isOn(now) } ?: return@forEach
            if (LiveGenre.looksLikeLiveEvent(programme.title) && !GameText.isRecording(programme.title)) {
                on.getOrPut(key(ch)) { GameOnChannel(programme.title, null) }
            }
        }
        LiveTvRepository.setGamesOn(on)
    }

    /** Keeps checking while the caller's page is open. */
    suspend fun keepChecking() {
        while (currentCoroutineContext().isActive) {
            try {
                checkOnce()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Try again on the next round.
            }
            // Come back soon while lists are still loading, later once there is something to show.
            delay(if (LiveTvRepository.state.value.totalChannels == 0) 3_000 else 60_000)
        }
    }
}
