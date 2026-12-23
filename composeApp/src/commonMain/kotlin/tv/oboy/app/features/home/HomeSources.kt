package tv.oboy.app.features.home

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import tv.oboy.app.features.iptv.IPTV_PROVIDER_IDS
import tv.oboy.app.features.iptv.iptvJson
import tv.oboy.app.features.servers.ServerRepository
import tv.oboy.app.features.servers.ServerStorage

enum class HomeSourceKind(val label: String, val detail: String) {
    IPTV("IPTV playlists", "Films and series from your Xtream, portal and M3U sources"),
    SERVERS("Media servers", "Plex, Jellyfin and Emby libraries"),
    ADDONS("Addons", "Catalogs from your installed addons"),
}

@Serializable
data class HomeSourcesSettings(
    val hiddenKinds: Set<String> = emptySet(),
    /** Single sources switched off: an addon's manifest address or a server connection id. */
    val hiddenSources: Set<String> = emptySet(),
)

data class HomeSourceEntry(val id: String, val name: String, val kind: HomeSourceKind)

/** Which sources fill the Home rows. Hidden sources still work everywhere else. */
object HomeSources {
    private const val PREFS = "home.sources"
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<HomeSourcesSettings> = _settings.asStateFlow()

    private fun load(): HomeSourcesSettings =
        ServerStorage.read(PREFS)?.let { runCatching { iptvJson.decodeFromString(HomeSourcesSettings.serializer(), it) }.getOrNull() }
            ?: HomeSourcesSettings()

    fun reload() { _settings.value = load() }

    private fun save(s: HomeSourcesSettings) {
        _settings.value = s
        ServerStorage.write(PREFS, iptvJson.encodeToString(HomeSourcesSettings.serializer(), s))
    }

    fun setKindVisible(kind: HomeSourceKind, visible: Boolean) = _settings.value.let { s ->
        save(s.copy(hiddenKinds = if (visible) s.hiddenKinds - kind.name else s.hiddenKinds + kind.name))
    }

    fun setSourceVisible(id: String, visible: Boolean) = _settings.value.let { s ->
        save(s.copy(hiddenSources = if (visible) s.hiddenSources - id else s.hiddenSources + id))
    }

    fun kindOf(definition: HomeCatalogDefinition): HomeSourceKind {
        val connectionId = definition.serverConnectionId ?: return HomeSourceKind.ADDONS
        val provider = ServerRepository.connection(connectionId)?.providerId
        return if (provider in IPTV_PROVIDER_IDS) HomeSourceKind.IPTV else HomeSourceKind.SERVERS
    }

    fun sourceIdOf(definition: HomeCatalogDefinition): String = definition.serverConnectionId ?: definition.manifestUrl

    fun visible(definition: HomeCatalogDefinition, s: HomeSourcesSettings = _settings.value): Boolean =
        kindOf(definition).name !in s.hiddenKinds && sourceIdOf(definition) !in s.hiddenSources

    /** Every source that has Home rows, for the settings list. */
    fun entries(definitions: List<HomeCatalogDefinition>): List<HomeSourceEntry> =
        definitions.distinctBy(::sourceIdOf).map { d ->
            val name = d.serverConnectionId?.let { ServerRepository.connection(it)?.name } ?: d.addonName
            HomeSourceEntry(sourceIdOf(d), name, kindOf(d))
        }.sortedWith(compareBy({ it.kind.ordinal }, { it.name.lowercase() }))
}
