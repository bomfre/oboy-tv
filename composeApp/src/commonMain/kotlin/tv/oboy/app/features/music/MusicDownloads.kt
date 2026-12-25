package tv.oboy.app.features.music

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.features.downloads.DownloadItem
import tv.oboy.app.features.downloads.DownloadStatus
import tv.oboy.app.features.downloads.DownloadsRepository
import tv.oboy.app.features.servers.ServerStorage

/** An album or playlist that was downloaded, with its songs, so that its page opens without a connection. */
@Serializable
data class MusicDownloadedItem(val item: MusicItem, val tracks: List<MusicTrack>)

@Serializable
data class MusicDownloadsState(
    /** Songs that still have to be looked up, in the order they are saved. */
    val queue: List<MusicTrack> = emptyList(),
    val items: List<MusicDownloadedItem> = emptyList(),
)

/**
 * Saves songs for listening offline. The files are fetched by the app's own downloads, the same as films;
 * this finds a link for each song shortly before its turn, because links expire and addons limit how often
 * they can be asked.
 */
object MusicDownloads {
    private const val STORAGE_KEY = "music.downloads"
    /** The second download is there so that the next song is already lined up when the app is in the background. */
    private const val AT_ONCE = 2
    private const val LOOKUP_GAP_MS = 5_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<MusicDownloadsState> = _state.asStateFlow()

    private var worker: Job? = null
    private var watcher: Job? = null
    /** How many links of each addon couldn't be downloaded, for each song. */
    private val failedLinks = mutableMapOf<String, Map<String, Int>>()
    /** Downloads started since the app opened; only these are tried again without being asked to. */
    private val started = mutableSetOf<String>()
    private val refreshedAddons = mutableSetOf<String>()

    private fun load(): MusicDownloadsState = ServerStorage.read(STORAGE_KEY)
        ?.let { runCatching { musicJson.decodeFromString(MusicDownloadsState.serializer(), it) }.getOrNull() } ?: MusicDownloadsState()

    private fun change(transform: (MusicDownloadsState) -> MusicDownloadsState) {
        _state.update(transform)
        ServerStorage.write(STORAGE_KEY, musicJson.encodeToString(MusicDownloadsState.serializer(), _state.value))
    }

    private fun songs(): List<DownloadItem> {
        DownloadsRepository.ensureLoaded()
        return DownloadsRepository.uiState.value.items.filter { it.musicTrack != null }
    }

    /** Goes on with songs that were still waiting when the app closed. */
    fun resume() {
        if (_state.value.queue.isNotEmpty()) work()
    }

    /** Saves [tracks] that aren't saved yet. [item] is the album or playlist they are the songs of. */
    fun download(tracks: List<MusicTrack>, item: MusicItem? = null) {
        val saved = songs().associateBy { it.musicTrack?.key }
        val wanted = tracks.distinctBy { it.key }.filter { track ->
            when (saved[track.key]?.status) {
                DownloadStatus.Downloading -> false
                DownloadStatus.Completed -> localStream(track) == null
                DownloadStatus.Paused -> { DownloadsRepository.resumeDownload(saved.getValue(track.key).id); false }
                DownloadStatus.Failed, null -> true
            }
        }
        wanted.forEach { failedLinks.remove(it.key) }
        change { it.withQueued(wanted).withItem(item, tracks) }
        work()
    }

    /** Saves an album or playlist whose songs aren't loaded yet. */
    fun download(item: MusicItem) {
        scope.launch {
            val content = MusicHome.load(item)
            val tracks = content.getOrNull()?.tracks.orEmpty()
            if (tracks.isEmpty()) {
                OboyToastController.show(content.exceptionOrNull()?.message ?: "There is nothing to download here.")
            } else {
                download(tracks, content.getOrNull()?.item ?: item)
            }
        }
    }

    /** Stops the ones of [tracks] that aren't finished. */
    fun stop(tracks: List<MusicTrack>) = drop(tracks) { it.status != DownloadStatus.Completed }

    /** Deletes the files of [tracks]. */
    fun remove(tracks: List<MusicTrack>) = drop(tracks) { true }

    private fun drop(tracks: List<MusicTrack>, which: (DownloadItem) -> Boolean) {
        val keys = tracks.map { it.key }.toSet()
        change { s -> s.copy(queue = s.queue.filterNot { it.key in keys }) }
        songs().filter { it.musicTrack?.key in keys && which(it) }.forEach { DownloadsRepository.cancelDownload(it.id) }
        val left = songs().mapNotNull { it.musicTrack?.key }.toSet()
        change { s -> s.copy(items = s.items.filter { saved -> saved.tracks.any { it.key in left } }) }
    }

    /** Whether the song with this key is, or is being, saved on this device. */
    internal fun isSaved(trackKey: String): Boolean = songs().any { it.musicTrack?.key == trackKey }

