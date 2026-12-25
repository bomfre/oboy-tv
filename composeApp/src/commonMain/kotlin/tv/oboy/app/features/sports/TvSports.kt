package tv.oboy.app.features.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.oboy.app.core.tv.TvClockText
import tv.oboy.app.core.tv.TvEdge
import tv.oboy.app.core.tv.tvRowEnds
import tv.oboy.app.core.tv.TvKeyHint
import tv.oboy.app.core.tv.TvPanel
import tv.oboy.app.core.tv.TvPill
import tv.oboy.app.core.tv.TvRowTitle
import tv.oboy.app.core.tv.tvCard
import tv.oboy.app.core.tv.tvInterfaceOptions
import tv.oboy.app.core.ui.OboyLazyRow
import tv.oboy.app.core.ui.OboyScreenSurface
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.iptv.ChannelLogo
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LivePreview
import tv.oboy.app.features.iptv.LivePreviewGate
import tv.oboy.app.features.iptv.LiveTvPlayback
import tv.oboy.app.features.iptv.LiveGuide
import tv.oboy.app.features.iptv.LiveProgramme
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.multiview.Multiview

private enum class TvSportsTab { MINE, ALL, NETWORKS }

/** What the window beside the rows plays: a channel, and the game it was picked for. */
private class SportsWindow(val channel: LiveChannel, val event: SportEvent?)

/**
 * Sports in the TV interface: rows of games on the left, and on the right a window that keeps a game
 * playing while you look around, with the score and channels of the highlighted game under it.
 */
