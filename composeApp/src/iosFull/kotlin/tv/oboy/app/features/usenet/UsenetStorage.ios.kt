package tv.oboy.app.features.usenet

import kotlin.concurrent.Volatile
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.json.Json
import platform.Foundation.NSUserDefaults
import tv.oboy.app.core.storage.KeychainStore

/**
 * Profile-local sources in the Keychain, readable on this device only after its first unlock; never
 * part of profile or cloud sync, nor of device backups.
 */
internal class KeychainUsenetSourceStorage {
    private val keychain = KeychainStore("tv.oboy.media.usenet")
    private val lock = SynchronizedObject()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    // Screens read the sources on the main thread: each profile is read once, every later read is this copy.
    private val decoded = HashMap<Int, UsenetSourceConfiguration>()

    fun read(profileId: Int): UsenetSourceConfiguration = synchronized(lock) {
        decoded[profileId]?.let { return@synchronized it }
        // Do not silently overwrite credentials if the Keychain cannot be read.
        val stored = keychain.read(key(profileId)) ?: return@synchronized UsenetSourceConfiguration()
        json.decodeFromString(UsenetSourceConfiguration.serializer(), stored).also { decoded[profileId] = it }
    }

    fun update(profileId: Int, value: UsenetSourceConfiguration): Unit = synchronized(lock) {
        value.validate()
        keychain.write(key(profileId), json.encodeToString(UsenetSourceConfiguration.serializer(), value))
        decoded[profileId] = value
    }

    fun removeProfile(profileId: Int): Unit = synchronized(lock) {
        // Dropped first: a failed delete must not leave removed credentials readable.
        decoded.remove(profileId)
        keychain.write(key(profileId), null)
    }

    fun clear(): Unit = synchronized(lock) {
        decoded.clear()
        keychain.clear()
    }

    private fun key(profileId: Int) = "profile_$profileId"
}

/** One group of keys in the app's user defaults, named "[prefix].key". */
internal class DefaultsUsenetPreferences(private val prefix: String) : UsenetPreferences {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun getString(key: String): String? = defaults.stringForKey("$prefix.$key")
    override fun putString(key: String, value: String) = defaults.setObject(value, forKey = "$prefix.$key")
    override fun remove(key: String) = defaults.removeObjectForKey("$prefix.$key")
}

/** Holds no credentials and is shared by profiles; only an account reset clears it. */
internal class DefaultsNewznabStateStorage : NewznabStateStorage {
    private val preferences = DefaultsUsenetPreferences("usenet_indexer_state")

    override fun load(): String? = preferences.getString(KEY)
    override fun save(value: String) = preferences.putString(KEY, value)
    @Volatile override var generation = 0
        private set

    fun clear() {
        preferences.remove(KEY)
        generation += 1
    }

    private companion object { const val KEY = "indexers" }
}

/** Holds no credentials and is shared by profiles; only an account reset clears it. */
internal class DefaultsUnplayableReleaseStorage : UnplayableReleaseStorage {
    private val preferences = DefaultsUsenetPreferences("usenet_unplayable_releases")

    override fun load(): String? = preferences.getString(KEY)
    override fun save(value: String) = preferences.putString(KEY, value)
    @Volatile override var generation = 0
        private set

    fun clear() {
        preferences.remove(KEY)
        generation += 1
    }

    private companion object { const val KEY = "releases" }
}

internal class DefaultsUsenetStatsStorage : UsenetStatsStorage {
    private val preferences = DefaultsUsenetPreferences("usenet_source_stats")

    override fun load(): String? = preferences.getString(KEY)
    override fun save(value: String) = preferences.putString(KEY, value)
    override fun clear() = preferences.remove(KEY)
    override fun loadPreference(name: String): String? = preferences.getString(name)
    override fun savePreference(name: String, value: String) = preferences.putString(name, value)
    @Volatile override var generation = 0
        private set

    /** An account reset: the counts and the chosen filters go. They hold no credential and are shared by profiles. */
    fun clearAll() {
        listOf(KEY, "period", "content").forEach(preferences::remove)
        generation += 1
    }

    private companion object { const val KEY = "stats" }
}
