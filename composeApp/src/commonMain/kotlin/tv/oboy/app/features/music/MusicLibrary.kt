package tv.oboy.app.features.music

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import tv.oboy.app.core.ui.sortedBySavedOrder
import tv.oboy.app.features.servers.ServerStorage
import kotlin.time.Clock

object MusicPreferences {
    internal const val STORAGE_KEY = "music.settings"
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<MusicSettings> = _settings.asStateFlow()

    private fun load(): MusicSettings = ServerStorage.read(STORAGE_KEY)
        ?.let { runCatching { musicJson.decodeFromString(MusicSettings.serializer(), it) }.getOrNull() } ?: MusicSettings()

    fun reload() { _settings.value = load() }

    fun update(transform: (MusicSettings) -> MusicSettings) {
        _settings.update(transform)
        ServerStorage.write(STORAGE_KEY, musicJson.encodeToString(MusicSettings.serializer(), _settings.value))
    }
}

@Serializable
data class MusicLibraryState(
    val liked: List<MusicTrack> = emptyList(),
    val playlists: List<MusicPlaylist> = emptyList(),
    val recent: List<MusicTrack> = emptyList(),
    // Kept apart because an account joins each list on id and source, which an album and a playlist can share.
    val albums: List<MusicItem> = emptyList(),
    val savedPlaylists: List<MusicItem> = emptyList(),
) {
    fun isLiked(track: MusicTrack): Boolean = liked.any { it.key == track.key }
    fun isSaved(item: MusicItem): Boolean = (albums + savedPlaylists).any { it.key == item.key }
    val isEmpty: Boolean get() = liked.isEmpty() && playlists.isEmpty() && albums.isEmpty() && savedPlaylists.isEmpty()
}

/** Liked songs, saved albums and playlists, the person's own playlists and what was played lately. */
object MusicLibrary {
    internal const val STORAGE_KEY = "music.library"
    private const val MAX_RECENT = 50
    private val _state = MutableStateFlow(load())
    val state: StateFlow<MusicLibraryState> = _state.asStateFlow()

    private fun load(): MusicLibraryState = ServerStorage.read(STORAGE_KEY)
        ?.let { runCatching { musicJson.decodeFromString(MusicLibraryState.serializer(), it) }.getOrNull() } ?: MusicLibraryState()

    fun reload() { _state.value = load() }

    private fun change(transform: (MusicLibraryState) -> MusicLibraryState) {
        _state.update(transform)
        ServerStorage.write(STORAGE_KEY, musicJson.encodeToString(MusicLibraryState.serializer(), _state.value))
    }

    fun toggleLike(track: MusicTrack) = change { s ->
        if (s.isLiked(track)) s.copy(liked = s.liked.filterNot { it.key == track.key })
        else s.copy(liked = listOf(track.forStorage()) + s.liked)
    }

    /** Adds an album or playlist to the library, or takes it out again. */
    fun toggleSaved(item: MusicItem) = change { it.withSavedToggled(item) }

    fun createPlaylist(name: String, first: MusicTrack? = null) = change { s ->
        val id = Clock.System.now().toEpochMilliseconds().toString()
        s.copy(playlists = s.playlists + MusicPlaylist(id, name.trim(), listOfNotNull(first?.forStorage())))
    }

    private fun changePlaylist(id: String, transform: (MusicPlaylist) -> MusicPlaylist) = change { s ->
        s.copy(playlists = s.playlists.map { if (it.id == id) transform(it) else it })
    }

    fun renamePlaylist(id: String, name: String) = changePlaylist(id) { it.copy(name = name.trim()) }
    fun deletePlaylist(id: String) = change { s -> s.copy(playlists = s.playlists.filterNot { it.id == id }) }

    fun addToPlaylist(id: String, track: MusicTrack) = changePlaylist(id) { p ->
        if (p.tracks.any { it.key == track.key }) p else p.copy(tracks = p.tracks + track.forStorage())
    }

    fun removeFromPlaylist(id: String, track: MusicTrack) = changePlaylist(id) { p -> p.copy(tracks = p.tracks.filterNot { it.key == track.key }) }

    fun addRecent(track: MusicTrack) {
        if (!MusicPreferences.settings.value.keepHistory) return
        change { s -> s.copy(recent = (listOf(track.forStorage()) + s.recent.filterNot { it.key == track.key }).take(MAX_RECENT)) }
    }

    fun clearRecent() = change { it.copy(recent = emptyList()) }
}

internal val MusicItem.canBeSaved: Boolean
    get() = kind == MusicItemKind.ALBUM || kind == MusicItemKind.PLAYLIST

internal fun MusicLibraryState.withSavedToggled(item: MusicItem): MusicLibraryState {
    fun List<MusicItem>.toggled() = if (any { it.key == item.key }) filterNot { it.key == item.key } else listOf(item) + this
    return when (item.kind) {
        MusicItemKind.ALBUM -> copy(albums = albums.toggled())
        MusicItemKind.PLAYLIST -> copy(savedPlaylists = savedPlaylists.toggled())
        else -> this
    }
}

/** Something music can be searched on: the catalogue, when [addon] is null, or an addon. */
data class MusicSearchSource(val key: String, val name: String, val addon: MusicAddon? = null, val included: Boolean = true)

/** What can be searched, first choice first. */
internal fun musicSearchSources(addons: List<MusicAddon>, settings: MusicSettings): List<MusicSearchSource> {
    val all = buildList {
        if (settings.showCatalogue) add(MusicSearchSource(CATALOGUE_SOURCE, "Deezer catalogue"))
        addons.forEach { add(MusicSearchSource(it.source, it.name, it)) }
    }
    val byKey = all.associateBy { it.key }
    return sortedBySavedOrder(all.map { it.key }, settings.searchOrder).map { key ->
        byKey.getValue(key).copy(included = key !in settings.searchSkips)
    }
}

internal fun MusicSettings.withSearchSource(key: String, included: Boolean): MusicSettings =
    copy(searchSkips = if (included) searchSkips - key else searchSkips + key)
