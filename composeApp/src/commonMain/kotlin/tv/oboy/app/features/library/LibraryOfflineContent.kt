package tv.oboy.app.features.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import tv.oboy.app.features.downloads.DownloadItem
import tv.oboy.app.features.downloads.DownloadStatus
import tv.oboy.app.features.music.MusicPlayer
import tv.oboy.app.features.home.components.HomeEmptyStateCard
import tv.oboy.app.features.settings.RecordingsSection

/** Lets Library start playback of a downloaded file through the app's normal player launch. */
object LibraryDownloadPlayback {
    private val _requests = MutableSharedFlow<DownloadItem>(extraBufferCapacity = 1)
    val requests: SharedFlow<DownloadItem> = _requests.asSharedFlow()
    fun play(item: DownloadItem) {
        item.musicTrack?.let { return MusicPlayer.play(listOf(it)) }
        _requests.tryEmit(item)
    }
}

internal fun LazyListScope.libraryDownloads(items: List<DownloadItem>, onManage: (() -> Unit)?) {
    val sorted = items.sortedWith(compareBy<DownloadItem> { it.status == DownloadStatus.Completed }.thenByDescending { it.updatedAtEpochMs })
    if (sorted.isEmpty()) {
        item(key = "lib-downloads-empty") {
            HomeEmptyStateCard(
                modifier = Modifier.padding(horizontal = 16.dp),
                title = "No downloads yet",
                message = "Tap Download on a film or episode's source list. Finished downloads play from here without the internet.",
            )
        }
        return
    }
    if (onManage != null) {
        item(key = "lib-downloads-manage") {
            OutlinedButton(onClick = onManage, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Manage downloads") }
        }
    }
    items(sorted, key = { "lib-dl:${it.id}" }) { item ->
        DownloadRow(item)
    }
}

@Composable
private fun DownloadRow(item: DownloadItem) {
    val playable = item.isPlayable
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable(enabled = playable) { LibraryDownloadPlayback.play(item) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(56.dp).height(80.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            val art = item.episodeThumbnail ?: item.poster
            if (art != null) AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSizeCompat())
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val episode = if (item.isEpisode) "S${item.seasonNumber} E${item.episodeNumber}" + (item.episodeTitle?.let { " · $it" } ?: "") else null
            (episode ?: item.musicTrack?.artist)?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            val status = when (item.status) {
                DownloadStatus.Completed -> sizeText(item.totalBytes ?: item.downloadedBytes)
                DownloadStatus.Failed -> "Failed" + (item.errorMessage?.let { ": $it" } ?: "")
                else -> {
                    val total = item.totalBytes
                    if (total != null && total > 0) "${(item.downloadedBytes * 100 / total)}% of ${sizeText(total)}" else "Downloading ${sizeText(item.downloadedBytes)}"
                }
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            val total = item.totalBytes
            if (item.status != DownloadStatus.Completed && item.status != DownloadStatus.Failed && total != null && total > 0) {
                LinearProgressIndicator(progress = { item.downloadedBytes.toFloat() / total }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        if (playable) {
            IconButton(onClick = { LibraryDownloadPlayback.play(item) }) { Icon(Icons.Default.PlayArrow, "Play") }
        }
    }
}

private fun Modifier.matchParentSizeCompat(): Modifier = this.then(Modifier.fillMaxWidth().height(80.dp))

internal fun LazyListScope.libraryRecordings() {
    item(key = "lib-recordings") {
        Column(Modifier.padding(horizontal = 16.dp)) { RecordingsSection() }
    }
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "${(bytes * 10 / (1L shl 30)) / 10.0} GB"
    bytes >= 1L shl 20 -> "${bytes / (1L shl 20)} MB"
    else -> "${bytes / 1024} KB"
}
