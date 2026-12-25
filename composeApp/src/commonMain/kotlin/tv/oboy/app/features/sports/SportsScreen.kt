package tv.oboy.app.features.sports

import tv.oboy.app.core.tv.tvSkipFocus
import tv.oboy.app.core.tv.tvScrollKeys
import androidx.compose.foundation.lazy.rememberLazyListState
import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.tv.TvType
import tv.oboy.app.core.tv.usesTvInterface
import tv.oboy.app.core.tv.TvFocusKeeper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.SportsBaseball
import androidx.compose.material.icons.outlined.SportsBasketball
import androidx.compose.material.icons.outlined.SportsFootball
import androidx.compose.material.icons.outlined.SportsHockey
import androidx.compose.material.icons.outlined.SportsMma
import androidx.compose.material.icons.outlined.SportsMotorsports
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import tv.oboy.app.core.ui.controls.FilledTonalButton
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.ModalBottomSheet
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.Surface
import tv.oboy.app.core.ui.controls.Switch
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveTvPlayback
import kotlin.time.Instant

/** Opens the sports dashboard over whatever is on screen. */
object SportsOverlay {
    enum class Page { DASHBOARD, TEAMS }
    private val _page = MutableStateFlow<Page?>(null)
    val page = _page.asStateFlow()
    fun open(page: Page = Page.DASHBOARD) { _page.value = page }
    fun close() { _page.value = null }
}

@Composable
fun SportsOverlayHost() {
    val page by SportsOverlay.page.collectAsState()
    when (page) {
        null -> Unit
        SportsOverlay.Page.DASHBOARD -> if (usesTvInterface()) {
            val start = remember { FocusRequester() }
            TvFocusKeeper(layer = true, first = start) { TvType { TvSportsScreen(onBack = SportsOverlay::close, start = start) } }
        } else TvFocusKeeper(layer = true) {
            SportsScreen(onBack = SportsOverlay::close)
        }
        SportsOverlay.Page.TEAMS -> TvFocusKeeper(layer = true) {
            tv.oboy.app.core.ui.OboyScreenSurface {
                PlatformBackHandler(enabled = true) { SportsOverlay.close() }
                TeamPicker(onDone = SportsOverlay::close)
            }
        }
    }
}

internal val SportsAccent = Color(0xFF3DDCFF)
internal val LiveRed = Color(0xFFFF4D5E)

internal fun sportIcon(sport: Sport): ImageVector = when (sport) {
    Sport.FOOTBALL -> Icons.Outlined.SportsSoccer
    Sport.BASKETBALL -> Icons.Outlined.SportsBasketball
    Sport.AMERICAN_FOOTBALL -> Icons.Outlined.SportsFootball
    Sport.BASEBALL -> Icons.Outlined.SportsBaseball
    Sport.HOCKEY -> Icons.Outlined.SportsHockey
    Sport.MOTORSPORT -> Icons.Outlined.SportsMotorsports
    Sport.FIGHTING -> Icons.Outlined.SportsMma
}

internal fun clockText(sec: Long): String {
    val t = Instant.fromEpochSeconds(sec).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}

internal fun dayLabel(offset: Int): String = when (offset) {
    0 -> "Today"
    -1 -> "Yesterday"
    1 -> "Tomorrow"
    else -> {
        val d = SportsRepository.dateOf(offset)
        "${d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${d.toString().takeLast(2).trimStart('0')}"
    }
}

private enum class SportsTab(val label: String) { OVERVIEW("Overview"), FOR_YOU("Your teams"), SCORES("Scores"), CHANNELS("Channels") }

