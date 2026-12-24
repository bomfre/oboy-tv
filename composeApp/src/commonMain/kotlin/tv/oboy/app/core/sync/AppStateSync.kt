package tv.oboy.app.core.sync

import co.touchlab.kermit.Logger
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import tv.oboy.app.core.auth.AuthRepository
import tv.oboy.app.core.auth.AuthState
import tv.oboy.app.core.network.SupabaseProvider
import tv.oboy.app.features.library.WatchLaterRepository
import tv.oboy.app.features.profiles.MAX_PROFILES
import tv.oboy.app.features.servers.ServerStorage

@Serializable
internal data class AppStateRow(
    val key: String,
    val value: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
private data class AppStatePush(val key: String, val value: String?)

/** What this device and the account last agreed on for one key. */
@Serializable
internal data class AppStateMark(val hash: String, val updatedAt: String)

internal data class AppStatePlan(val apply: List<AppStateRow>, val push: Map<String, String?>, val marks: Map<String, AppStateMark>)

internal fun appStateHash(value: String?): String = value?.let { "${it.length}:${it.hashCode()}" } ?: "-"

/** Lists kept one entry per line. */
private val lineLists = setOf("iptv.live.favourites", "iptv.live.pinned")

/** Lists and maps kept as JSON. */
private val jsonLists = setOf("iptv.live.folders", "iptv.live.custom", "iptv.xmltv", "sports.settings", "search.sources", "music.addons", "music.library")

/** Both sides' lists in one, for a device and an account that meet for the first time. Null when there is nothing to join. */
internal fun joinAppState(key: String, account: String?, device: String?): String? {
    if (account == null || device == null) return null
    if (key in lineLists) return (account.lines() + device.lines()).filter(String::isNotBlank).distinct().joinToString("\n")
    if (key !in jsonLists && !key.startsWith("watchlater.")) return null
    return runCatching { joinJson(Json.parseToJsonElement(account), Json.parseToJsonElement(device)).toString() }.getOrNull()
}

/** Objects get every key and arrays every entry of both; where a single value differs, the account's stays. */
private fun joinJson(account: JsonElement, device: JsonElement): JsonElement = when {
    account is JsonObject && device is JsonObject ->
        JsonObject(device + account.mapValues { (key, value) -> device[key]?.let { joinJson(value, it) } ?: value })
    account is JsonArray && device is JsonArray -> {
        // Songs from two sources, or two copies of one addon, can carry the same id.
        fun id(entry: JsonElement) =
            (entry as? JsonObject)?.get("id")?.let { listOf(it, entry["source"], entry["url"]) } ?: entry
        val known = account.map(::id).toSet()
        JsonArray(account + device.filter { id(it) !in known })
    }
    else -> account
}

/**
 * Decides each key by who changed it since the last sync. If both did, this device's newer change is kept; on a first
 * meeting there is no telling which is newer, so the account's value is used and lists are joined.
 */
internal fun planAppState(
    keys: List<String>,
    local: (String) -> String?,
    remote: List<AppStateRow>,
    marks: Map<String, AppStateMark>,
): AppStatePlan {
    val rows = remote.associateBy { it.key }
    val apply = mutableListOf<AppStateRow>()
    val push = linkedMapOf<String, String?>()
    val nextMarks = marks.toMutableMap()
    for (key in keys) {
        val mine = local(key)
        val row = rows[key]
        val mark = marks[key]
        fun agree(row: AppStateRow) { nextMarks[key] = AppStateMark(appStateHash(row.value), row.updatedAt) }
        when {
            row == null -> if (mine != null) push[key] = mine
            row.value == mine -> agree(row)
            mark == null -> {
                val joined = joinAppState(key, account = row.value, device = mine) ?: row.value
                if (joined != mine) apply += row.copy(value = joined)
                if (joined != row.value) push[key] = joined else agree(row)
            }
            appStateHash(mine) != mark.hash -> push[key] = mine
            else -> { apply += row; agree(row) }
        }
    }
    return AppStatePlan(apply, push, nextMarks)
}

/**
 * Syncs the choices kept in [ServerStorage]: live favourites and folders, hidden and renamed categories, guide links,
 * sports teams, Watch later and so on. Choices about one device (screen layout, network, reminders) stay on it.
 */
internal object AppStateSync {
    private const val MARKS_KEY = "account.appstate"
    private const val LOCAL_CHECK_MS = 15_000L
    private val log = Logger.withTag("AppStateSync")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val marksSerializer = MapSerializer(String.serializer(), AppStateMark.serializer())
    private val mutex = Mutex()

    private val keys = listOf(
        "iptv.live.favourites", "iptv.live.pinned", "iptv.live.folders", "iptv.live.custom", "iptv.live.behaviour",
        "iptv.xmltv", "sports.settings", "home.style", "home.sources", "opensubtitles.settings",
        "ai.settings", "autoplay.limits", "parental.settings", "search.sources", "setup.done",
        "music.addons", "music.settings", "music.library",
    ) + (1..MAX_PROFILES).map(WatchLaterRepository::key)

    /** Compares with the account and settles every difference. Throws when the server can't be reached. */
    suspend fun sync() = mutex.withLock {
        val rows = SupabaseProvider.client.postgrest.rpc("sync_pull_app_state").decodeList<AppStateRow>()
        val plan = planAppState(keys, ServerStorage::read, rows, readMarks())
        plan.apply.forEach { ServerStorage.write(it.key, it.value) }
        saveMarks(plan.marks)
        if (plan.push.isNotEmpty()) push(plan.push)
        if (plan.apply.isNotEmpty()) {
            log.i { "Applied ${plan.apply.size} choices from the account" }
            reloadAppState()
        }
    }

    /** Sends changes made on this device soon after they happen; costs nothing while there are none. */
    suspend fun watchLocalChanges() {
        while (true) {
            delay(LOCAL_CHECK_MS)
            val state = AuthRepository.state.value as? AuthState.Authenticated ?: continue
            if (state.isAnonymous) continue
            val marks = readMarks()
            // Before the first full sync there is nothing to compare with.
            if (marks.isEmpty()) continue
            if (keys.none { key -> appStateHash(ServerStorage.read(key)) != (marks[key]?.hash ?: "-") }) continue
            try {
                sync()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                log.w(error) { "Couldn't send changed choices; trying again shortly" }
            }
        }
    }

    private suspend fun push(values: Map<String, String?>) {
        val saved = SupabaseProvider.client.postgrest.rpc("sync_push_app_state", buildJsonObject {
            put("p_entries", json.encodeToJsonElement(values.map { (key, value) -> AppStatePush(key, value) }))
        }).decodeList<AppStateRow>()
        saveMarks(readMarks() + saved.associate { it.key to AppStateMark(appStateHash(values[it.key]), it.updatedAt) })
    }

    private fun readMarks(): Map<String, AppStateMark> = ServerStorage.read(MARKS_KEY)
        ?.let { runCatching { json.decodeFromString(marksSerializer, it) }.getOrNull() }.orEmpty()

    private fun saveMarks(marks: Map<String, AppStateMark>) =
        // The empty entry records that a first sync happened, even when there was nothing to agree on.
        ServerStorage.write(MARKS_KEY, json.encodeToString(marksSerializer, marks + ("" to AppStateMark("", ""))))
}

/** Makes every screen read its saved choices again. */
internal fun reloadAppState() {
    tv.oboy.app.features.iptv.LiveTvRepository.reloadChoices()
    tv.oboy.app.features.iptv.LiveTvBehaviour.reload()
    tv.oboy.app.features.iptv.XmltvGuide.reloadSettings()
    WatchLaterRepository.reload()
    tv.oboy.app.features.sports.SportsRepository.reload()
    tv.oboy.app.features.home.HomeSources.reload()
    tv.oboy.app.features.opensubtitles.OpenSubtitles.reload()
    tv.oboy.app.features.ai.AiTranslate.reload()
    tv.oboy.app.features.streams.StreamAutoPlayLimits.reload()
    tv.oboy.app.features.parental.ParentalControls.reload()
    tv.oboy.app.features.search.SearchSources.reload()
    tv.oboy.app.features.music.MusicAddons.reload()
    tv.oboy.app.features.music.MusicPreferences.reload()
    tv.oboy.app.features.music.MusicLibrary.reload()
    tv.oboy.app.features.setup.SetupWizard.closeIfDone()
}
