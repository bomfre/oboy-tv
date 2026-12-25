package tv.oboy.app.features.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tv.oboy.app.core.tv.TvClockText
import tv.oboy.app.core.tv.RemoteHighlight
import tv.oboy.app.core.tv.TvEdge
import tv.oboy.app.core.tv.tvRowEnds
import tv.oboy.app.core.tv.TvKeyHint
import tv.oboy.app.core.tv.TvPanel
import tv.oboy.app.core.tv.TvPill
import tv.oboy.app.core.tv.TvRowTitle
import tv.oboy.app.core.tv.tvCard
import tv.oboy.app.core.tv.tvOnAccent
import tv.oboy.app.core.ui.LocalScreenActive
import tv.oboy.app.core.ui.OboyLazyRow
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.core.ui.controls.OutlinedTextField
import tv.oboy.app.core.ui.oboy

private enum class TvMusicTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    EXPLORE("Explore", Icons.Rounded.Explore),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    SEARCH("Search", Icons.Rounded.Search),
}

/** Music in the TV interface: something to start with at the top, then rows of big covers. */
@Composable
internal fun TvMusicMain(
    listState: LazyListState,
    onAddonsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
) {
    val tokens = MaterialTheme.oboy
    val rows by MusicHome.rows.collectAsState()
    val results by MusicHome.results.collectAsState()
    val addons by MusicAddons.addons.collectAsState()
    val settings by MusicPreferences.settings.collectAsState()
    val library by MusicLibrary.state.collectAsState()
    val player by MusicPlayer.state.collectAsState()
    val active = LocalScreenActive.current
    var tab by rememberSaveable { mutableStateOf(TvMusicTab.HOME) }
    var query by rememberSaveable { mutableStateOf("") }
    var naming by remember { mutableStateOf(false) }

    LaunchedEffect(active, addons, settings.showCatalogue) { if (active) MusicHome.refresh() }
    val sources = remember(addons, settings) { musicSearchSources(addons.filter { it.enabled }, settings) }
    var pickedSource by rememberSaveable { mutableStateOf<String?>(null) }
    val searchIn = pickedSource?.takeIf { picked -> sources.any { it.key == picked } }
    LaunchedEffect(query, sources, searchIn) { MusicHome.search(query.trim(), searchIn) }
    if (naming) MusicNameDialog("New playlist", "", "Create", { naming = false }) { MusicLibrary.createPlaylist(it) }
    PlatformBackHandler(enabled = active && tab != TvMusicTab.HOME) { tab = TvMusicTab.HOME }

    // The big panel arrives with the charts, above what is already there: the page starts with it in sight.
    val featured = featured(rows, library)
    var onPills by remember { mutableStateOf(false) }
    LaunchedEffect(featured != null, tab) { if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0) }
    LaunchedEffect(onPills) { if (onPills) listState.animateScrollToItem(0) }

    val genres = rows.sections.filter { s -> s.items.isNotEmpty() && s.items.all { it.kind == MusicItemKind.GENRE } }
    Column(Modifier.fillMaxSize().padding(start = 12.dp, top = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().onFocusChanged { onPills = it.hasFocus && RemoteHighlight.visible }.padding(start = 6.dp, end = TvEdge),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TvMusicTab.entries.forEach { t -> TvPill(t.label, { tab = t }, icon = t.icon, selected = tab == t) }
            Spacer(Modifier.weight(1f))
            player.track?.let { TvPill(it.title, MusicUi::openPlayer, Modifier.width(190.dp), icon = Icons.Rounded.GraphicEq, named = true) }
            TvPill("Music addons", onAddonsClick, icon = Icons.Rounded.Extension)
            TvPill("Music settings", onSettingsClick, icon = Icons.Rounded.Settings)
            TvClockText()
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), listState, contentPadding = PaddingValues(bottom = 90.dp)) {
            when (tab) {
                TvMusicTab.HOME -> {
                    if (featured != null) item(key = "featured") { Featured(featured, onTrackMenu) }
                    if (addons.none { it.enabled }) item(key = "addon") { AddonNote(settings.playPreviews && settings.showCatalogue, onAddonsClick) }
                    if (library.recent.isNotEmpty()) section(MusicSection("recent", "Recently played", tracks = library.recent), "Your music", player.track?.key, onTrackMenu)
                    status(rows, null) { MusicHome.refresh(force = true) }
                    rows.sections.filter { it !in genres }.forEach { section(it, null, player.track?.key, onTrackMenu) }
                }
                TvMusicTab.EXPLORE -> {
                    status(rows, "Nothing to explore yet. Add a music addon, or turn on charts in Music settings.") { MusicHome.refresh(force = true) }
                    genres.forEach { section(it, "Pick a mood", player.track?.key, onTrackMenu) }
                    rows.sections.filter { it !in genres && it.items.isNotEmpty() }.forEach { section(it, null, player.track?.key, onTrackMenu) }
                }
                TvMusicTab.LIBRARY -> library(library, player.track?.key, onTrackMenu) { naming = true }
                TvMusicTab.SEARCH -> {
                    item(key = "field") {
                        Column(Modifier.padding(start = 6.dp, end = TvEdge, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                query, { query = it }, Modifier.width(440.dp), singleLine = true, placeholder = { Text("Songs, artists, albums") },
                                shape = RoundedCornerShape(16.dp),
                            )
                            if (sources.size > 1) OboyLazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item { TvPill("All", { pickedSource = null }, selected = searchIn == null) }
                                items(sources, key = { it.key }) { TvPill(it.name, { pickedSource = it.key }, selected = searchIn == it.key) }
                            }
                        }
                    }
                    if (query.isNotBlank()) {
                        status(results, "Nothing found for \"${query.trim()}\".") { MusicHome.search(query.trim(), searchIn) }
                        results.sections.forEach { section(it, null, player.track?.key, onTrackMenu) }
                    } else if (library.recent.isNotEmpty()) {
                        section(MusicSection("recent", "Recently played", tracks = library.recent), null, player.track?.key, onTrackMenu)
                    }
                }
            }
        }
        TvKeyHint("OK: play or open · Hold OK: more options", Modifier.padding(start = 6.dp, top = 5.dp, bottom = 5.dp))
    }
}