/** The sports page: Your teams (their live, coming and past games), Scores (every game by day) and Channels (sports channels). */
@Composable
fun SportsScreen(onBack: () -> Unit) {
    val day by SportsRepository.day.collectAsState()
    val settings by SportsRepository.settings.collectAsState()
    val followed by SportsRepository.followed.collectAsState()
    val liveState by tv.oboy.app.features.iptv.LiveTvRepository.state.collectAsState()
    var tab by remember { mutableStateOf(SportsTab.OVERVIEW) }
    var opened by remember { mutableStateOf<SportEvent?>(null) }
    var showLeagues by remember { mutableStateOf(false) }
    var showTeams by remember { mutableStateOf(false) }
    var sportFilter by remember { mutableStateOf<Sport?>(null) }
    var liveOnly by remember { mutableStateOf(false) }
    var myChannelsOnly by remember { mutableStateOf(false) }
    var teamFilter by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        SportsRepository.loadDay(day.offset)
        SportsRepository.refreshFollowed()
    }
    LaunchedEffect(Unit) { GameChannels.keepChecking() }
    DisposableEffect(Unit) {
        SportsRepository.startLiveUpdates()
        onDispose { SportsRepository.stopLiveUpdates() }
    }
    PlatformBackHandler(enabled = true) { if (showTeams) showTeams = false else onBack() }

    if (showTeams) {
        tv.oboy.app.core.ui.OboyScreenSurface { TeamPicker(onDone = { showTeams = false }) }
        return
    }

    // Channel lists change rarely; work out which games are on your channels once per load.
    val channelCount = liveState.totalChannels
    val onMyChannels = remember(day.events, channelCount, liveState.gamesOn) {
        val all = tv.oboy.app.features.iptv.LiveTvRepository.allChannels()
        day.events.filter { SportsRepository.quickChannelsFor(it, all).isNotEmpty() }.map { it.key }.toSet()
    }
    val todayLive = day.events.filter { it.state == MatchState.LIVE }
    val allChannels = remember(channelCount) { tv.oboy.app.features.iptv.LiveTvRepository.allChannels() }
    val sportsChans = remember(channelCount) { SportsRepository.sportsChannels() }
    val scores = day.events
        .filter { sportFilter == null || it.league.sport == sportFilter }
        .filter { !liveOnly || it.state == MatchState.LIVE }
        .filter { !myChannelsOnly || it.key in onMyChannels }
    val sports = day.events.map { it.league.sport }.distinct()
    val subtitle = when (tab) {
        SportsTab.OVERVIEW -> "${dayLabel(day.offset)} · ${todayLive.size} live · ${day.events.size} games"
        SportsTab.FOR_YOU -> "${settings.teams.size} followed · ${followed.count { it.state == MatchState.LIVE }} of their games live"
        SportsTab.SCORES -> "${dayLabel(day.offset)} · ${day.events.size} events · ${todayLive.size} live"
        SportsTab.CHANNELS -> "Sports channels from your playlists and addons"
    }

    tv.oboy.app.core.ui.OboyScreenSurface {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "header") {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (DeviceMode.isTv) Spacer(Modifier.width(12.dp)) else IconButton(onClick = onBack, modifier = Modifier.tvSkipFocus()) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Column(Modifier.weight(1f)) {
                        Text("Sports", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { showTeams = true }) { Icon(Icons.Default.Star, "Your teams") }
                    IconButton(onClick = { SportsRepository.updateSettings { it.copy(hideScores = !it.hideScores) } }) {
                        Icon(if (settings.hideScores) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            if (settings.hideScores) "Show scores" else "Hide scores")
                    }
                    IconButton(onClick = { showLeagues = true }) { Icon(Icons.Outlined.Tune, "Competitions") }
                }
            }
            item(key = "tabs") {
                // Scrolls sideways when the tabs don't fit, so none gets squeezed.
                tv.oboy.app.core.ui.OboyLazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(SportsTab.entries.size) { i ->
                        val t = SportsTab.entries[i]
                        val on = t == tab
                        Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(if (on) Color.White else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable { tab = t }.padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                t.label,
                                color = if (on) Color.Black else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
            when (tab) {
                SportsTab.OVERVIEW -> {
                    item(key = "ov_chips") {
                        var dayMenu by remember { mutableStateOf(false) }
                        tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                Box {
                                    FilterChip(selected = false, onClick = { dayMenu = true }, label = { Text(dayLabel(day.offset) + " ▾") })
                                    tv.oboy.app.core.ui.controls.DropdownMenu(expanded = dayMenu, onDismissRequest = { dayMenu = false }) {
                                        (-1..6).forEach { off ->
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text(dayLabel(off)) },
                                                onClick = { dayMenu = false; SportsRepository.loadDay(off) },
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                FilterChip(selected = liveOnly, onClick = { liveOnly = !liveOnly }, label = { Text("Live now ${todayLive.size}") },
                                    leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(LiveRed)) })
                            }
                            item { FilterChip(selected = sportFilter == null, onClick = { sportFilter = null }, label = { Text("All sports ${day.events.size}") }) }
                            val counts = day.events.groupingBy { it.league.sport }.eachCount().toList().sortedByDescending { it.second }
                            items(counts, key = { "spc_" + it.first.name }) { (s, n) ->
                                FilterChip(selected = sportFilter == s, onClick = { sportFilter = if (sportFilter == s) null else s },
                                    label = { Text("${s.label} $n") }, leadingIcon = { Icon(sportIcon(s), null, Modifier.size(18.dp)) })
                            }
                        }
                    }
                    if (day.loading && day.events.isEmpty()) item(key = "ov_loading") {
                        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                    day.error?.let { err -> item(key = "ov_error") { Notice(err) } }
                    if (!day.loading && day.events.isEmpty() && day.error == null) item(key = "ov_empty") {
                        Notice("No games on this day in your competitions. Pick more with the settings button at the top.")
                    }
                    sportsOverview(
                        events = if (liveOnly) day.events.filter { it.state == MatchState.LIVE } else day.events,
                        settings = settings,
                        sportFilter = sportFilter,
                        channelsOf = { e -> SportsRepository.quickChannelsFor(e, allChannels) },
                        sportsChannels = sportsChans,
                        onOpen = { opened = it },
                    )
                }
                SportsTab.FOR_YOU -> {
                    if (settings.teams.isEmpty()) {
                        item(key = "teams") {
                            FollowTeamsCard(0, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { showTeams = true }
                        }
                        if (todayLive.isNotEmpty()) {
                            item(key = "live_h") { SectionTitle("Live now", null, LiveRed) }
                            items(todayLive, key = { "live_" + it.key }) { e -> EventRow(e, settings.hideScores, false) { opened = e } }
                        }
                    } else {
                        item(key = "team_chips") {
                            tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item { FilterChip(selected = teamFilter == null, onClick = { teamFilter = null }, label = { Text("All my teams") }) }
                                items(settings.teams, key = { "tc_" + it.league + it.id }) { t ->
                                    val key = t.league + "#" + t.id
                                    FilterChip(
                                        selected = teamFilter == key,
                                        onClick = { teamFilter = if (teamFilter == key) null else key },
                                        label = { Text(t.name, maxLines = 1) },
                                        leadingIcon = { Crest(t.logo, t.name, 20) },
                                    )
                                }
                                item { FilterChip(selected = false, onClick = { showTeams = true }, label = { Text("Edit teams") }, leadingIcon = { Icon(Icons.Default.Star, null, Modifier.size(18.dp)) }) }
                            }
                        }
                        val picked = settings.teams.firstOrNull { it.league + "#" + it.id == teamFilter }
                        val mineAll = if (picked == null) followed else followed.filter { it.league.id == picked.league && it.involves(picked.id) }
                        val live = mineAll.filter { it.state == MatchState.LIVE }
                        val upcoming = mineAll.filter { it.state == MatchState.PRE }.sortedBy { it.startSec }.take(12)
                        val results = mineAll.filter { it.state == MatchState.POST }.sortedByDescending { it.startSec }.take(12)
                        if (live.isNotEmpty()) {
                            item(key = "mlive_h") { SectionTitle("Live now", null, LiveRed) }
                            item(key = "mlive") { LiveMatchPager(live, settings.hideScores, Modifier.padding(top = 4.dp)) { opened = it } }
                        }
                        if (upcoming.isNotEmpty()) {
                            item(key = "mup_h") { SectionTitle("Coming up", Icons.Default.Star) }
                            items(upcoming, key = { "mup_" + it.key }) { e -> EventRow(e, settings.hideScores, true) { opened = e } }
                        }
                        if (results.isNotEmpty()) {
                            item(key = "mres_h") { SectionTitle("Results", null) }
                            items(results, key = { "mres_" + it.key }) { e -> EventRow(e, settings.hideScores, true) { opened = e } }
                        }
                        if (mineAll.isEmpty()) item(key = "quiet") {
                            Notice("Looking for your teams' games. If nothing shows, their competitions may be on a break.")
                        }
                    }
                }
                SportsTab.SCORES -> {
                    item(key = "filters") {
                        tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { FilterChip(selected = liveOnly, onClick = { liveOnly = !liveOnly }, label = { Text("Live") }) }
                            item { FilterChip(selected = myChannelsOnly, onClick = { myChannelsOnly = !myChannelsOnly }, label = { Text("On my channels") }) }
                            items((-3..6).toList()) { off ->
                                FilterChip(selected = off == day.offset, onClick = { SportsRepository.loadDay(off) }, label = { Text(dayLabel(off)) })
                            }
                        }
                    }
                    if (sports.size > 1) item(key = "sports") {
                        tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { FilterChip(selected = sportFilter == null, onClick = { sportFilter = null }, label = { Text("All sports") }) }
                            items(sports) { s ->
                                FilterChip(selected = sportFilter == s, onClick = { sportFilter = if (sportFilter == s) null else s },
                                    label = { Text(s.label) }, leadingIcon = { Icon(sportIcon(s), null, Modifier.size(18.dp)) })
                            }
                        }
                    }
                    if (day.loading && day.events.isEmpty()) item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                    day.error?.let { err -> item(key = "error") { Notice(err) } }
                    if (!day.loading && day.error == null && scores.isEmpty()) item(key = "empty") {
                        Notice(when {
                            liveOnly -> "Nothing live right now."
                            myChannelsOnly -> "None of these games is on a channel of yours, as far as the names tell."
                            else -> "No games on this day in your competitions. Pick more with the settings button at the top."
                        })
                    }
                    val live = scores.filter { it.state == MatchState.LIVE }
                    if (live.isNotEmpty() && !liveOnly) {
                        item(key = "slive_h") { SectionTitle("Live now", null, LiveRed) }
                        items(live, key = { "slive_" + it.key }) { e -> EventRow(e, settings.hideScores, settings.followsEvent(e)) { opened = e } }
                    }
                    (if (liveOnly) scores else scores.filter { it.state != MatchState.LIVE }).groupBy { it.leagueName }.forEach { (league, list) ->
                        item(key = "lg_$league") { SectionTitle(league, sportIcon(list.first().league.sport)) }
                        items(list, key = { "ev_" + it.key }) { e -> EventRow(e, settings.hideScores, settings.followsEvent(e)) { opened = e } }
                    }
                }
                SportsTab.CHANNELS -> {
                    val chans = SportsRepository.sportsChannels().take(600)
                    if (chans.isEmpty()) item(key = "nochan") {
                        Notice(if (liveState.loading) "Loading your channels…" else "No sports channels in your playlists or addons yet.")
                    }
                    items(chans, key = { "c_" + it.id }) { ch ->
                        Row(
                            Modifier.fillMaxWidth().clickable { LiveTvPlayback.play(ch); onBack() }.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Crest(ch.logo, ch.name, 38)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ch.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                liveState.gamesOn[tv.oboy.app.features.iptv.LiveTvRepository.favouriteKey(ch)]?.let { game ->
                                    Text("Live: ${game.title}", style = MaterialTheme.typography.bodySmall, color = SportsAccent,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(tv.oboy.app.features.iptv.IptvNames.cleanCategory(ch.group), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            Icon(Icons.Default.PlayArrow, "Watch", tint = SportsAccent)
                        }
                    }
                }
            }
        }
    }

    opened?.let { e -> EventSheet(e, settings.hideScores, onDismiss = { opened = null }, onWatch = { onBack() }) }
    if (showLeagues) LeaguesSheet(settings, onDismiss = { showLeagues = false })
}