    /** The saved file of [track], also when the same recording was saved from another source. */
    internal fun localStream(track: MusicTrack): MusicStream? {
        val saved = songs().filter { it.status == DownloadStatus.Completed }.let { done ->
            done.firstOrNull { it.musicTrack?.key == track.key }
                ?: track.isrc?.let { isrc -> done.firstOrNull { it.musicTrack?.isrc.equals(isrc, ignoreCase = true) } }
        } ?: return null
        val uri = DownloadsRepository.playableLocalFileUri(saved) ?: return null
        return MusicStream(url = uri, sourceName = "Downloaded", quality = saved.streamTitle, addonId = DOWNLOAD_SOURCE)
    }

    private fun work() {
        watch()
        if (worker?.isActive == true) return
        worker = scope.launch {
            while (true) {
                DownloadsRepository.uiState.first { ui -> ui.items.count { it.musicTrack != null && it.status == DownloadStatus.Downloading } < AT_ONCE }
                val track = _state.value.queue.firstOrNull() ?: break
                save(track)
                if (_state.value.queue.isEmpty()) break
                delay(LOOKUP_GAP_MS)
            }
        }
    }

    private suspend fun save(track: MusicTrack) {
        // Addons added before the app could download never told whether they allow it.
        MusicAddons.enabled().filter { refreshedAddons.add(it.url) }.forEach { MusicAddons.refresh(it.url) }
        val lookup = attempt { MusicAddons.lookUp(track, failedLinks[track.key].orEmpty(), toKeep = true) }
            .getOrElse { MusicLookup(null, mapOf("Oboy TV" to "The song couldn't be looked up.")) }
        // It may have been stopped in the meantime.
        if (_state.value.queue.none { it.key == track.key }) return
        change { s -> s.copy(queue = s.queue.filterNot { it.key == track.key }) }
        val stream = lookup.stream
        if (stream == null) {
            val why = if (MusicAddons.enabled().isEmpty()) "Add a music addon to download songs."
                else lookup.problems.map { (addon, problem) -> "$addon: $problem" }.joinToString("\n")
            DownloadsRepository.addFailedMusic(track, why)
            return
        }
        val id = DownloadsRepository.enqueueMusic(track, stream)
        if (id != null) {
            started += id
            // Fetched beside the song, so that its lyrics are there without a connection too.
            scope.launch { MusicLyrics.keep(track) }
        } else DownloadsRepository.addFailedMusic(track, "${stream.sourceName}: It can only stream this song.")
    }

    /** Tries a song whose link broke again: in a lower quality first, then from the next addon. */
    private fun watch() {
        if (watcher?.isActive == true) return
        watcher = scope.launch {
            DownloadsRepository.uiState.collect { ui ->
                ui.items.filter { it.status == DownloadStatus.Failed && it.id in started }.forEach { item ->
                    started -= item.id
                    val track = item.musicTrack ?: return@forEach
                    val source = item.providerAddonId ?: return@forEach
                    val links = failedLinks[track.key].orEmpty()
                    failedLinks[track.key] = links + (source to (links[source] ?: 0) + 1)
                    change { it.withQueued(listOf(track)) }
                    work()
                }
            }
        }
    }
}

internal fun MusicDownloadsState.withQueued(tracks: List<MusicTrack>): MusicDownloadsState =
    copy(queue = (queue + tracks.map { it.forStorage() }).distinctBy { it.key })

/** Remembers the songs of [item]. The person's own playlists already keep theirs. */
internal fun MusicDownloadsState.withItem(item: MusicItem?, tracks: List<MusicTrack>): MusicDownloadsState {
    if (item == null || item.source == LOCAL_SOURCE) return this
    return copy(items = listOf(MusicDownloadedItem(item, tracks.map { it.forStorage() })) + items.filterNot { it.item.key == item.key })
}

/** How far the download of some songs is. */
internal data class MusicDownloadProgress(val total: Int, val done: Int, val pending: Int) {
    val allDone: Boolean get() = total > 0 && done == total
}

internal fun musicDownloadProgress(tracks: List<MusicTrack>, queue: List<MusicTrack>, downloads: List<DownloadItem>): MusicDownloadProgress {
    val keys = tracks.map { it.key }.toSet()
    val byStatus = downloads.filter { it.musicTrack?.key in keys }.groupBy({ it.status }, { it.musicTrack?.key })
    val waiting = queue.map { it.key }.filter { it in keys } + byStatus[DownloadStatus.Downloading].orEmpty()
    return MusicDownloadProgress(keys.size, byStatus[DownloadStatus.Completed].orEmpty().distinct().size, waiting.distinct().size)
}

private val audioExtensions = setOf("flac", "mp3", "m4a", "aac", "ogg", "opus", "wav", "aiff", "alac")

/** The file a song is saved as. Only characters no file system takes are replaced, so titles in any script stay readable. */
internal fun musicFileName(track: MusicTrack, stream: MusicStream, id: String): String {
    val name = listOf(track.artist, track.title).filter { it.isNotBlank() }.joinToString(" - ")
        .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim(' ', '.').take(60).ifBlank { "Song" }
    val fromUrl = stream.url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase()
    val quality = stream.quality.lowercase()
    val extension = when {
        fromUrl in audioExtensions -> fromUrl
        "alac" in quality -> "m4a"
        else -> audioExtensions.firstOrNull { it in quality } ?: if (stream.lossless == true) "flac" else "mp3"
    }
    return "${name}_$id.$extension"
}
