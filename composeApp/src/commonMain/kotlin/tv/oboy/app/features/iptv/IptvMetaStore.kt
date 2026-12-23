package tv.oboy.app.features.iptv

import tv.oboy.app.features.servers.ServerMediaKind
import tv.oboy.app.features.servers.ServerStorage
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable

/**
 * Remembers what a portal or playlist said about a title, so a title saved to My list or Watch later can still show
 * its name and artwork after the app restarts (portals have no "get one title" call). Titles seen while browsing
 * are kept in memory; titles opened are also saved to disk, the newest [MAX_SAVED] per source.
 */
internal object IptvMetaStore {
    private const val MAX_MEMORY = 20_000
    private const val MAX_SAVED = 600
    private val lock = SynchronizedObject()
    private val memory = LinkedHashMap<String, IptvTitle>()
    private val loaded = mutableSetOf<String>()

    @Serializable
    private data class Saved(
        val id: String, val kind: String, val name: String, val poster: String? = null, val backdrop: String? = null,
        val plot: String? = null, val year: Int? = null, val rating: Double? = null, val genres: List<String> = emptyList(),
    )

    private fun key(connectionId: String, itemId: String) = "$connectionId|$itemId"

    fun remember(connectionId: String, title: IptvTitle) = synchronized(lock) {
        memory[key(connectionId, title.id)] = title
        if (memory.size > MAX_MEMORY) memory.keys.iterator().let { it.next(); it.remove() }
    }

    fun recall(connectionId: String, itemId: String): IptvTitle? = synchronized(lock) {
        load(connectionId)
        memory[key(connectionId, itemId)]
    }

    /** Saves [title] to disk for its source. */
    fun keep(connectionId: String, title: IptvTitle) = synchronized(lock) {
        load(connectionId)
        val storeKey = "iptv.meta.$connectionId"
        val saved = runCatching {
            iptvJson.decodeFromString<List<Saved>>(ServerStorage.read(storeKey) ?: "[]")
        }.getOrDefault(emptyList()).filterNot { it.id == title.id }
        val next = (saved + Saved(title.id, title.kind.name, title.name, title.poster, title.backdrop, title.plot,
            title.year, title.rating, title.genres)).takeLast(MAX_SAVED)
        runCatching { ServerStorage.write(storeKey, iptvJson.encodeToString(next)) }
    }

    private fun load(connectionId: String) {
        if (!loaded.add(connectionId)) return
        val saved = runCatching {
            iptvJson.decodeFromString<List<Saved>>(ServerStorage.read("iptv.meta.$connectionId") ?: "[]")
        }.getOrDefault(emptyList())
        saved.forEach { s ->
            memory.getOrPut(key(connectionId, s.id)) {
                IptvTitle(s.id, runCatching { ServerMediaKind.valueOf(s.kind) }.getOrDefault(ServerMediaKind.MOVIE),
                    s.name, s.poster, s.backdrop, s.plot, s.year, s.rating, s.genres)
            }
        }
    }
}