/** Big swipeable match cards: live games first. Swipe to the next game; tap Watch to play it on your channel. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun LiveMatchPager(events: List<SportEvent>, hideScores: Boolean, modifier: Modifier = Modifier, onOpen: (SportEvent) -> Unit) {
    if (events.isEmpty()) return
    val pager = androidx.compose.foundation.pager.rememberPagerState { events.size }
    Column(modifier.fillMaxWidth()) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 10.dp,
        ) { i -> LiveMatchCard(events[i], hideScores) { onOpen(events[i]) } }
        if (events.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                repeat(events.size) { i ->
                    Box(Modifier.padding(horizontal = 3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) SportsAccent else Color.White.copy(alpha = 0.3f)))
                }
            }
        }
    }
}

@Composable
private fun LiveMatchCard(e: SportEvent, hideScores: Boolean, onOpen: () -> Unit) {
    val live by tv.oboy.app.features.iptv.LiveTvRepository.state.collectAsState()
    val channels = remember(e.key, live.totalChannels, live.gamesOn) { SportsRepository.quickChannelsFor(e) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF0F3B2E), Color(0xFF14284A), Color(0xFF3A1D63))))
            .clickable(onClick = onOpen).padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (e.state == MatchState.LIVE) {
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("LIVE", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
            }
            Text(e.leagueName, Modifier.weight(1f), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(statusText(e), color = if (e.state == MatchState.LIVE) LiveRed else Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        if (e.headToHead) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Crest(e.home!!.logo, e.home.short, 52)
                    Text(e.home.short, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    if (e.state == MatchState.PRE) clockText(e.startSec)
                    else if (hideScores) "• – •" else "${e.home!!.score ?: "-"} – ${e.away!!.score ?: "-"}",
                    color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Crest(e.away!!.logo, e.away.short, 52)
                    Text(e.away.short, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(sportIcon(e.league.sport), null, tint = Color.White, modifier = Modifier.size(34.dp))
                Spacer(Modifier.width(12.dp))
                Text(e.name, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                channels.firstOrNull()?.let { "On ${it.name}" + if (channels.size > 1) "  +${channels.size - 1} more" else "" }
                    ?: if (DeviceMode.isTv) "Press OK for channels and match centre" else "Tap for channels and match centre",
                Modifier.weight(1f), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            channels.firstOrNull()?.let { ch ->
                FilledTonalButton(onClick = { LiveTvPlayback.play(ch); SportsOverlay.close() }) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Watch")
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp))
}

@Composable
private fun SectionTitle(text: String, icon: ImageVector?, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = tint)
        else Box(Modifier.size(9.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = tint, fontWeight = FontWeight.Bold)
    }
}

/** The big "Follow your teams" card from Home and the dashboard. */
@Composable
fun FollowTeamsCard(count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF123A57), Color(0xFF3A1D63))))
            .clickable(onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.EmojiEvents, null, tint = SportsAccent)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(if (count == 0) "Follow your teams" else "Your teams ($count)",
                style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text(
                if (count == 0) "See their games, live scores and where to watch them first."
                else "Add or remove teams you follow.",
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f),
            )
        }
        Text(if (count == 0) "Pick" else "Edit", color = SportsAccent, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun Crest(url: String?, fallback: String, size: Int = 30) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
        if (url != null) AsyncImage(model = url, contentDescription = null, modifier = Modifier.size((size - 4).dp))
        else Text(fallback.take(2).uppercase(), style = MaterialTheme.typography.labelSmall)
    }
}

