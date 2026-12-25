package tv.oboy.app.features.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.oboy.app.core.tv.TvClockText
import tv.oboy.app.core.tv.TvEdge
import tv.oboy.app.core.tv.returnFocus
import tv.oboy.app.core.tv.TvKeyHint
import tv.oboy.app.core.tv.TvPanel
import tv.oboy.app.core.tv.TvPill
import tv.oboy.app.core.tv.TvRowTitle
import tv.oboy.app.core.tv.rememberNowSec
import tv.oboy.app.core.tv.tvCard
import tv.oboy.app.core.tv.tvClock
import tv.oboy.app.core.tv.tvDate
import tv.oboy.app.core.tv.tvInterfaceOptions
import tv.oboy.app.core.ui.LocalScreenActive
import tv.oboy.app.core.ui.OboyLazyRow
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.core.ui.controls.Dialog
import tv.oboy.app.core.ui.controls.OutlinedTextField
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.core.ui.oboySheetColor
import tv.oboy.app.features.multiview.Multiview
import tv.oboy.app.features.servers.ServerRepository

private enum class TvLiveTab { GUIDE, CHANNELS }

/** What the panel at the top tells about: a channel and the programme that is highlighted. */
internal data class TvLiveInfo(val channel: LiveChannel, val programme: LiveProgramme?)

/** Live TV of the TV interface: the guide or the channel list, with a big info panel and a live preview. */
@Composable
internal fun TvLiveScreen(modifier: Modifier = Modifier) {
    val state by LiveTvRepository.state.collectAsState()
    val servers by ServerRepository.uiState.collectAsState()
    LaunchedEffect(servers.revision, servers.connections.size) { LiveTvRepository.refresh() }
    val options = tvInterfaceOptions()
    val active = LocalScreenActive.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(TvLiveTab.GUIDE) }
    var choosing by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var info by remember { mutableStateOf<TvLiveInfo?>(null) }
    var menuFor by remember { mutableStateOf<LiveChannel?>(null) }
    var previewPlaying by remember { mutableStateOf(false) }
    val programmes = remember { mutableStateMapOf<String, List<LiveProgramme>>() }

    // The start page of the other layouts has no list. Here that is Favourites, or everything without any.
    LaunchedEffect(state.view, state.favourites.isEmpty(), state.totalChannels > 0) {
        if (state.view == LiveView.Home && state.totalChannels > 0) {
            LiveTvRepository.open(if (state.favourites.isNotEmpty()) LiveView.Favourites else LiveView.All)
        }
    }
    LaunchedEffect(active) { if (active) LivePreviewGate.resume() }
    fun closeSearch() { searching = false; LiveTvRepository.search("") }
    PlatformBackHandler(enabled = active && searching) { closeSearch() }

    val play: (LiveChannel) -> Unit = { ch -> scope.launch { LivePreviewGate.release(previewPlaying) { LiveTvPlayback.play(ch) } } }
    menuFor?.let { ch -> GuideSheet(ch, onDismiss = { menuFor = null }) }
    if (choosing) TvChannelChooser(state, onDismiss = { choosing = false })

    Column(modifier.fillMaxSize().padding(start = 12.dp, top = 16.dp)) {
        val now by rememberNowSec()
        Row(
            // Not further left than the lists below: Left there would land up here instead of on the menu.
            Modifier.fillMaxWidth().padding(start = 6.dp, end = TvEdge), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TvPill("Guide", { tab = TvLiveTab.GUIDE }, icon = Icons.Rounded.CalendarMonth, selected = tab == TvLiveTab.GUIDE)
            TvPill("Channels", { tab = TvLiveTab.CHANNELS }, icon = Icons.AutoMirrored.Rounded.ViewList, selected = tab == TvLiveTab.CHANNELS)
            TvPill("Search", { if (searching) closeSearch() else searching = true }, icon = Icons.Rounded.Search, selected = searching)
            TvPill("Multiview", { Multiview.open() }, icon = Icons.Rounded.GridView)
            TvPill(state.view.title, { choosing = true }, icon = Icons.Rounded.Tune, named = true, modifier = Modifier.widthIn(max = 260.dp))
            Spacer(Modifier.weight(1f))
            Text(tvDate(now), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.oboy.colors.textSecondary, maxLines = 1)
            TvClockText()
        }
        if (searching) {
            OutlinedTextField(
                state.query, LiveTvRepository::search, Modifier.padding(top = 10.dp).width(420.dp), singleLine = true,
                placeholder = { Text("Search ${state.view.title}") }, shape = RoundedCornerShape(16.dp),
            )
        }
        when {
            state.channels.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.loading) CircularProgressIndicator()
                else Text(
                    if (state.query.isNotBlank()) "No channels match \"${state.query}\"." else if (state.view == LiveView.LiveSports) "No channel of yours is showing live sport right now, as far as their names and guides tell." else "No channels here.",
                    color = MaterialTheme.oboy.colors.textMuted,
                )
            }
            tab == TvLiveTab.GUIDE -> {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, end = TvEdge).height(if (searching) 96.dp else 136.dp)) {
                    TvInfoPanel(info, now, state.favourites, Modifier.weight(1f).fillMaxHeight())
                    Spacer(Modifier.width(20.dp))
                    LivePreview(
                        info?.channel, enabled = options.livePreviews && menuFor == null,
                        modifier = Modifier.fillMaxHeight().width(if (searching) 170.dp else 242.dp), onPlaying = { previewPlaying = it },
                    )
                }
                Spacer(Modifier.height(10.dp))
                // Another list starts at its top again.
                key(state.view, state.selectedSource, state.query) { TvGuideGrid(
                    state.channels, programmes, state.favourites, now, onHighlight = { info = it },
                    onPlay = play, onMenu = { menuFor = it }, modifier = Modifier.weight(1f).fillMaxWidth(),
                ) }
                TvKeyHint("OK: watch, or set a reminder · Hold OK: more options", Modifier.padding(vertical = 5.dp))
            }
            else -> TvChannelsTab(
                state, programmes, info, now, onHighlight = { info = it }, onPlay = play, onMenu = { menuFor = it },
                previewEnabled = options.livePreviews && menuFor == null, onPreviewPlaying = { previewPlaying = it },
            )
        }
    }
}

