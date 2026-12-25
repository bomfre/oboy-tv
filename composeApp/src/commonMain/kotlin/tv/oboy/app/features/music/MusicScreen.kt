package tv.oboy.app.features.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LibraryAddCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import tv.oboy.app.core.ui.controls.Button
import androidx.compose.material3.CircularProgressIndicator
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import tv.oboy.app.core.tv.TvType
import tv.oboy.app.core.tv.usesTvInterface
import tv.oboy.app.core.ui.LocalScreenActive
import tv.oboy.app.core.ui.OboyInputField
import tv.oboy.app.core.ui.OboyLazyRow
import tv.oboy.app.core.ui.OboyScreen
import tv.oboy.app.core.ui.OboyScreenHeader
import tv.oboy.app.core.ui.OboySurfaceCard
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.downloads.DownloadsRepository

/** The Music tab: search, the person's songs and playlists, addon rows and charts. */
@Composable
fun MusicScreen(
    modifier: Modifier = Modifier,
    scrollToTopRequests: Flow<Unit> = emptyFlow(),
    onAddonsClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
) {
    if (usesTvInterface()) TvType { MusicPages(modifier, scrollToTopRequests, onAddonsClick, onSettingsClick) }
    else MusicPages(modifier, scrollToTopRequests, onAddonsClick, onSettingsClick)
}

@Composable
private fun MusicPages(modifier: Modifier, scrollToTopRequests: Flow<Unit>, onAddonsClick: () -> Unit, onSettingsClick: () -> Unit) {
    val pages by MusicHome.pages.collectAsState()
    val active = LocalScreenActive.current
    val saved = rememberSaveableStateHolder()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var menuTrack by remember { mutableStateOf<MusicTrack?>(null) }

    PlatformBackHandler(enabled = active && pages.isNotEmpty(), onBack = MusicHome::back)
    LaunchedEffect(active) {
        if (active) scrollToTopRequests.collect {
            if (MusicHome.pages.value.isNotEmpty()) MusicHome.closePages() else scope.launch { listState.animateScrollToItem(0) }
        }
    }

    Box(modifier) {
        when (val page = pages.lastOrNull()) {
            // Kept, so that coming back from an album shows the same search.
            null -> saved.SaveableStateProvider("main") {
                if (usesTvInterface()) TvMusicMain(listState, onAddonsClick, onSettingsClick, onTrackMenu = { menuTrack = it })
                else MusicMain(listState, onAddonsClick, onSettingsClick, onTrackMenu = { menuTrack = it })
            }
            else -> saved.SaveableStateProvider("${pages.size}:$page") {
                when (page) {
                    is MusicPage.Item -> MusicItemPage(page.item, onTrackMenu = { menuTrack = it })
                    is MusicPage.Playlist -> MusicPlaylistPage(page.id)
                    MusicPage.Liked -> MusicLikedPage(onTrackMenu = { menuTrack = it })
                    MusicPage.Downloaded -> MusicDownloadedPage(onTrackMenu = { menuTrack = it })
                }
            }
        }
        menuTrack?.let { MusicTrackSheet(it, onDismiss = { menuTrack = null }) }
    }
}

