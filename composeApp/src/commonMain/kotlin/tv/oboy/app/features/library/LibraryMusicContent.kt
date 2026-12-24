package tv.oboy.app.features.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.OboyLazyRow
import tv.oboy.app.features.home.components.HomeEmptyStateCard
import tv.oboy.app.features.music.LOCAL_SOURCE
import tv.oboy.app.features.music.MusicHome
import tv.oboy.app.features.music.MusicItem
import tv.oboy.app.features.music.MusicItemCard
import tv.oboy.app.features.music.MusicItemKind
import tv.oboy.app.features.music.MusicLibraryState
import tv.oboy.app.features.music.MusicPage
import tv.oboy.app.features.music.MusicPlayer
import tv.oboy.app.features.music.MusicSectionTitle
import tv.oboy.app.features.music.MusicTrack
import tv.oboy.app.features.music.MusicTrackRow
import tv.oboy.app.features.music.MusicUi
import tv.oboy.app.features.music.localItem

/** Library's Music part: playlists, albums and songs the person kept. */
internal fun LazyListScope.libraryMusic(
    library: MusicLibraryState,
    downloaded: List<MusicTrack>,
    downloadedItems: List<MusicItem>,
    playingKey: String?,
    onTrackMenu: (MusicTrack) -> Unit,
    onNewPlaylist: () -> Unit,
) {
    if (library.isEmpty && downloaded.isEmpty()) {
        item(key = "music-empty") {
            HomeEmptyStateCard(
                title = "No music saved yet",
                message = "Open an album or playlist and tap Add to Library, or tap the heart on a song.",
                modifier = Modifier.padding(horizontal = 16.dp),
                actionLabel = "Open Music",
                onActionClick = MusicUi::showTab,
            )
        }
    }
    item(key = "music-playlists") {
        Column {
            MusicSectionTitle("Playlists")
            OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(library.playlists, key = { it.id }) { p ->
                    MusicItemCard(
                        localItem(p.id, p.name, p.tracks), icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        onClick = { MusicHome.openFromLibrary(MusicPage.Playlist(p.id)) },
                    )
                }
                items(library.savedPlaylists, key = { it.key }) { saved ->
                    MusicItemCard(saved, onClick = { MusicHome.openFromLibrary(MusicPage.Item(saved)) })
                }
                item {
                    MusicItemCard(
                        MusicItem(MusicItemKind.PLAYLIST, LOCAL_SOURCE, "new", "New playlist"),
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd, onClick = onNewPlaylist,
                    )
                }
            }
        }
    }
    if (downloaded.isNotEmpty()) {
        item(key = "music-downloaded") {
            Column {
                MusicSectionTitle("Downloaded")
                OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        MusicItemCard(
                            localItem("downloaded", "Downloaded songs", downloaded), icon = Icons.Rounded.DownloadDone,
                            onClick = { MusicHome.openFromLibrary(MusicPage.Downloaded) },
                        )
                    }
                    items(downloadedItems, key = { it.key }) { item ->
                        MusicItemCard(item, onClick = { MusicHome.openFromLibrary(MusicPage.Item(item)) })
                    }
                }
            }
        }
    }
    if (library.albums.isNotEmpty()) {
        item(key = "music-albums") {
            Column {
                MusicSectionTitle("Albums")
                OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(library.albums, key = { it.key }) { album ->
                        MusicItemCard(album, onClick = { MusicHome.openFromLibrary(MusicPage.Item(album)) })
                    }
                }
            }
        }
    }
    if (library.liked.isNotEmpty()) {
        item(key = "music-songs") { MusicSectionTitle("Liked songs") }
        itemsIndexed(library.liked, key = { _, track -> "music-song:${track.key}" }) { index, track ->
            MusicTrackRow(
                track, current = track.key == playingKey,
                onClick = { MusicPlayer.play(library.liked, index) }, onMenu = { onTrackMenu(track) },
                downloaded = downloaded.any { it.key == track.key },
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
