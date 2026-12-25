package tv.oboy.app.features.music

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LibraryAddCheck
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedButton
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import tv.oboy.app.core.ui.DialogSurface
import tv.oboy.app.core.ui.OboyBottomSheetActionRow
import tv.oboy.app.core.ui.OboyLazyRow
import tv.oboy.app.core.ui.OboyModalBottomSheet
import tv.oboy.app.core.ui.OboyStatusModal
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.core.ui.oboySafeBottomPadding
import tv.oboy.app.features.downloads.DownloadsRepository

internal fun musicTime(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    val rest = (seconds % 60).toString().padStart(2, '0')
    return if (seconds >= 3600) "${seconds / 3600}:${(seconds % 3600 / 60).toString().padStart(2, '0')}:$rest" else "${seconds / 60}:$rest"
}

@Composable
internal fun MusicArtwork(url: String?, size: Dp?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(10.dp), icon: ImageVector = Icons.Rounded.MusicNote) {
    val tokens = MaterialTheme.oboy
    Box(
        modifier.then(if (size != null) Modifier.size(size) else Modifier).clip(shape).background(tokens.colors.surfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tokens.colors.textMuted, modifier = Modifier.fillMaxSize(0.4f))
        if (url != null) {
            // Without a connection an old picture can't be checked for changes, so the saved one is shown as it is.
            var offline by remember(url) { mutableStateOf(false) }
            val context = LocalPlatformContext.current
            val picture = remember(url, offline) {
                ImageRequest.Builder(context).data(url).apply { if (offline) networkCachePolicy(CachePolicy.DISABLED) }.build()
            }
            // Keyed, because the image view takes both requests for the same one.
            key(offline) { AsyncImage(picture, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(), onError = { offline = true }) }
        }
    }
}

/** One song: tap plays it, and holding it or the dots open its menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MusicTrackRow(
    track: MusicTrack,
    current: Boolean,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    number: Int? = null,
    downloaded: Boolean = false,
) {
    val tokens = MaterialTheme.oboy
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onMenu)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (number != null) {
            Text(
                number.toString(), Modifier.width(24.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = tokens.colors.textMuted,
            )
        }
        MusicArtwork(track.artwork, 48.dp)
        Column(Modifier.weight(1f)) {
            Text(
                track.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                color = if (current) tokens.colors.accent else tokens.colors.textPrimary,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (downloaded) Icon(Icons.Rounded.DownloadDone, "Downloaded", tint = tokens.colors.accent, modifier = Modifier.size(14.dp))
                Text(
                    track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted,
                )
            }
        }
        if (track.durationSec > 0) {
            Text(musicTime(track.durationSec * 1000L), style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted)
        }
        IconButton(onClick = onMenu, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.MoreVert, "More for ${track.title}", tint = tokens.colors.textMuted)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MusicItemCard(item: MusicItem, onClick: () -> Unit, icon: ImageVector? = null) {
    val tokens = MaterialTheme.oboy
    val artist = item.kind == MusicItemKind.ARTIST
    val width = if (artist) 112.dp else 140.dp
    var menu by remember { mutableStateOf(false) }
    // Only what comes from the catalogue or an addon has a menu; the person's own playlists have a page with theirs.
    val hasMenu = item.canBeSaved && item.source != LOCAL_SOURCE
    if (menu) MusicItemSheet(item, onOpen = onClick, onDismiss = { menu = false })
    Column(
        Modifier.width(width).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .combinedClickable(onClick = onClick, onLongClick = if (hasMenu) { { menu = true } } else null),
        horizontalAlignment = if (artist) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        MusicArtwork(
            item.artwork, width, shape = if (artist) CircleShape else RoundedCornerShape(14.dp),
            icon = icon ?: if (artist) Icons.Rounded.Person else Icons.Rounded.MusicNote,
        )
        Text(
            item.title, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = tokens.colors.textPrimary,
        )
        if (item.subtitle.isNotEmpty()) {
            Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted)
        }
    }
}

@Composable
internal fun MusicSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.oboy.colors.textPrimary,
    )
}

/** A titled row: songs in columns of four that move sideways, or cards. */
@Composable
internal fun MusicSectionRow(section: MusicSection, currentKey: String?, onTrackMenu: (MusicTrack) -> Unit) {
    Column {
        MusicSectionTitle(section.title)
        if (section.tracks.isNotEmpty()) {
            OboyLazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(section.tracks.chunked(4)) { column, tracks ->
                    Column(Modifier.width(320.dp)) {
                        tracks.forEachIndexed { row, track ->
                            MusicTrackRow(
                                track, current = track.key == currentKey,
                                onClick = { MusicPlayer.play(section.tracks, column * 4 + row) },
                                onMenu = { onTrackMenu(track) },
                            )
                        }
                    }
                }
            }
        }
        if (section.items.isNotEmpty()) {
            OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(section.items) { item -> MusicItemCard(item, onClick = { MusicHome.open(MusicPage.Item(item)) }) }
            }
        }
    }
}