@Composable
internal fun TvSportsScreen(onBack: () -> Unit, start: FocusRequester = remember { FocusRequester() }) {
    val tokens = MaterialTheme.oboy
    val day by SportsRepository.day.collectAsState()
    val settings by SportsRepository.settings.collectAsState()
    val followed by SportsRepository.followed.collectAsState()
    val live by LiveTvRepository.state.collectAsState()
    val options = tvInterfaceOptions()
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(TvSportsTab.ALL) }
    var sport by rememberSaveable { mutableStateOf<Sport?>(null) }
    var opened by remember { mutableStateOf<SportEvent?>(null) }
    var showLeagues by remember { mutableStateOf(false) }
    var showTeams by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf<SportEvent?>(null) }
    var lookingAt by remember { mutableStateOf<LiveChannel?>(null) }
    var window by remember { mutableStateOf<SportsWindow?>(null) }
    var windowPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        LivePreviewGate.resume()
        SportsRepository.loadDay(day.offset)
        SportsRepository.refreshFollowed()
        LiveTvRepository.refresh()
    }
    LaunchedEffect(Unit) { GameChannels.keepChecking() }
    DisposableEffect(Unit) {
        SportsRepository.startLiveUpdates()
        onDispose { SportsRepository.stopLiveUpdates() }
    }
    PlatformBackHandler(enabled = true) {
        when {
            showTeams -> showTeams = false
            window != null -> window = null
            else -> onBack()
        }
    }
    if (showTeams) {
        OboyScreenSurface { TeamPicker(onDone = { showTeams = false }) }
        return
    }

    val channels = remember(live.totalChannels) { LiveTvRepository.allChannels() }
    val networks = remember(live.totalChannels, settings.sportsChannelKeys) { SportsRepository.sportsChannels().take(600) }
    val onChannels = remember(day.events, followed, channels, live.gamesOn) {
        (day.events + followed).distinctBy { it.key }.associate { it.key to SportsRepository.quickChannelsFor(it, channels) }
    }
    val games = (if (tab == TvSportsTab.MINE) followed else day.events).filter { tab == TvSportsTab.MINE || sport == null || it.league.sport == sport }
    // Scores change while the page is open: always show the newest copy of the highlighted game.
    val shown = looking?.let { l -> games.firstOrNull { it.key == l.key } } ?: games.firstOrNull { it.state == MatchState.LIVE } ?: games.firstOrNull()

    val watch: (LiveChannel) -> Unit = { ch -> scope.launch { LivePreviewGate.release(windowPlaying) { LiveTvPlayback.play(ch); onBack() } } }
    val watchInWindow: (SportEvent) -> Unit = { e ->
        scope.launch {
            val ch = onChannels[e.key]?.firstOrNull() ?: runCatching { SportsRepository.channelsFor(e, limit = 1) }.getOrNull()?.firstOrNull()
            if (ch == null) OboyToastController.show("None of your channels seems to show this game.") else window = SportsWindow(ch, e)
        }
    }

    OboyScreenSurface {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(start = TvEdge - 6.dp, top = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = TvEdge), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TvPill("My sports", { tab = TvSportsTab.MINE }, selected = tab == TvSportsTab.MINE)
                TvPill("All events", { tab = TvSportsTab.ALL; sport = null }, Modifier.focusRequester(start), selected = tab == TvSportsTab.ALL && sport == null)
                TvPill("Channels", { tab = TvSportsTab.NETWORKS }, icon = Icons.Rounded.LiveTv, selected = tab == TvSportsTab.NETWORKS, named = true)
                day.events.map { it.league.sport }.distinct().sortedBy { it.ordinal }.forEach { s ->
                    TvPill(s.label, { tab = TvSportsTab.ALL; sport = s }, icon = sportIcon(s), selected = tab == TvSportsTab.ALL && sport == s)
                }
                Spacer(Modifier.weight(1f))
                TvPill("Competitions", { showLeagues = true }, icon = Icons.Rounded.EmojiEvents)
                TvPill(
                    if (settings.hideScores) "Show scores" else "Hide scores", { SportsRepository.updateSettings { it.copy(hideScores = !it.hideScores) } },
                    icon = if (settings.hideScores) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                )
                TvPill("Multiview", { window?.let { Multiview.add(it.channel) } ?: Multiview.open() }, icon = Icons.Rounded.GridView)
                TvPill("Your teams", { showTeams = true }, icon = Icons.Rounded.StarBorder)
                TvClockText()
            }
            if (tab == TvSportsTab.ALL) DayStrip(day.offset) else Spacer(Modifier.height(12.dp))
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        tab == TvSportsTab.NETWORKS -> Networks(
                            networks, live.loading, onLook = { lookingAt = it }, onPlay = watch, onWindow = { window = SportsWindow(it, null) },
                        )
                        tab == TvSportsTab.MINE && settings.teams.isEmpty() -> Note(
                            "Follow your teams to see their games, scores and channels here.", "Pick your teams",
                        ) { showTeams = true }
                        day.loading && games.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        games.isEmpty() -> Note(
                            day.error ?: if (tab == TvSportsTab.MINE) "No games of your teams right now. Their competitions may be on a break."
                            else "No games on this day in your competitions.",
                            "Choose competitions",
                        ) { showLeagues = true }
                        else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                            val state = games.groupBy { it.state }
                            val mine = compareByDescending<SportEvent> { settings.followsEvent(it) }
                            gamesRow("Live matches", state[MatchState.LIVE].orEmpty().sortedWith(mine.thenByDescending { onChannels[it.key].orEmpty().size }), settings, onChannels, { looking = it }, watchInWindow) { opened = it }
                            gamesRow("Upcoming events", state[MatchState.PRE].orEmpty().sortedWith(compareBy { it.startSec }), settings, onChannels, { looking = it }, watchInWindow) { opened = it }
                            gamesRow("Finished", state[MatchState.POST].orEmpty().sortedWith(mine.thenByDescending { it.startSec }), settings, onChannels, { looking = it }, watchInWindow) { opened = it }
                        }
                    }
                }
                Column(
                    Modifier.width(316.dp).fillMaxHeight().padding(start = 16.dp, end = TvEdge),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val playing = window
                    val screen = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    when {
                        playing != null -> LivePreview(
                            playing.channel, enabled = true, modifier = screen, sound = true, waitMs = 150L, onSports = true, onPlaying = { windowPlaying = it },
                        )
                        tab == TvSportsTab.NETWORKS -> LivePreview(
                            lookingAt, enabled = options.livePreviews, modifier = screen, onSports = true, onPlaying = { windowPlaying = it },
                        )
                        else -> {
                            LaunchedEffect(Unit) { windowPlaying = false }
                            if (shown == null) Box(screen.background(TvPanel, RoundedCornerShape(12.dp)))
                            else MatchArt(shown, settings.hideScores, big = false, modifier = screen)
                        }
                    }
                    if (tab == TvSportsTab.NETWORKS) {
                        (playing?.channel ?: lookingAt)?.let { OnChannel(it, live.gamesOn[LiveTvRepository.favouriteKey(it)]?.title) }
                    } else if (shown != null) {
                        ScoreCard(shown, settings.hideScores)
                        WhereToWatch(shown, onChannels[shown.key].orEmpty(), playing?.channel)
                    }
                    Spacer(Modifier.weight(1f))
                    if (playing != null) TvKeyHint("Back: close the window", Modifier.fillMaxWidth())
                }
            }
            TvKeyHint(
                if (tab == TvSportsTab.NETWORKS) "OK: watch · Hold OK: watch it in the window"
                else "OK: game info and channels · Hold OK: watch it in the window",
                Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            )
        }
    }
    opened?.let { e -> EventSheet(e, settings.hideScores, onDismiss = { opened = null }, play = watch) }
    if (showLeagues) LeaguesSheet(settings, onDismiss = { showLeagues = false })
}

