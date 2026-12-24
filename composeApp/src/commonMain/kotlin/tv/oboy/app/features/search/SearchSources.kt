package tv.oboy.app.features.search

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import tv.oboy.app.core.ui.movedInOrder
import tv.oboy.app.core.ui.sortedBySavedOrder
import tv.oboy.app.features.addons.ManagedAddon
import tv.oboy.app.features.iptv.iptvJson
import tv.oboy.app.features.servers.ServerStorage

/**
 * Which film/series addons search uses and in what order, and which addon is asked first for details.
 * Addons are named by their manifest link. Playback order is the installed addon order (Addon priority).
 */
@Serializable
data class SearchSourcePrefs(
    /** Addons left out of "All" in search. */
    val searchOff: Set<String> = emptySet(),
    /** Search order; addons not listed follow in installed order. */
    val searchOrder: List<String> = emptyList(),
    /** Order in which addons are asked for a title's details (metadata). */
    val metaOrder: List<String> = emptyList(),
)

object SearchSources {
    /** ServerStorage key; the value is [SearchSourcePrefs] as JSON. */
    const val STORAGE_KEY = "search.sources"

    private val _prefs = MutableStateFlow(load())
    val prefs: StateFlow<SearchSourcePrefs> = _prefs.asStateFlow()

    /** The addon picked with the chips under the search box; null = All. Kept while the app is open. */
    private val _only = MutableStateFlow<String?>(null)
    val only: StateFlow<String?> = _only.asStateFlow()
    fun pick(manifestUrl: String?) { _only.value = manifestUrl }

    private fun load(): SearchSourcePrefs = ServerStorage.read(STORAGE_KEY)?.let {
        runCatching { iptvJson.decodeFromString(SearchSourcePrefs.serializer(), it) }.getOrNull()
    } ?: SearchSourcePrefs()

    /** Reads the saved choices again (after an account sync or sign-out). */
    fun reload() { _prefs.value = load() }

    private fun save(next: SearchSourcePrefs) {
        _prefs.value = next
        ServerStorage.write(STORAGE_KEY, iptvJson.encodeToString(SearchSourcePrefs.serializer(), next))
    }

    fun setInAll(manifestUrl: String, on: Boolean) = save(
        _prefs.value.let { it.copy(searchOff = if (on) it.searchOff - manifestUrl else it.searchOff + manifestUrl) },
    )

    fun moveSearch(all: List<String>, key: String, delta: Int) =
        save(_prefs.value.copy(searchOrder = movedInOrder(sortedBySavedOrder(all, _prefs.value.searchOrder), key, delta)))

    fun moveMeta(all: List<String>, key: String, delta: Int) =
        save(_prefs.value.copy(metaOrder = movedInOrder(sortedBySavedOrder(all, _prefs.value.metaOrder), key, delta)))

    /** Addons to search, in search order: the picked one only, or every one in "All". */
    fun forSearch(addons: List<ManagedAddon>): List<ManagedAddon> {
        val p = _prefs.value
        val picked = _only.value
        val chosen = if (picked != null && addons.any { it.manifestUrl == picked }) {
            addons.filter { it.manifestUrl == picked }
        } else {
            addons.filter { it.manifestUrl !in p.searchOff }
        }
        return sortedByKeys(chosen, p.searchOrder)
    }

    /** Addons in details order. */
    fun forMeta(addons: List<ManagedAddon>): List<ManagedAddon> = sortedByKeys(addons, _prefs.value.metaOrder)

    internal fun ordered(addons: List<ManagedAddon>, order: List<String>): List<ManagedAddon> = sortedByKeys(addons, order)

    private fun sortedByKeys(addons: List<ManagedAddon>, order: List<String>): List<ManagedAddon> {
        if (order.isEmpty()) return addons
        val byUrl = addons.associateBy { it.manifestUrl }
        return sortedBySavedOrder(addons.map { it.manifestUrl }, order).mapNotNull { byUrl[it] }
    }
}
