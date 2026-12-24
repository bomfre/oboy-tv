package tv.oboy.app.features.iptv

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.Serializable
import tv.oboy.app.features.servers.ServerStorage

/** Decompresses a .gz guide file; null where the platform can't. */
internal expect fun gunzipOrNull(bytes: ByteArray): ByteArray?

@Serializable
data class XmltvSettings(
    /** Guide links the user added (XMLTV, plain or .gz). */
    val urls: List<String> = emptyList(),
    /** Hours added to every programme time, for guides in the wrong time zone. */
    val offsetHours: Int = 0,
    /** Also use the guide links that M3U playlists name in their header. */
    val usePlaylistGuides: Boolean = true,
)

/**
 * XMLTV guides, as in Freboy TV: your own links plus the ones playlists name. Programmes are matched
 * to channels by tvg-id, then by name. Only the next day and a half are kept, to save memory.
 */
object XmltvGuide {
    private const val KEY = "iptv.xmltv"
    private const val MAX_AGE_SEC = 6 * 3600L
    private val _settings = MutableStateFlow(XmltvSettings())
    val settings: StateFlow<XmltvSettings> = _settings.asStateFlow()
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()
    private val playlistGuides = mutableMapOf<String, List<String>>()
    private var byId: Map<String, List<LiveProgramme>> = emptyMap()
    private var byName: Map<String, List<LiveProgramme>> = emptyMap()
    private var loadedAtSec = 0L
    private var loadedFor: List<String> = emptyList()
    private val lock = Mutex()
    private var settingsLoaded = false

    private fun ensureSettings() {
        if (settingsLoaded) return
        settingsLoaded = true
        _settings.value = ServerStorage.read(KEY)?.let {
            runCatching { iptvJson.decodeFromString(XmltvSettings.serializer(), it) }.getOrNull()
        } ?: XmltvSettings()
    }

    /** Reads the saved links again, after they came from your account. */
    fun reloadSettings() { settingsLoaded = false; ensureSettings() }

    fun update(transform: (XmltvSettings) -> XmltvSettings) {
        ensureSettings()
        _settings.value = transform(_settings.value)
        ServerStorage.write(KEY, iptvJson.encodeToString(XmltvSettings.serializer(), _settings.value))
        loadedAtSec = 0L
    }

    internal fun rememberPlaylistGuides(connectionId: String, urls: List<String>) {
        playlistGuides[connectionId] = urls
    }

    private fun urls(): List<String> {
        ensureSettings()
        val s = _settings.value
        return (s.urls + if (s.usePlaylistGuides) playlistGuides.values.flatten() else emptyList()).distinct()
    }

    fun hasGuides(): Boolean = urls().isNotEmpty()

    /** Programmes for a channel, or empty when no guide names it. */
    suspend fun programmes(channel: LiveChannel): List<LiveProgramme> {
        ensureLoaded()
        channel.epgId?.lowercase()?.let { id -> byId[id]?.let { return it } }
        return byName[normalise(channel.name)].orEmpty()
    }

    /** Downloads the guides again on the next look. */
    fun invalidate() {
        loadedAtSec = 0L
    }

    private suspend fun ensureLoaded() = lock.withLock {
        val wanted = urls()
        val now = LiveGuide.nowSec()
        if (wanted.isEmpty()) {
            byId = emptyMap(); byName = emptyMap(); return@withLock
        }
        if (wanted == loadedFor && now - loadedAtSec < MAX_AGE_SEC) return@withLock
        val ids = HashMap<String, MutableList<LiveProgramme>>()
        val names = HashMap<String, MutableList<LiveProgramme>>()
        var failed = 0
        val offset = _settings.value.offsetHours * 3600L
        wanted.forEach { url ->
            runCatching {
                _status.value = "Loading guide…"
                val text = download(url)
                parse(text, now, offset, ids, names)
            }.onFailure { failed++ }
        }
        byId = ids.mapValues { (_, l) -> l.sortedBy { it.startSec } }
        byName = names.mapValues { (_, l) -> l.sortedBy { it.startSec }.distinctBy { it.startSec } }
        loadedFor = wanted
        loadedAtSec = now
        _status.value = when {
            failed == wanted.size -> "Couldn't load the guide links"
            failed > 0 -> "$failed of ${wanted.size} guide links didn't load"
            else -> "Guide loaded: ${ids.size} channels"
        }
    }

