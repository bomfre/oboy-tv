package tv.oboy.app.features.iptv

import androidx.compose.runtime.Composable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.collection.CollectionRepository
import tv.oboy.app.features.library.LibraryItem
import tv.oboy.app.features.library.LibraryRepository
import tv.oboy.app.features.library.WatchLaterRepository
import tv.oboy.app.features.servers.ServerProviders
import tv.oboy.app.features.servers.ServerRepository
import tv.oboy.app.features.servers.ServerStorage
import kotlin.time.Clock

/** Lets the person save a text file where they choose; [onResult] says whether it was written. */
@Composable
internal expect fun rememberTextFileSaver(onResult: (Result<Unit>) -> Unit): (fileName: String, text: String) -> Unit

data class BackupRestoreResult(val sources: Int, val failedSources: List<String>, val addons: Int, val titles: Int)

/**
 * One file with your sources and their logins, addons, collections, My list, Watch later,
 * live favourites and folders, and app choices. It holds logins, so keep it private.
 */
object OboyBackup {
    const val FORMAT = "oboy-tv-backup"
    private val storageKeys = listOf(
        "iptv.live.favourites", "iptv.live.layout", "iptv.live.folders", "iptv.live.pinned", "search.layout", "sports.settings", "home.style", "appearance.text", "home.sources", "opensubtitles.settings", "ai.settings", "network.dns", "network.dns.custom", "network.useragent", "autoplay.limits", "sports.home.expanded", "parental.settings", "setup.done", "music.settings", "music.addons", "music.library", "search.sources",
    )
    private val librarySerializer = kotlinx.serialization.builtins.ListSerializer(LibraryItem.serializer())

    fun fileName(): String {
        val date = Clock.System.now().toString().take(10)
        return "oboy-tv-backup-$date.json"
    }

    fun export(): String {
        val sources = buildJsonArray {
            ServerRepository.uiState.value.connections.forEach { c ->
                if (c.providerId !in IPTV_PROVIDER_IDS) return@forEach
                val creds = ServerRepository.session(c.id)?.iptv ?: IptvCredentials()
                add(buildJsonObject {
                    put("provider", c.providerId)
                    put("name", c.name)
                    put("address", c.address)
                    put("username", creds.username)
                    put("password", creds.password)
                    put("mac", creds.mac)
                    put("userAgent", creds.userAgent)
                    put("enabled", c.enabled)
                })
            }
        }
        val root = buildJsonObject {
            put("format", FORMAT)
            put("version", 1)
            put("created", Clock.System.now().toString())
            put("sources", sources)
            put("addons", buildJsonArray {
                AddonRepository.uiState.value.addons.forEach { add(JsonPrimitive(it.manifestUrl)) }
            })
            put("collections", iptvJson.parseToJsonElement(CollectionRepository.exportToJson()))
            put("myList", iptvJson.encodeToJsonElement(librarySerializer, LibraryRepository.uiState.value.items))
            WatchLaterRepository.ensureLoaded()
            put("watchLater", iptvJson.encodeToJsonElement(librarySerializer, WatchLaterRepository.items.value))
            put("storage", buildJsonObject {
                storageKeys.forEach { key -> ServerStorage.read(key)?.let { put(key, it) } }
            })
        }
        return root.toString()
    }

    /** Restores an Oboy TV backup; a Freboy TV backup file works too (its playlists come across). */
    suspend fun restore(text: String): BackupRestoreResult {
        val root = runCatching { iptvJson.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: throw IllegalArgumentException("This isn't a backup file.")
        when (root["format"].str()) {
            "freboy-tv-backup" -> {
                val r = FreboyBackupImport.import(text)
                return BackupRestoreResult(r.added, r.failed, 0, 0)
            }
            FORMAT -> Unit
            else -> throw IllegalArgumentException("This isn't an Oboy TV backup file.")
        }
        (root["storage"] as? JsonObject)?.forEach { (key, value) ->
            if (key in storageKeys) ServerStorage.write(key, value.str())
        }
        var added = 0
        val failed = mutableListOf<String>()
        val existing = ServerRepository.uiState.value.connections.map { it.providerId to it.address.trimEnd('/') }.toSet()
        for (s in root["sources"].objects()) {
            val providerId = s["provider"].str() ?: continue
            val provider = ServerProviders.forId(providerId) ?: continue
            val address = s["address"].str() ?: continue
            if ((providerId to address.trimEnd('/')) in existing) continue
            val name = s["name"].str() ?: address
            val (user, pass) = when (providerId) {
                "xtream" -> (s["username"].str() ?: "") to (s["password"].str() ?: "")
                "stalker" -> (s["mac"].str() ?: s["username"].str() ?: "") to (s["userAgent"].str() ?: "")
                else -> name to (s["userAgent"].str() ?: "")
            }
            runCatching { ServerRepository.connect(provider, address, user, pass) }
                .onSuccess { added++ }
                .onFailure { failed += name }
        }
        var addons = 0
        val haveAddons = AddonRepository.uiState.value.addons.map { it.manifestUrl }.toSet()
        (root["addons"] as? JsonArray)?.forEach { el ->
            val url = (el as? JsonPrimitive)?.content ?: return@forEach
            if (url !in haveAddons && runCatching { AddonRepository.addAddon(url) }.isSuccess) addons++
        }
        root["collections"]?.let { runCatching { CollectionRepository.importFromJson(it.toString()) } }
        var titles = 0
        root["myList"]?.let { el ->
            runCatching { iptvJson.decodeFromJsonElement(librarySerializer, el) }.getOrNull()?.forEach { item ->
                if (!LibraryRepository.isSaved(item.id, item.type)) { LibraryRepository.save(item); titles++ }
            }
        }
        root["watchLater"]?.let { el ->
            runCatching { iptvJson.decodeFromJsonElement(librarySerializer, el) }.getOrNull()?.forEach { item ->
                if (!WatchLaterRepository.contains(item.id)) { WatchLaterRepository.toggle(item); titles++ }
            }
        }
        LiveTvRepository.refresh(force = true)
        tv.oboy.app.features.sports.SportsRepository.reload()
        tv.oboy.app.core.ui.TextAppearanceRepository.reload()
        tv.oboy.app.features.home.HomeSources.reload()
        tv.oboy.app.features.opensubtitles.OpenSubtitles.reload()
        tv.oboy.app.features.ai.AiTranslate.reload()
        tv.oboy.app.features.parental.ParentalControls.reload()
        tv.oboy.app.features.search.SearchSources.reload()
        tv.oboy.app.features.music.MusicPreferences.reload()
        tv.oboy.app.features.music.MusicAddons.reload()
        tv.oboy.app.features.music.MusicLibrary.reload()
        return BackupRestoreResult(added, failed, addons, titles)
    }
}