/** What can be done with a song. [playlistId] is set when it is shown inside one of the person's playlists. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicTrackSheet(track: MusicTrack, playlistId: String? = null, onDismiss: () -> Unit) {
    val library by MusicLibrary.state.collectAsState()
    var picking by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        MusicNameDialog("New playlist", "", "Create", onDismiss) { name ->
            MusicLibrary.createPlaylist(name, track)
            OboyToastController.show("Added to $name")
        }
        return
    }
    fun act(message: String? = null, action: () -> Unit) {
        action()
        message?.let { OboyToastController.show(it) }
        onDismiss()
    }
    OboyModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = oboySafeBottomPadding(12.dp))) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MusicArtwork(track.artwork, 52.dp)
                Column {
                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.oboy.colors.textMuted)
                }
            }
            if (picking) {
                OboyBottomSheetActionRow(icon = Icons.AutoMirrored.Rounded.PlaylistAdd, title = "New playlist", onClick = { naming = true })
                library.playlists.forEach { p ->
                    OboyBottomSheetActionRow(icon = Icons.AutoMirrored.Rounded.QueueMusic, title = p.name, onClick = {
                        act("Added to ${p.name}") { MusicLibrary.addToPlaylist(p.id, track) }
                    })
                }
            } else {
                val liked = library.isLiked(track)
                OboyBottomSheetActionRow(icon = Icons.AutoMirrored.Rounded.PlaylistPlay, title = "Play next", onClick = { act("Plays next") { MusicPlayer.playNext(track) } })
                OboyBottomSheetActionRow(icon = Icons.AutoMirrored.Rounded.QueueMusic, title = "Add to queue", onClick = { act("Added to the queue") { MusicPlayer.addToQueue(track) } })
                OboyBottomSheetActionRow(
                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    title = if (liked) "Remove from Library" else "Add to Library",
                    onClick = { act(if (liked) "Removed from Library" else "Added to Liked songs in Library") { MusicLibrary.toggleLike(track) } },
                )
                OboyBottomSheetActionRow(icon = Icons.AutoMirrored.Rounded.PlaylistAdd, title = "Add to playlist", onClick = { picking = true })
                val download = rememberDownloadProgress(listOf(track))
                OboyBottomSheetActionRow(
                    icon = if (download.allDone) Icons.Rounded.DeleteOutline else if (download.pending > 0) Icons.Rounded.Close else Icons.Rounded.Download,
                    title = if (download.allDone) "Delete download" else if (download.pending > 0) "Stop download" else "Download",
                    onClick = {
                        when {
                            download.allDone -> act("Download deleted") { MusicDownloads.remove(listOf(track)) }
                            download.pending > 0 -> act("Download stopped") { MusicDownloads.stop(listOf(track)) }
                            else -> act("Downloading ${track.title}") { MusicDownloads.download(listOf(track)) }
                        }
                    },
                )
                if (playlistId != null) {
                    OboyBottomSheetActionRow(icon = Icons.Rounded.RemoveCircleOutline, title = "Remove from this playlist", onClick = {
                        act { MusicLibrary.removeFromPlaylist(playlistId, track) }
                    })
                }
                if (track.artistId != null) {
                    OboyBottomSheetActionRow(icon = Icons.Rounded.Person, title = "Go to ${track.artist}", onClick = {
                        act {
                            MusicUi.closePlayer()
                            MusicHome.open(MusicPage.Item(MusicItem(MusicItemKind.ARTIST, track.source, track.artistId, track.artist)))
                            MusicUi.showTab()
                        }
                    })
                }
            }
        }
    }
}

/** What can be done with an album or playlist from the catalogue or an addon. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicItemSheet(item: MusicItem, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val library by MusicLibrary.state.collectAsState()
    val saved = library.isSaved(item)
    OboyModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(bottom = oboySafeBottomPadding(12.dp))) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MusicArtwork(item.artwork, 52.dp)
                Column {
                    Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    if (item.subtitle.isNotEmpty()) {
                        Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.oboy.colors.textMuted)
                    }
                }
            }
            OboyBottomSheetActionRow(
                icon = if (saved) Icons.Rounded.LibraryAddCheck else Icons.Rounded.LibraryAdd,
                title = if (saved) "Remove from Library" else "Add to Library",
                onClick = { toggleSavedWithToast(item, saved); onDismiss() },
            )
            OboyBottomSheetActionRow(icon = Icons.Rounded.Download, title = "Download", onClick = {
                MusicDownloads.download(item)
                OboyToastController.show("Downloading ${item.title}")
                onDismiss()
            })
            OboyBottomSheetActionRow(icon = Icons.AutoMirrored.Rounded.QueueMusic, title = "Open", onClick = { onDismiss(); onOpen() })
        }
    }
}

@Composable
internal fun rememberDownloadProgress(tracks: List<MusicTrack>): MusicDownloadProgress {
    val waiting by MusicDownloads.state.collectAsState()
    val downloads by remember { DownloadsRepository.ensureLoaded(); DownloadsRepository.uiState }.collectAsState()
    return remember(tracks, waiting, downloads) { musicDownloadProgress(tracks, waiting.queue, downloads.items) }
}

@Composable
internal fun rememberDownloadedKeys(): Set<String> {
    val downloads by remember { DownloadsRepository.ensureLoaded(); DownloadsRepository.uiState }.collectAsState()
    return remember(downloads) { downloads.completedItems.mapNotNull { it.musicTrack?.key }.toSet() }
}

/** Downloads the songs of [item], shows how far that is, and deletes them again. */
@Composable
internal fun MusicDownloadButton(item: MusicItem, tracks: List<MusicTrack>) {
    val progress = rememberDownloadProgress(tracks)
    var asking by remember { mutableStateOf(false) }
    val finished = progress.allDone
    OutlinedButton(onClick = {
        when {
            finished || (progress.pending == 0 && progress.total > MANY_SONGS) -> asking = true
            progress.pending > 0 -> MusicDownloads.stop(tracks)
            else -> MusicDownloads.download(tracks, item)
        }
    }) {
        Icon(if (finished) Icons.Rounded.DownloadDone else if (progress.pending > 0) Icons.Rounded.Close else Icons.Rounded.Download, null)
        Text(
            when {
                finished -> "Downloaded"
                progress.pending > 0 -> "Stop, ${progress.done} of ${progress.total} saved"
                progress.done > 0 -> "Download the rest"
                else -> "Download"
            },
            Modifier.padding(start = 6.dp),
        )
    }
    if (asking) {
        OboyStatusModal(
            title = if (finished) "Delete these downloads?" else "Download ${songCount(progress.total - progress.done)}?",
            message = if (finished) "The songs stay in your library and play from your addons again."
                else "This can take a while. A lossless song is often 20 to 40 MB, so check that you have the space and are on Wi-Fi.",
            isVisible = true,
            destructive = finished,
            confirmText = if (finished) "Delete" else "Download",
            dismissText = "Cancel",
            onConfirm = {
                asking = false
                if (finished) MusicDownloads.remove(tracks) else MusicDownloads.download(tracks, item)
            },
            onDismiss = { asking = false },
        )
    }
}

/** From this many songs on, downloading asks first. */
private const val MANY_SONGS = 30

internal fun toggleSavedWithToast(item: MusicItem, saved: Boolean) {
    MusicLibrary.toggleSaved(item)
    OboyToastController.show(if (saved) "Removed from Library" else "Added to Library")
}

@Composable
internal fun MusicNameDialog(title: String, initial: String, action: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    DialogSurface(onDismissRequest = onDismiss, title = title) {
        OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            TextButton(enabled = name.isNotBlank(), onClick = { onDone(name.trim()); onDismiss() }) { Text(action) }
        }
    }
}