/** The days around the one that is shown. */
@Composable
private fun DayStrip(offset: Int) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (offset + DAYS_BACK - 2).coerceAtLeast(0))
    OboyLazyRow(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), state = list, contentPadding = PaddingValues(start = 6.dp, end = TvEdge),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items((-DAYS_BACK..DAYS_AHEAD).toList(), key = { it }) { d ->
            TvPill(
                dayLabel(d), { SportsRepository.loadDay(d) }, selected = d == offset,
                icon = if (d == 0) Icons.Rounded.Today else null, named = true,
            )
        }
    }
}

private fun LazyListScope.gamesRow(
    title: String,
    games: List<SportEvent>,
    settings: SportsSettings,
    channels: Map<String, List<LiveChannel>>,
    onLook: (SportEvent) -> Unit,
    onWindow: (SportEvent) -> Unit,
    onOpen: (SportEvent) -> Unit,
) {
    if (games.isEmpty()) return
    item(key = "row_$title") {
        Column {
            Row(Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvRowTitle(title)
                Text("${games.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.oboy.colors.textMuted)
            }
            OboyLazyRow(Modifier.tvRowEnds(), contentPadding = PaddingValues(start = 6.dp, end = 24.dp, top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(games.take(80), key = { it.key }) { e ->
                    TvGameCard(e, settings, channels[e.key].orEmpty(), onLook = { onLook(e) }, onWindow = { onWindow(e) }, onOpen = { onOpen(e) })
                }
            }
        }
    }
}

@Composable
private fun TvGameCard(
    e: SportEvent,
    settings: SportsSettings,
    channels: List<LiveChannel>,
    onLook: () -> Unit,
    onWindow: () -> Unit,
    onOpen: () -> Unit,
) {
    val tokens = MaterialTheme.oboy
    Column(Modifier.width(178.dp)) {
        Box(Modifier.tvCard(12.dp, onLongClick = onWindow, onHighlight = onLook, onClick = onOpen)) {
            MatchArt(e, settings.hideScores, big = false, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            if (settings.followsEvent(e)) Icon(
                Icons.Rounded.Star, "One of your teams", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(7.dp).size(14.dp),
            )
            if (channels.isNotEmpty()) Text(
                channels.first().name.take(14).trim() + if (channels.size > 1) " +${channels.size - 1}" else "",
                Modifier.align(Alignment.BottomEnd).padding(7.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1,
            )
        }
        Text(
            if (e.headToHead) "${e.home!!.short} vs ${e.away!!.short}" else e.name, Modifier.padding(top = 7.dp),
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(e.leagueName, style = MaterialTheme.typography.labelSmall, color = tokens.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** LIVE · 1st · 9:05, both teams with their scores, and the competition. */
@Composable
private fun ScoreCard(e: SportEvent, hideScores: Boolean) {
    val tokens = MaterialTheme.oboy
    val isLive = e.state == MatchState.LIVE
    Column(
        Modifier.fillMaxWidth().background(TvPanel, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isLive) Text(
                "LIVE", Modifier.background(LiveRed, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White,
            )
            // The clock gives nothing away; "Final" doesn't either.
            Text(statusText(e), style = MaterialTheme.typography.labelMedium, color = tokens.colors.textSecondary, maxLines = 1)
            Text(
                e.leagueName, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = tokens.colors.textMuted,
                textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (e.headToHead) listOf(e.home!!, e.away!!).forEach { side ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Crest(side.logo, side.abbr ?: side.short, 26)
                Text(
                    side.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (e.state != MatchState.PRE) Text(
                    if (hideScores) "–" else side.score ?: "–", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                )
            }
        } else Text(e.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.colors.textPrimary, maxLines = 2)
    }
}

/** Your channels for the highlighted game, or the broadcasters when none of yours has it. */
@Composable
private fun WhereToWatch(e: SportEvent, quick: List<LiveChannel>, playing: LiveChannel?) {
    val tokens = MaterialTheme.oboy
    // The guide knows more games than the channel names do, but it takes a moment.
    val found by produceState(quick, e.key, quick) {
        value = quick
        delay(700)
        runCatching { SportsRepository.channelsFor(e) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { value = it }
    }
    val best = found.firstOrNull { it.id == playing?.id } ?: found.firstOrNull()
    if (best == null) {
        if (e.broadcasts.isNotEmpty()) Text(
            "On TV: " + e.broadcasts.joinToString(), style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        return
    }
    Row(
        Modifier.fillMaxWidth().background(TvPanel, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChannelLogo(best, Modifier.size(46.dp, 30.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (best.id == playing?.id) "WATCHING ON" else "ON YOUR CHANNELS", style = MaterialTheme.typography.labelSmall,
                color = if (best.id == playing?.id) tokens.colors.accent else tokens.colors.textMuted, maxLines = 1,
            )
            Text(best.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val more = found.filter { it.id != best.id }
            if (more.isNotEmpty()) Text(
                "Also on " + more.take(3).joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** What the highlighted channel shows now and next, under its picture. */
@Composable
private fun OnChannel(channel: LiveChannel, game: String?) {
    val tokens = MaterialTheme.oboy
    val guide by produceState(emptyList<LiveProgramme>(), channel.id) {
        value = emptyList()
        delay(200)
        if (LiveGuide.supports(channel)) value = LiveGuide.nowNext(channel)
    }
    val now = guide.firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TvRowTitle(channel.name)
        game?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = tokens.colors.accent, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        now?.let {
            Text(it.title, style = MaterialTheme.typography.titleSmall, color = tokens.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            it.description?.takeIf(String::isNotBlank)?.let { text ->
                Text(text, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textSecondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        guide.getOrNull(1)?.let {
            Text("Next: ${it.title}", style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Networks(
    list: List<LiveChannel>,
    loading: Boolean,
    onLook: (LiveChannel) -> Unit,
    onPlay: (LiveChannel) -> Unit,
    onWindow: (LiveChannel) -> Unit,
) {
    val tokens = MaterialTheme.oboy
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator() else Text("No sports channels in your playlists yet.", color = tokens.colors.textSecondary)
        }
        return
    }
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(list, key = { it.id }) { ch ->
            Column(
                Modifier.tvCard(12.dp, onLongClick = { onWindow(ch) }, onHighlight = { onLook(ch) }) { onPlay(ch) }.background(TvPanel).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChannelLogo(ch, Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(8.dp)))
                Text(ch.name, style = MaterialTheme.typography.labelMedium, color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Note(text: String, action: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text(text, Modifier.width(380.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.oboy.colors.textSecondary)
        TvPill(action, onClick)
    }
}

private const val DAYS_BACK = 3
private const val DAYS_AHEAD = 7