/** What the big panel offers: the first album or playlist of the charts, or the song played last. */
private class MusicFeature(val item: MusicItem?, val tracks: List<MusicTrack>, val title: String, val by: String, val artwork: String?, val from: String)

private fun featured(rows: MusicRows, library: MusicLibraryState): MusicFeature? {
    rows.sections.forEach { s ->
        s.items.firstOrNull { it.kind == MusicItemKind.ALBUM || it.kind == MusicItemKind.PLAYLIST }
            ?.let { return MusicFeature(it, emptyList(), it.title, it.subtitle, it.artwork, s.title) }
    }
    val songs = rows.sections.firstOrNull { it.tracks.isNotEmpty() }
    if (songs != null) return songs.tracks.first().let { MusicFeature(null, songs.tracks, it.title, it.artist, it.artwork, songs.title) }
    return library.recent.firstOrNull()?.let { MusicFeature(null, library.recent, it.title, it.artist, it.artwork, "Recently played") }
}

@Composable
private fun Featured(feature: MusicFeature, onTrackMenu: (MusicTrack) -> Unit) {
    val tokens = MaterialTheme.oboy
    val scope = rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = TvEdge, bottom = 8.dp).height(186.dp)
            .background(Brush.linearGradient(listOf(tokens.colors.accent.copy(alpha = 0.22f), TvPanel, Color.White.copy(alpha = 0.03f))), RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(236.dp).height(150.dp)) {
            Record(tokens.colors.accent, Modifier.offset(x = 78.dp).padding(4.dp).size(142.dp))
            MusicArtwork(feature.artwork, 150.dp, shape = RoundedCornerShape(12.dp))
        }
        Column(Modifier.weight(1f).padding(start = 22.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                "FEATURED · ${feature.from}", Modifier.background(TvPanel, RoundedCornerShape(6.dp)).padding(horizontal = 9.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelMedium, color = tokens.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(feature.title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (feature.by.isNotBlank()) Text(feature.by, style = MaterialTheme.typography.bodyMedium, color = tokens.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvPill(if (starting) "Starting…" else "Play", {
                    val item = feature.item
                    if (item == null) MusicPlayer.play(feature.tracks)
                    else if (!starting) scope.launch {
                        starting = true
                        MusicHome.load(item).fold(
                            { page -> if (page.tracks.isEmpty()) MusicHome.open(MusicPage.Item(item)) else MusicPlayer.play(page.tracks) },
                            { OboyToastController.show(it.message ?: "This couldn't be played.") },
                        )
                        starting = false
                    }
                }, icon = Icons.Rounded.PlayArrow, selected = true)
                if (feature.item != null) TvPill("Open", { MusicHome.open(MusicPage.Item(feature.item)) }, icon = Icons.AutoMirrored.Rounded.QueueMusic, named = true)
                else TvPill("More options", { onTrackMenu(feature.tracks.first()) }, icon = Icons.AutoMirrored.Rounded.QueueMusic, named = true)
            }
        }
    }
}

/** The record that peeks out from behind the cover. */
@Composable
private fun Record(label: Color, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Color(0xFF0C0C0F), r, c)
        for (i in 1..6) drawCircle(Color.White.copy(alpha = 0.06f), r * (0.96f - i * 0.085f), c, style = Stroke(1f))
        drawCircle(label.copy(alpha = 0.85f), r * 0.30f, c)
        drawCircle(Color(0xFF0C0C0F), r * 0.05f, c)
    }
}