    private suspend fun download(url: String): String {
        val bytes = IptvHttp.client.get(url) { header("Accept-Encoding", "gzip") }.readRawBytes()
        val plain = if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            gunzipOrNull(bytes) ?: error("Can't open .gz guides here")
        } else {
            bytes
        }
        return plain.decodeToString()
    }

    private fun parse(
        text: String,
        now: Long,
        offset: Long,
        ids: MutableMap<String, MutableList<LiveProgramme>>,
        names: MutableMap<String, MutableList<LiveProgramme>>,
    ) {
        // Channel id → display names, so channels without tvg-id can match by name.
        val channelNames = HashMap<String, MutableList<String>>()
        var i = 0
        while (true) {
            val start = text.indexOf("<channel ", i).takeIf { it >= 0 } ?: break
            val end = text.indexOf("</channel>", start).takeIf { it >= 0 } ?: break
            val block = text.substring(start, end)
            val id = attr(block, "id")?.lowercase()
            if (id != null) {
                var j = 0
                while (true) {
                    val d = block.indexOf("<display-name", j).takeIf { it >= 0 } ?: break
                    val open = block.indexOf('>', d) + 1
                    val close = block.indexOf("</display-name>", open).takeIf { it >= 0 } ?: break
                    channelNames.getOrPut(id) { mutableListOf() } += normalise(unescape(block.substring(open, close)))
                    j = close
                }
            }
            i = end
        }
        val from = now - 3 * 3600
        val to = now + 36 * 3600
        i = 0
        while (true) {
            val start = text.indexOf("<programme", i).takeIf { it >= 0 } ?: break
            val end = text.indexOf("</programme>", start).takeIf { it >= 0 } ?: break
            i = end + 12
            val headEnd = text.indexOf('>', start)
            val head = text.substring(start, headEnd)
            val begin = attr(head, "start")?.let(::time)?.plus(offset) ?: continue
            val stop = attr(head, "stop")?.let(::time)?.plus(offset) ?: (begin + 1800)
            if (stop < from || begin > to) continue
            val channel = attr(head, "channel")?.lowercase() ?: continue
            val body = text.substring(headEnd + 1, end)
            val title = tag(body, "title") ?: continue
            val programme = LiveProgramme(title = title, startSec = begin, endSec = stop, description = tag(body, "desc"))
            ids.getOrPut(channel) { mutableListOf() } += programme
            channelNames[channel]?.forEach { n -> names.getOrPut(n) { mutableListOf() } += programme }
            names.getOrPut(normalise(channel.substringBeforeLast('.'))) { mutableListOf() } += programme
        }
    }

    private fun attr(head: String, name: String): String? {
        val key = " $name=\""
        val s = head.indexOf(key).takeIf { it >= 0 } ?: return null
        val e = head.indexOf('"', s + key.length).takeIf { it >= 0 } ?: return null
        return unescape(head.substring(s + key.length, e))
    }

    private fun tag(body: String, name: String): String? {
        val s = body.indexOf("<$name").takeIf { it >= 0 } ?: return null
        val open = body.indexOf('>', s) + 1
        val e = body.indexOf("</$name>", open).takeIf { it >= 0 } ?: return null
        return unescape(body.substring(open, e)).trim().takeIf { it.isNotEmpty() }
    }

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'").replace("<![CDATA[", "").replace("]]>", "")

    /** "20261224183000 +0100" → epoch seconds. */
    internal fun time(raw: String): Long? {
        val t = raw.trim()
        if (t.length < 12) return null
        val y = t.substring(0, 4).toIntOrNull() ?: return null
        val mo = t.substring(4, 6).toIntOrNull() ?: return null
        val d = t.substring(6, 8).toIntOrNull() ?: return null
        val h = t.substring(8, 10).toIntOrNull() ?: return null
        val mi = t.substring(10, 12).toIntOrNull() ?: return null
        val sec = if (t.length >= 14) t.substring(12, 14).toIntOrNull() ?: 0 else 0
        val utc = runCatching { LocalDateTime(y, mo, d, h, mi, sec).toInstant(TimeZone.UTC).epochSeconds }.getOrNull() ?: return null
        val zone = t.substringAfter(' ', "").trim()
        if (zone.length >= 5 && (zone[0] == '+' || zone[0] == '-')) {
            val zh = zone.substring(1, 3).toIntOrNull() ?: 0
            val zm = zone.substring(3, 5).toIntOrNull() ?: 0
            val shift = (zh * 3600 + zm * 60) * if (zone[0] == '+') 1 else -1
            return utc - shift
        }
        return utc
    }

    /** Lower case, no punctuation, quality tags or country prefixes, so "UK: BBC One HD" matches "bbc one". */
    internal fun normalise(name: String): String = name.lowercase()
        .replace(Regex("^[a-z]{2,3}\\s*[:|\\-]\\s*"), "")
        .replace(Regex("\\b(fhd|uhd|hd|sd|4k|hevc|h265|1080p|720p|backup|\\+1)\\b"), "")
        .replace(Regex("[^a-z0-9]"), "")
}