/** Loads the day of [channel] into [into] once the list has settled on it. */
@Composable
internal fun LoadGuide(channel: LiveChannel, into: SnapshotStateMap<String, List<LiveProgramme>>) {
    LaunchedEffect(channel.id) {
        if (into[channel.id] != null) return@LaunchedEffect
        delay(180)
        into[channel.id] = if (LiveGuide.supports(channel)) runCatching { LiveGuide.day(channel) }.getOrDefault(emptyList()) else emptyList()
    }
}

@Composable
private fun TvInfoPanel(info: TvLiveInfo?, now: Long, favourites: Set<String>, modifier: Modifier) {
    val tokens = MaterialTheme.oboy
    if (info == null) { Spacer(modifier); return }
    val p = info.programme
    val live = p == null || p.isOn(now)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(112.dp).clip(RoundedCornerShape(14.dp)).background(TvPanel), contentAlignment = Alignment.Center) {
            ChannelLogo(info.channel, Modifier.fillMaxSize().padding(10.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (LiveTvRepository.favouriteKey(info.channel) in favourites) {
                    Icon(Icons.Rounded.Star, "Favourite", tint = tokens.colors.accent, modifier = Modifier.size(14.dp))
                }
                Text(
                    listOfNotNull(info.channel.number?.toString(), info.channel.name).joinToString("  "),
                    Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TvBadge(if (live) "ON NOW" else if (p.startSec > now) "LATER" else "EARLIER", strong = live)
            }
            Text(
                p?.title ?: info.channel.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (p != null) {
                val left = ((p.endSec - now + 59) / 60).coerceAtLeast(1)
                Text(
                    listOfNotNull(
                        tvDate(p.startSec).takeIf { it != tvDate(now) }, "${tvClock(p.startSec)} – ${tvClock(p.endSec)}",
                        if (live) "$left min left" else null, LiveTvRepository.groupLabel(info.channel.group),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = tokens.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (live) TvProgress(p.progress(now), Modifier.widthIn(max = 260.dp).fillMaxWidth())
                p.description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Text(LiveTvRepository.groupLabel(info.channel.group), style = MaterialTheme.typography.bodySmall, color = tokens.colors.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun TvBadge(text: String, strong: Boolean = false) {
    val tokens = MaterialTheme.oboy
    Text(
        text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1,
        color = if (strong) tokens.colors.accent else tokens.colors.textSecondary,
        modifier = Modifier.background(if (strong) tokens.colors.accent.copy(alpha = 0.18f) else TvPanel, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
internal fun TvProgress(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(MaterialTheme.oboy.colors.accent))
    }
}

/** Lists down the left, its channels in the middle, and the highlighted channel with what is on at the right. */
@Composable
private fun TvChannelsTab(
    state: LiveTvUiState,
    programmes: SnapshotStateMap<String, List<LiveProgramme>>,
    info: TvLiveInfo?,
    now: Long,
    onHighlight: (TvLiveInfo) -> Unit,
    onPlay: (LiveChannel) -> Unit,
    onMenu: (LiveChannel) -> Unit,
    previewEnabled: Boolean,
    onPreviewPlaying: (Boolean) -> Unit,
) {
    val tokens = MaterialTheme.oboy
    val listState = rememberLazyListState()
    // Back from a channel that was started here: on that channel again.
    var startedId by rememberSaveable { mutableStateOf<String?>(null) }
    var backId by remember { mutableStateOf(startedId) }
    val backTo = remember { FocusRequester() }
    var backThere by remember { mutableStateOf(false) }
    LaunchedEffect(state.view, state.selectedSource) {
        val index = state.channels.indexOfFirst { it.id == backId }
        listState.scrollToItem((index - 2).coerceAtLeast(0))
        if (index >= 0) returnFocus(backTo) { backThere || backId == null }
        backId = null
        startedId = null
    }
    fun infoFor(ch: LiveChannel) = TvLiveInfo(ch, programmes[ch.id]?.firstOrNull { it.isOn(now) })
    LaunchedEffect(state.channels.firstOrNull()?.id) {
        val shown = info?.channel?.id
        if (state.channels.none { it.id == shown }) state.channels.firstOrNull()?.let { onHighlight(infoFor(it)) }
    }
    Row(Modifier.fillMaxSize().padding(top = 14.dp, end = TvEdge), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LazyColumn(Modifier.width(196.dp).fillMaxHeight(), contentPadding = PaddingValues(4.dp, 4.dp, 4.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(tvChannelLists(state), key = { it.key }) { entry ->
                Row(
                    Modifier.fillMaxWidth().tvCard(10.dp, grow = 1.02f) { LiveTvRepository.open(entry.view) }
                        .background(if (entry.view == state.view) tokens.colors.accent.copy(alpha = 0.24f) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    entry.icon?.let { Icon(it, null, Modifier.padding(end = 8.dp).size(16.dp), tint = tokens.colors.textSecondary) }
                    Text(entry.view.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    entry.count?.let { Text("$it", style = MaterialTheme.typography.labelSmall, color = tokens.colors.textMuted) }
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxHeight().onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) backId = null; false },
            listState, contentPadding = PaddingValues(6.dp, 4.dp, 6.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(state.channels, key = { i, c -> "$i|${c.id}" }) { _, ch ->
                LoadGuide(ch, programmes)
                val on = programmes[ch.id]?.firstOrNull { it.isOn(now) }
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (ch.id == backId) Modifier.focusRequester(backTo).onFocusChanged { backThere = it.hasFocus } else Modifier)
                        .tvCard(12.dp, grow = 1.02f, onLongClick = { onMenu(ch) }, onHighlight = { onHighlight(infoFor(ch)) }) { startedId = ch.id; onPlay(ch) }
                        .background(TvPanel).padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChannelLogo(ch, Modifier.size(58.dp, 36.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(ch.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.gamesOn[LiveTvRepository.favouriteKey(ch)]?.takeIf { state.view == LiveView.LiveSports }?.let { game ->
                            Text(
                                listOfNotNull(game.title, game.competition).joinToString(" · "), style = MaterialTheme.typography.labelMedium,
                                color = tokens.colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (on != null) {
                            Text(on.title, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TvProgress(on.progress(now), Modifier.fillMaxWidth())
                        }
                    }
                    if (LiveTvRepository.favouriteKey(ch) in state.favourites) Icon(Icons.Rounded.Star, "Favourite", tint = tokens.colors.accent, modifier = Modifier.size(16.dp))
                }
            }
        }
        Column(Modifier.width(300.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LivePreview(info?.channel, previewEnabled, Modifier.fillMaxWidth().height(168.dp), onPlaying = onPreviewPlaying)
            info?.let { shown ->
                TvRowTitle(shown.channel.name)
                val next = programmes[shown.channel.id].orEmpty().filter { it.endSec > now }.take(6)
                if (next.isEmpty()) Text("No guide for this channel.", style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted)
                next.forEachIndexed { i, p ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tvClock(p.startSec), style = MaterialTheme.typography.labelMedium, color = if (i == 0) tokens.colors.accent else tokens.colors.textMuted)
                        Text(p.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (i == 0) tokens.colors.textPrimary else tokens.colors.textSecondary)
                    }
                }
                Spacer(Modifier.weight(1f))
                TvKeyHint("OK: watch · Hold OK: more options", Modifier.padding(bottom = 8.dp))
            }
        }
    }
}

private class ChannelList(val key: String, val view: LiveView, val count: Int?, val icon: ImageVector?)

/** Everything that can fill the guide: Favourites, all channels, your folders, then the categories. */
private fun tvChannelLists(state: LiveTvUiState): List<ChannelList> = buildList {
    if (state.favourites.isNotEmpty()) add(ChannelList("fav", LiveView.Favourites, state.favourites.size, Icons.Rounded.Favorite))
    add(ChannelList("all", LiveView.All, state.totalChannels, Icons.Rounded.LiveTv))
    if (state.genreCounts.any { it.first == LiveGenre.SPORTS }) add(ChannelList("sports", LiveView.LiveSports, null, Icons.Rounded.EmojiEvents))
    state.folders.forEach { (name, keys) -> add(ChannelList("folder:$name", LiveView.Folder(name), keys.size, Icons.Rounded.Folder)) }
    val counts = state.categories.toMap()
    state.pinned.forEach { g -> counts[g]?.let { add(ChannelList("pin:$g", LiveView.Category(g), it, Icons.Rounded.Star)) } }
    state.categories.forEach { (g, n) -> if (g !in state.pinned) add(ChannelList("cat:$g", LiveView.Category(g), n, null)) }
}

/** Picks what the guide shows: a playlist, and a list of channels in it. */
@Composable
private fun TvChannelChooser(state: LiveTvUiState, onDismiss: () -> Unit) {
    val tokens = MaterialTheme.oboy
    var menuFor by remember { mutableStateOf<String?>(null) }
    menuFor?.let { g -> CategorySheet(g, state, onDismiss = { menuFor = null }) }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.width(420.dp).heightIn(max = 440.dp).background(oboySheetColor(), RoundedCornerShape(20.dp)).padding(18.dp)) {
            TvRowTitle("Show in Live TV")
            if (state.sources.size > 1) {
                OboyLazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { TvPill("All playlists", { LiveTvRepository.selectSource(null) }, selected = state.selectedSource == null) }
                    items(state.sources, key = { it.connectionId }) { s ->
                        TvPill(s.name, { LiveTvRepository.selectSource(s.connectionId) }, selected = state.selectedSource == s.connectionId)
                    }
                }
            }
            LazyColumn(Modifier.fillMaxWidth().padding(top = 12.dp), contentPadding = PaddingValues(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(tvChannelLists(state), key = { it.key }) { entry ->
                    val group = (entry.view as? LiveView.Category)?.group
                    Row(
                        Modifier.fillMaxWidth()
                            .tvCard(10.dp, grow = 1.01f, onLongClick = group?.let { { menuFor = it } }) { LiveTvRepository.open(entry.view); onDismiss() }
                            .background(if (entry.view == state.view) tokens.colors.accent.copy(alpha = 0.24f) else TvPanel)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        entry.icon?.let { Icon(it, null, Modifier.padding(end = 10.dp).size(18.dp), tint = tokens.colors.textSecondary) }
                        Text(entry.view.title, Modifier.weight(1f), color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        entry.count?.let { Text("$it", style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted) }
                    }
                }
            }
        }
    }
}