private fun LazyListScope.section(section: MusicSection, from: String?, current: String?, onTrackMenu: (MusicTrack) -> Unit) {
    if (section.isEmpty) return
    item(key = "s:" + section.key) {
        MusicRow(section.title, from) {
            itemsIndexed(section.tracks, key = { i, t -> "$i|${t.key}" }) { i, t ->
                Cover(t.title, t.artist, t.artwork, Icons.Rounded.MusicNote, playing = t.key == current, onHold = { onTrackMenu(t) }) { MusicPlayer.play(section.tracks, i) }
            }
            itemsIndexed(section.items, key = { i, it -> "$i|${it.key}" }) { _, item -> ItemCover(item) }
        }
    }
}

private fun LazyListScope.library(library: MusicLibraryState, current: String?, onTrackMenu: (MusicTrack) -> Unit, onNew: () -> Unit) {
    item(key = "own") {
        MusicRow("Your playlists", null) {
            item { Cover("Liked songs", songCount(library.liked.size), null, Icons.Rounded.Favorite) { MusicHome.open(MusicPage.Liked) } }
            item { Cover("Downloads", "Plays without internet", null, Icons.Rounded.Download) { MusicHome.open(MusicPage.Downloaded) } }
            items(library.playlists, key = { it.id }) { p ->
                val item = localItem(p.id, p.name, p.tracks)
                Cover(p.name, item.subtitle, item.artwork, Icons.AutoMirrored.Rounded.QueueMusic) { MusicHome.open(MusicPage.Playlist(p.id)) }
            }
            item { Cover("New playlist", "", null, Icons.AutoMirrored.Rounded.PlaylistAdd, onClick = onNew) }
        }
    }
    section(MusicSection("albums", "Albums", items = library.albums), null, current, onTrackMenu)
    section(MusicSection("saved", "Saved playlists", items = library.savedPlaylists), null, current, onTrackMenu)
    section(MusicSection("liked", "Liked songs", tracks = library.liked), null, current, onTrackMenu)
}

private fun LazyListScope.status(rows: MusicRows, emptyText: String?, onRetry: () -> Unit) {
    if (rows.sections.isNotEmpty()) return
    if (!rows.loading && rows.error == null && emptyText == null) return
    item(key = "status") {
        Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (rows.loading) CircularProgressIndicator(Modifier.size(30.dp))
            else {
                Text(rows.error ?: emptyText.orEmpty(), Modifier.width(420.dp), textAlign = TextAlign.Center, color = MaterialTheme.oboy.colors.textSecondary)
                if (rows.error != null) TvPill("Try again", onRetry)
            }
        }
    }
}

@Composable
private fun MusicRow(title: String, from: String?, content: LazyListScope.() -> Unit) {
    Column(Modifier.padding(top = 6.dp)) {
        if (from != null) Text(from, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.oboy.colors.textMuted, maxLines = 1)
        TvRowTitle(title, Modifier.padding(start = 6.dp))
        OboyLazyRow(Modifier.tvRowEnds(), contentPadding = PaddingValues(start = 6.dp, end = 40.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
private fun ItemCover(item: MusicItem) {
    var menu by remember { mutableStateOf(false) }
    val open = { MusicHome.open(MusicPage.Item(item)) }
    if (menu) MusicItemSheet(item, onOpen = open, onDismiss = { menu = false })
    Cover(
        item.title, item.subtitle, item.artwork, if (item.kind == MusicItemKind.ARTIST) Icons.Rounded.Person else Icons.Rounded.MusicNote,
        round = item.kind == MusicItemKind.ARTIST, onHold = if (item.canBeSaved && item.source != LOCAL_SOURCE) ({ menu = true }) else null, onClick = open,
    )
}

/** A square cover with its name under it; round for an artist. */
@Composable
private fun Cover(
    title: String,
    line: String,
    artwork: String?,
    icon: ImageVector,
    round: Boolean = false,
    playing: Boolean = false,
    onHold: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.oboy
    Column(Modifier.width(COVER), horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
        Box(Modifier.size(COVER).tvCard(if (round) COVER / 2 else 14.dp, grow = 1.06f, onLongClick = onHold, onClick = onClick)) {
            MusicArtwork(artwork, COVER, shape = if (round) CircleShape else RoundedCornerShape(14.dp), icon = icon)
            if (playing) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(28.dp).background(tokens.colors.accent, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.GraphicEq, "Playing", Modifier.size(16.dp), tint = tvOnAccent())
            }
        }
        Text(
            title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (playing) tokens.colors.accent else tokens.colors.textPrimary,
        )
        if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.labelSmall, color = tokens.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddonNote(samples: Boolean, onAddonsClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = TvEdge, top = 4.dp, bottom = 6.dp).background(TvPanel, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Full songs come from music addons." + if (samples) " Until you add one, songs play as 30-second samples." else "",
            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.oboy.colors.textSecondary,
        )
        TvPill("Add a music addon", onAddonsClick, icon = Icons.Rounded.Extension, named = true)
    }
}

private val COVER = 138.dp