internal fun statusText(e: SportEvent): String {
    val date = Instant.fromEpochSeconds(e.startSec).toLocalDateTime(TimeZone.currentSystemDefault()).date
    val offset = (date.toEpochDays() - SportsRepository.dateOf(0).toEpochDays()).toInt()
    val day = if (offset == 0) null else dayLabel(offset)
    return when (e.state) {
        MatchState.PRE -> listOfNotNull(day, clockText(e.startSec)).joinToString(" ")
        MatchState.LIVE -> e.detail ?: "Live"
        MatchState.POST -> listOfNotNull(e.detail ?: "Final", day).joinToString(" · ")
    }
}

@Composable
internal fun EventRow(e: SportEvent, hideScores: Boolean, mine: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (mine) 0.6f else 0.32f))
            .then(if (e.state == MatchState.LIVE) Modifier.border(1.dp, LiveRed.copy(alpha = 0.5f), RoundedCornerShape(16.dp)) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(statusText(e), style = MaterialTheme.typography.labelMedium, maxLines = 2, textAlign = TextAlign.Center,
                color = if (e.state == MatchState.LIVE) LiveRed else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (e.state == MatchState.LIVE) FontWeight.Bold else FontWeight.Normal)
        }
        Spacer(Modifier.width(10.dp))
        if (e.headToHead) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SideLine(e.home!!, e.state, hideScores)
                SideLine(e.away!!, e.state, hideScores)
            }
        } else {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Icon(sportIcon(e.league.sport), null, Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(e.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SideLine(s: Side, state: MatchState, hideScores: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Crest(s.logo, s.abbr ?: s.short, 24)
        Spacer(Modifier.width(10.dp))
        Text(s.short, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (s.winner) FontWeight.Bold else FontWeight.Normal)
        if (state != MatchState.PRE && s.score != null) {
            Text(if (hideScores) "•" else s.score, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** A small card for horizontal rows on Home. */
@Composable
internal fun EventCard(e: SportEvent, hideScores: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(210.dp).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .then(if (e.state == MatchState.LIVE) Modifier.border(1.dp, LiveRed.copy(alpha = 0.6f), RoundedCornerShape(18.dp)) else Modifier)
            .clickable(onClick = onClick).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.leagueName, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(statusText(e), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                color = if (e.state == MatchState.LIVE) LiveRed else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        if (e.headToHead) {
            SideLine(e.home!!, e.state, hideScores)
            Spacer(Modifier.height(6.dp))
            SideLine(e.away!!, e.state, hideScores)
        } else {
            Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 54.dp))
        }
    }
}

/** A game's score, key moments, statistics and the channels of your playlists that show it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventSheet(
    e: SportEvent,
    hideScores: Boolean,
    onDismiss: () -> Unit,
    onWatch: () -> Unit = {},
    play: (LiveChannel) -> Unit = { LiveTvPlayback.play(it) },
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var reveal by remember { mutableStateOf(!hideScores) }
    val channels by produceState<List<LiveChannel>?>(null, e.key) { value = runCatching { SportsRepository.channelsFor(e) }.getOrDefault(emptyList()) }
    val detail by produceState<MatchDetail?>(null, e.key) {
        value = if (e.state == MatchState.PRE) MatchDetail() else runCatching { SportsRepository.detail(e) }.getOrDefault(MatchDetail())
    }
    val settings by SportsRepository.settings.collectAsState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = tv.oboy.app.core.ui.oboySheetColor()) {
        val listState = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxWidth().tvScrollKeys(listState, alone = channels?.isEmpty() == true && reveal),
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        ) {
            item {
                Text(e.leagueName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                if (e.headToHead) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        BigSide(e.home!!, settings, Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                            if (e.state == MatchState.PRE) {
                                Text(clockText(e.startSec), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            } else if (reveal) {
                                Text("${e.home.score ?: "-"}  –  ${e.away!!.score ?: "-"}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            } else {
                                TextButton(onClick = { reveal = true }) { Text("Show score") }
                            }
                            Text(statusText(e).takeIf { e.state != MatchState.PRE } ?: "Kick-off",
                                color = if (e.state == MatchState.LIVE) LiveRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge)
                        }
                        BigSide(e.away!!, settings, Modifier.weight(1f))
                    }
                } else {
                    Text(e.name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text(statusText(e), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        color = if (e.state == MatchState.LIVE) LiveRed else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val where = listOfNotNull(detail?.venue ?: e.venue, detail?.city).joinToString(" · ")
                if (where.isNotBlank()) {
                    Text(where, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                }
                if (e.broadcasts.isNotEmpty()) {
                    Text("On TV: " + e.broadcasts.joinToString(), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
                Spacer(Modifier.height(18.dp))
                Text("WATCH ON YOUR CHANNELS", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
            }
            when (val list = channels) {
                null -> item { Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp))
                    Text("Looking through your channels…", style = MaterialTheme.typography.bodyMedium)
                } }
                else -> if (list.isEmpty()) item {
                    Text("None of your channels shows this game, as far as their names, guides and streams tell.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else items(list, key = { "ch_" + it.id }) { ch ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .clickable { play(ch); onDismiss(); onWatch() }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Crest(ch.logo, ch.name, 34)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(ch.sourceName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        IconButton(onClick = { tv.oboy.app.features.multiview.Multiview.add(ch); onDismiss() }) {
                            Icon(Icons.Default.GridView, "Add to multiview", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.PlayArrow, "Watch", tint = SportsAccent)
                    }
                }
            }
            val d = detail
            if (reveal && d != null && d.moments.isNotEmpty()) {
                item { Text("KEY MOMENTS", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)) }
                items(d.moments) { m ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text(m.clock, Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium,
                            color = if (m.scoring) SportsAccent else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(m.text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (m.scoring) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            if (reveal && d != null && d.stats.isNotEmpty()) {
                item { Text("STATISTICS", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)) }
                items(d.stats) { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(s.home, Modifier.width(56.dp), fontWeight = FontWeight.Bold)
                        Text(s.label, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(s.away, Modifier.width(56.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BigSide(s: Side, settings: SportsSettings, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Crest(s.logo, s.abbr ?: s.short, 56)
        Spacer(Modifier.height(6.dp))
        Text(s.short, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LeaguesSheet(settings: SportsSettings, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = tv.oboy.app.core.ui.oboySheetColor()) {
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            item {
                Text("Competitions", style = MaterialTheme.typography.titleLarge)
                Text("Scores come from these. Fewer means a faster page.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
            }
            Sport.entries.forEach { sport ->
                val list = Leagues.filter { it.sport == sport }
                item(key = "s_" + sport.name) {
                    Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(sportIcon(sport), null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(sport.label.uppercase(), style = MaterialTheme.typography.labelLarge)
                    }
                }
                items(list, key = { it.id }) { l ->
                    Row(Modifier.fillMaxWidth().clickable { SportsRepository.toggleLeague(l.id) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(l.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = l.id in settings.enabledLeagues, onCheckedChange = { SportsRepository.toggleLeague(l.id) })
                    }
                }
            }
        }
    }
}

/** Follow teams: pick a competition, then tap teams to follow or unfollow them. */
@Composable
fun TeamPicker(onDone: () -> Unit) {
    val settings by SportsRepository.settings.collectAsState()
    val teamLeagues = Leagues.filter { it.sport != Sport.MOTORSPORT && it.sport != Sport.FIGHTING }
    var league by remember { mutableStateOf(teamLeagues.first { it.id in settings.enabledLeagues || it.defaultOn }) }
    var query by remember { mutableStateOf("") }
    val teams by produceState<List<TeamInfo>?>(null, league.id) {
        value = null
        value = runCatching { SportsRepository.teams(league) }.getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (DeviceMode.isTv) Spacer(Modifier.width(12.dp)) else IconButton(onClick = onDone, modifier = Modifier.tvSkipFocus()) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text("Follow your teams", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${settings.teams.size} followed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = onDone, modifier = Modifier.padding(end = 8.dp)) { Text("Done") }
        }
        if (settings.teams.isNotEmpty()) {
            tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(settings.teams, key = { it.league + it.id }) { t ->
                    FilterChip(selected = true, onClick = { SportsRepository.toggleTeam(t) }, label = { Text(t.name) },
                        leadingIcon = { Crest(t.logo, t.name, 20) })
                }
            }
        }
        tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(teamLeagues, key = { it.id }) { l ->
                FilterChip(selected = l == league, onClick = { league = l; query = "" }, label = { Text(l.name) })
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Search ${league.name}") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        when (val list = teams) {
            null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> {
                val shown = if (query.isBlank()) list else list.filter { it.name.contains(query.trim(), ignoreCase = true) }
                if (shown.isEmpty()) Notice(if (list.isEmpty()) "Couldn't load the teams. Check your connection." else "No team matches.")
                LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                    items(shown, key = { it.id }) { t ->
                        val on = settings.follows(t.league, t.id)
                        Row(Modifier.fillMaxWidth().clickable { SportsRepository.toggleTeam(t) }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Crest(t.logo, t.name, 34)
                            Spacer(Modifier.width(14.dp))
                            Text(t.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            if (on) Icon(Icons.Default.Check, "Following", tint = SportsAccent)
                        }
                    }
                }
            }
        }
    }
}