@Composable
private fun MusicMain(
    listState: androidx.compose.foundation.lazy.LazyListState,
    onAddonsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
) {
    val rows by MusicHome.rows.collectAsState()
    val results by MusicHome.results.collectAsState()
    val addons by MusicAddons.addons.collectAsState()
    val settings by MusicPreferences.settings.collectAsState()
    val library by MusicLibrary.state.collectAsState()
    val player by MusicPlayer.state.collectAsState()
    val active = LocalScreenActive.current
    var query by rememberSaveable { mutableStateOf("") }
    var naming by remember { mutableStateOf(false) }

    LaunchedEffect(active, addons, settings.showCatalogue) { if (active) MusicHome.refresh() }
    val sources = remember(addons, settings) { musicSearchSources(addons.filter { it.enabled }, settings) }
    var pickedSource by rememberSaveable { mutableStateOf<String?>(null) }
    val searchIn = pickedSource?.takeIf { picked -> sources.any { it.key == picked } }
    LaunchedEffect(query, sources, searchIn) { MusicHome.search(query.trim(), searchIn) }
    if (naming) MusicNameDialog("New playlist", "", "Create", { naming = false }) { MusicLibrary.createPlaylist(it) }

    OboyScreen(horizontalPadding = 0.dp, listState = listState) {
        stickyHeader(key = "music_header") {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                OboyScreenHeader(title = "Music", modifier = Modifier.padding(horizontal = 16.dp)) {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Rounded.Settings, "Music settings", tint = MaterialTheme.oboy.colors.textPrimary)
                    }
                }
                OboyInputField(
                    value = query, onValueChange = { query = it }, placeholder = "Songs, artists, albums",
                    shape = RoundedCornerShape(24.dp), modifier = Modifier.padding(horizontal = 16.dp),
                    trailingContent = if (query.isEmpty()) null else {
                        { IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear search") } }
                    },
                )
                if (query.isNotEmpty() && sources.size > 1) {
                    OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { FilterChip(searchIn == null, { pickedSource = null }, label = { Text("All") }) }
                        items(sources, key = { it.key }) { source ->
                            FilterChip(searchIn == source.key, { pickedSource = source.key }, label = { Text(source.name) })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (query.isNotBlank()) {
            musicStatus(results, "Nothing found for \"${query.trim()}\".") { MusicHome.search(query.trim(), searchIn) }
            results.sections.forEach { section ->
                item(key = "result:${section.key}") { MusicSectionRow(section, player.track?.key, onTrackMenu) }
            }
            return@OboyScreen
        }
        if (addons.none { it.enabled }) {
            item(key = "music_addon_hint") { AddAddonCard(settings.playPreviews && settings.showCatalogue, onAddonsClick) }
        }
        item(key = "music_library") {
            Column {
                MusicSectionTitle("Your music")
                OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        MusicItemCard(
                            localItem("liked", "Liked songs", library.liked), icon = Icons.Rounded.Favorite,
                            onClick = { MusicHome.open(MusicPage.Liked) },
                        )
                    }
                    library.playlists.forEach { p ->
                        item(key = p.id) {
                            MusicItemCard(
                                localItem(p.id, p.name, p.tracks), icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                onClick = { MusicHome.open(MusicPage.Playlist(p.id)) },
                            )
                        }
                    }
                    items(library.savedPlaylists + library.albums, key = { it.key }) { saved ->
                        MusicItemCard(saved, onClick = { MusicHome.open(MusicPage.Item(saved)) })
                    }
                    item {
                        MusicItemCard(
                            MusicItem(MusicItemKind.PLAYLIST, LOCAL_SOURCE, "new", "New playlist"), icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            onClick = { naming = true },
                        )
                    }
                }
            }
        }
        if (library.recent.isNotEmpty()) {
            item(key = "music_recent") {
                MusicSectionRow(MusicSection("recent", "Recently played", tracks = library.recent), player.track?.key, onTrackMenu)
            }
        }
        musicStatus(rows, null) { MusicHome.refresh(force = true) }
        rows.sections.forEach { section ->
            item(key = section.key) { MusicSectionRow(section, player.track?.key, onTrackMenu) }
        }
    }
}

internal fun songCount(count: Int): String = if (count == 1) "1 song" else "$count songs"

internal fun localItem(id: String, name: String, tracks: List<MusicTrack>) = MusicItem(
    MusicItemKind.PLAYLIST, LOCAL_SOURCE, id, name,
    subtitle = songCount(tracks.size),
    artwork = if (id == "liked") null else tracks.firstNotNullOfOrNull { it.artwork },
)

