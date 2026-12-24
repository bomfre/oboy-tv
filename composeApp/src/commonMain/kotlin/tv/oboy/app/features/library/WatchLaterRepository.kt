package tv.oboy.app.features.library

import tv.oboy.app.features.iptv.iptvJson
import tv.oboy.app.features.profiles.ProfileRepository
import tv.oboy.app.features.servers.ServerStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer

/**
 * "Watch later" is its own list, kept apart from My list (the library), so a title can be in
 * either, both or neither. Works for every source: addons, TMDB, servers and IPTV.
 */
object WatchLaterRepository {
    private val _items = MutableStateFlow<List<LibraryItem>>(emptyList())
    val items: StateFlow<List<LibraryItem>> = _items.asStateFlow()
    private var loadedProfile: Int? = null

    internal fun key(profile: Int) = "watchlater.p$profile"
    private val serializer = ListSerializer(LibraryItem.serializer())

    fun ensureLoaded() {
        val profile = ProfileRepository.activeProfileId
        if (loadedProfile == profile) return
        loadedProfile = profile
        _items.value = ServerStorage.read(key(profile))
            ?.let { runCatching { iptvJson.decodeFromString(serializer, it) }.getOrNull() }
            .orEmpty()
    }

    /** Reads the saved list again, after it came from your account. */
    fun reload() { loadedProfile = null; ensureLoaded() }

    fun contains(id: String): Boolean {
        ensureLoaded()
        return _items.value.any { it.id == id }
    }

    /** Adds or removes the title; returns true when it is now in Watch later. */
    fun toggle(item: LibraryItem): Boolean {
        ensureLoaded()
        val current = _items.value
        val now = if (current.any { it.id == item.id }) {
            current.filterNot { it.id == item.id }
        } else {
            listOf(item.copy(savedAtEpochMs = LibraryClock.nowEpochMs())) + current
        }
        _items.value = now
        ServerStorage.write(key(loadedProfile ?: ProfileRepository.activeProfileId), iptvJson.encodeToString(serializer, now))
        return now.any { it.id == item.id }
    }

    fun remove(id: String) {
        if (contains(id)) _items.value.firstOrNull { it.id == id }?.let(::toggle)
    }
}

/** The title on the details page now showing (a stack, so going back restores the previous one). */
internal object DetailsTitleStack {
    private val stack = ArrayDeque<LibraryItem>()
    val current = MutableStateFlow<LibraryItem?>(null)
    fun push(item: LibraryItem) { stack.addLast(item); current.value = item }
    fun pop(item: LibraryItem) { stack.remove(item); current.value = stack.lastOrNull() }
}
