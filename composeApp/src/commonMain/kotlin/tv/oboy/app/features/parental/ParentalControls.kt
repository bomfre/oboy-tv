package tv.oboy.app.features.parental

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tv.oboy.app.features.servers.ServerStorage

@Serializable
data class ParentalSettings(
    /** Hash of the PIN; empty when parental controls are off. */
    val pinHash: String = "",
    /** IPTV accounts, servers (connection ids) and addons (manifest addresses) that are hidden. */
    val lockedSources: Set<String> = emptySet(),
    /** Single live channels, by their channel key. */
    val lockedChannels: Set<String> = emptySet(),
    /** Whole channel categories, as "connection id|category". */
    val lockedCategories: Set<String> = emptySet(),
) {
    val enabled: Boolean get() = pinHash.isNotEmpty()
}

/**
 * Hides chosen sources, categories and channels behind a PIN. Locked things disappear from Home, Live TV,
 * search and sources until the PIN is entered; they lock again when the app restarts.
 */
object ParentalControls {
    private const val KEY = "parental.settings"
    private val json = Json { ignoreUnknownKeys = true }

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<ParentalSettings> = _settings.asStateFlow()

    private val _unlocked = MutableStateFlow(false)
    /** True after the PIN was entered in this session. */
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    /** Bumped whenever what is hidden changes, so lists can refresh. */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun load(): ParentalSettings =
        ServerStorage.read(KEY)?.let { runCatching { json.decodeFromString(ParentalSettings.serializer(), it) }.getOrNull() }
            ?: ParentalSettings()

    fun reload() {
        _settings.value = load()
        _revision.value++
    }

    private fun save(next: ParentalSettings) {
        _settings.value = next
        ServerStorage.write(KEY, json.encodeToString(ParentalSettings.serializer(), next))
        _revision.value++
        notifyRepositories()
    }

    private fun notifyRepositories() {
        runCatching { tv.oboy.app.features.addons.AddonRepository.parentalChanged() }
        runCatching { tv.oboy.app.features.servers.ServerRepository.parentalChanged() }
        runCatching { tv.oboy.app.features.iptv.LiveTvRepository.parentalChanged() }
    }

    private val active: Boolean get() = _settings.value.enabled && !_unlocked.value

    fun isSourceLocked(id: String): Boolean = active && id in _settings.value.lockedSources
    fun isChannelLocked(key: String): Boolean = active && key in _settings.value.lockedChannels
    fun isCategoryLocked(connectionId: String, group: String): Boolean =
        active && "$connectionId|$group" in _settings.value.lockedCategories

    /** Whether the item is marked locked at all (for the settings checkboxes), unlocked or not. */
    fun marked(id: String): Boolean = id in _settings.value.lockedSources
    fun channelMarked(key: String): Boolean = key in _settings.value.lockedChannels
    fun categoryMarked(connectionId: String, group: String): Boolean = "$connectionId|$group" in _settings.value.lockedCategories

    fun checkPin(pin: String): Boolean = _settings.value.enabled && hash(pin) == _settings.value.pinHash

    fun setPin(pin: String) = save(_settings.value.copy(pinHash = hash(pin)))

    /** Turns parental controls off and forgets what was locked. */
    fun turnOff() {
        _unlocked.value = false
        save(ParentalSettings())
    }

    fun unlock(pin: String): Boolean {
        if (!checkPin(pin)) return false
        _unlocked.value = true
        _revision.value++
        notifyRepositories()
        return true
    }

    fun lockAgain() {
        _unlocked.value = false
        _revision.value++
        notifyRepositories()
    }

    fun toggleSource(id: String) = save(_settings.value.let { it.copy(lockedSources = it.lockedSources.toggle(id)) })
    fun toggleChannel(key: String) = save(_settings.value.let { it.copy(lockedChannels = it.lockedChannels.toggle(key)) })
    fun toggleCategory(connectionId: String, group: String) =
        save(_settings.value.let { it.copy(lockedCategories = it.lockedCategories.toggle("$connectionId|$group")) })

    private fun Set<String>.toggle(v: String) = if (v in this) this - v else this + v

    /** A salted FNV-1a hash: enough to keep the PIN from being read straight out of a backup file. */
    private fun hash(pin: String): String {
        var h = 0xcbf29ce484222325uL
        for (c in "oboy-parental:$pin") {
            h = h xor c.code.toULong()
            h *= 0x100000001b3uL
        }
        return h.toString(16)
    }
}