/** The spinner, the error with a Try again button, or [emptyText] when there is nothing to show. */
private fun LazyListScope.musicStatus(rows: MusicRows, emptyText: String?, onRetry: () -> Unit) {
    if (rows.loading && rows.sections.isEmpty()) {
        item(key = "music_loading") {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp)) }
        }
    } else if (rows.error != null) {
        item(key = "music_error") {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(rows.error, textAlign = TextAlign.Center, color = MaterialTheme.oboy.colors.textMuted)
                OutlinedButton(onClick = onRetry) { Text("Try again") }
            }
        }
    } else if (!rows.loading && rows.sections.isEmpty() && emptyText != null) {
        item(key = "music_empty") {
            Text(emptyText, Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = MaterialTheme.oboy.colors.textMuted)
        }
    }
}

@Composable
private fun AddAddonCard(samples: Boolean, onAddonsClick: () -> Unit) {
    OboySurfaceCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Add a music addon", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Full songs come from music addons, the same way films do." +
                if (samples) " Until you add one, songs play as 30-second samples." else "",
            Modifier.padding(top = 4.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.oboy.colors.textMuted,
        )
        Button(onClick = onAddonsClick) { Text("Open Addons") }
    }
}

@Composable
private fun MusicItemPage(item: MusicItem, onTrackMenu: (MusicTrack) -> Unit) {
    var attemptNumber by remember { mutableStateOf(0) }
    // A downloaded album shows right away, and still opens when there is no connection.
    val kept = remember(item) {
        MusicDownloads.state.value.items.firstOrNull { it.item.key == item.key }?.let { MusicPageContent(it.item, it.tracks) }
    }
    var content by remember(item) { mutableStateOf(kept?.let { Result.success(it) }) }
    LaunchedEffect(item, attemptNumber) {
        if (kept == null) content = null
        val fresh = MusicHome.load(item)
        if (kept == null || fresh.getOrNull()?.tracks?.isNotEmpty() == true) content = fresh
    }
    val loaded = content?.getOrNull()
    MusicTracksPage(
        item = loaded?.item ?: item,
        tracks = loaded?.tracks.orEmpty(),
        sections = loaded?.sections.orEmpty(),
        status = MusicRows(loading = content == null, error = content?.exceptionOrNull()?.message),
        emptyText = "There is nothing here.".takeIf { loaded != null && loaded.sections.isEmpty() },
        numbered = item.kind == MusicItemKind.ALBUM,
        onRetry = { attemptNumber++ },
        onTrackMenu = onTrackMenu,
        saveable = (loaded?.item ?: item).takeIf { it.canBeSaved },
        downloadable = item.canBeSaved,
    )
}

@Composable
private fun MusicDownloadedPage(onTrackMenu: (MusicTrack) -> Unit) {
    val downloads by DownloadsRepository.uiState.collectAsState()
    val tracks = remember(downloads) { downloads.completedItems.mapNotNull { it.musicTrack } }
    val saved by MusicDownloads.state.collectAsState()
    MusicTracksPage(
        localItem("downloaded", "Downloads", tracks), tracks,
        topSection = MusicSection("downloaded-items", "Albums and playlists", items = saved.items.map { it.item }).takeIf { !it.isEmpty },
        emptyText = "Songs you download show up here and play without the internet.", onTrackMenu = onTrackMenu,
        downloadable = true,
    )
}

@Composable
private fun MusicLikedPage(onTrackMenu: (MusicTrack) -> Unit) {
    val library by MusicLibrary.state.collectAsState()
    MusicTracksPage(
        localItem("liked", "Liked songs", library.liked), library.liked,
        emptyText = "Tap the heart on a song and it shows up here.", onTrackMenu = onTrackMenu,
        downloadable = true,
    )
}

@Composable
private fun MusicPlaylistPage(id: String) {
    val library by MusicLibrary.state.collectAsState()
    val playlist = library.playlists.firstOrNull { it.id == id } ?: return
    var menuTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    MusicTracksPage(
        localItem(id, playlist.name, playlist.tracks), playlist.tracks,
        emptyText = "Open a song's menu and choose Add to playlist.",
        onTrackMenu = { menuTrack = it },
        downloadable = true,
        actions = {
            IconButton(onClick = { renaming = true }) { Icon(Icons.Rounded.Edit, "Rename playlist") }
            IconButton(onClick = { deleting = true }) { Icon(Icons.Rounded.Delete, "Delete playlist") }
        },
    )
    menuTrack?.let { MusicTrackSheet(it, playlistId = id, onDismiss = { menuTrack = null }) }
    if (renaming) MusicNameDialog("Rename playlist", playlist.name, "Save", { renaming = false }) { MusicLibrary.renamePlaylist(id, it) }
    if (deleting) {
        tv.oboy.app.core.ui.OboyStatusModal(
            title = "Delete ${playlist.name}?",
            message = "The songs in it stay where they came from.",
            isVisible = true,
            confirmText = "Delete",
            dismissText = "Cancel",
            onConfirm = { deleting = false; MusicHome.back(); MusicLibrary.deletePlaylist(id) },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun MusicTracksPage(
    item: MusicItem,
    tracks: List<MusicTrack>,
    sections: List<MusicSection> = emptyList(),
    /** Shown above the songs. */
    topSection: MusicSection? = null,
    status: MusicRows = MusicRows(),
    emptyText: String?,
    numbered: Boolean = false,
    onRetry: () -> Unit = {},
    onTrackMenu: (MusicTrack) -> Unit,
    /** The album or playlist an Add to Library button is shown for. */
    saveable: MusicItem? = null,
    downloadable: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    val library by MusicLibrary.state.collectAsState()
    val player by MusicPlayer.state.collectAsState()
    val downloaded = rememberDownloadedKeys()
    OboyScreen(horizontalPadding = 0.dp) {
        stickyHeader(key = "page_header") {
            OboyScreenHeader(title = "", onBack = MusicHome::back, modifier = Modifier.padding(horizontal = 8.dp)) { actions() }
        }
        item(key = "page_top") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MusicArtwork(
                    item.artwork, 128.dp,
                    shape = if (item.kind == MusicItemKind.ARTIST) CircleShape else RoundedCornerShape(16.dp),
                    icon = if (item.id == "liked") Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.QueueMusic,
                )
                Column {
                    Text(item.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 3)
                    if (item.subtitle.isNotEmpty()) Text(item.subtitle, color = MaterialTheme.oboy.colors.textMuted)
                }
            }
        }
        if (tracks.isNotEmpty() || saveable != null) {
            item(key = "page_play") {
                FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (tracks.isNotEmpty()) Button(onClick = { MusicPlayer.play(tracks) }) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play")
                    }
                    if (tracks.isNotEmpty()) OutlinedButton(onClick = { MusicPlayer.play(tracks, tracks.indices.random(), shuffle = true) }) {
                        Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Shuffle")
                    }
                    if (saveable != null) {
                        val isSaved = library.isSaved(saveable)
                        OutlinedButton(onClick = { toggleSavedWithToast(saveable, isSaved) }) {
                            Icon(if (isSaved) Icons.Rounded.LibraryAddCheck else Icons.Rounded.LibraryAdd, null)
                            Spacer(Modifier.width(6.dp)); Text(if (isSaved) "In Library" else "Add to Library")
                        }
                    }
                    if (downloadable && tracks.isNotEmpty()) MusicDownloadButton(item, tracks)
                }
            }
        }
        musicStatus(if (tracks.isEmpty()) status else MusicRows(sections = listOf(MusicSection("", ""))), emptyText, onRetry)
        if (topSection != null) {
            item(key = "page_top_section") { MusicSectionRow(topSection, player.track?.key, onTrackMenu) }
            if (tracks.isNotEmpty()) item(key = "page_songs_title") { MusicSectionTitle("Songs") }
        }
        itemsIndexed(tracks) { index, track ->
            MusicTrackRow(
                track, current = track.key == player.track?.key, number = if (numbered) index + 1 else null,
                onClick = { MusicPlayer.play(tracks, index) }, onMenu = { onTrackMenu(track) }, downloaded = track.key in downloaded,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        sections.forEach { section -> item(key = "page:${section.key}") { MusicSectionRow(section, player.track?.key, onTrackMenu) } }
    }
}
