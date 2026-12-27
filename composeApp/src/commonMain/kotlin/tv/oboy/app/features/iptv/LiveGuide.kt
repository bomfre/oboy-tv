package tv.oboy.app.features.iptv

import tv.oboy.app.features.servers.ServerRepository
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64
import kotlin.time.Clock

data class LiveProgramme(
    val title: String,
    val startSec: Long,
    val endSec: Long,
    val description: String? = null,
    /** Server-time start as the source wrote it (Xtream catch-up links need it). */
    val startRaw: String? = null,
    val hasArchive: Boolean = false,
) {
    fun isOn(nowSec: Long) = nowSec in startSec until endSec
    fun progress(nowSec: Long): Float =
        if (endSec <= startSec) 0f else ((nowSec - startSec).toFloat() / (endSec - startSec)).coerceIn(0f, 1f)
}

/** TV guide for Xtream and Stalker channels: now and next for the list, a full day for the guide sheet. */
object LiveGuide {
    private val short = IptvCache<List<LiveProgramme>>(ttlMs = 10 * 60_000L)
    private val full = IptvCache<List<LiveProgramme>>(ttlMs = 20 * 60_000L)
    private val stalkerAll = IptvCache<Map<String, List<LiveProgramme>>>(ttlMs = 30 * 60_000L)
    private val gate = Semaphore(4)

    suspend fun clear() {
        short.clear(""); full.clear(""); stalkerAll.clear("")
    }

    fun nowSec(): Long = Clock.System.now().epochSeconds

    fun supports(channel: LiveChannel): Boolean =
        ServerRepository.connection(channel.connectionId)?.providerId in setOf("xtream", "stalker") ||
            XmltvGuide.hasGuides() || LiveTvRepository.guideTwin(channel) != null

    /** The programme on now and the one after, or empty when the source has no guide. */
    suspend fun nowNext(channel: LiveChannel): List<LiveProgramme> = runCatching {
        val now = nowSec()
        short.get(channel.id) { gate.withPermit { load(channel, full = false) } }
            .filter { it.endSec > now }
            .take(2)
    }.getOrDefault(emptyList())

    /** Today's programmes, including past ones that can be replayed. */
    suspend fun day(channel: LiveChannel): List<LiveProgramme> =
        full.get(channel.id) { load(channel, full = true) }

    private suspend fun load(channel: LiveChannel, full: Boolean): List<LiveProgramme> {
        val c = ServerRepository.connection(channel.connectionId) ?: return borrowed(channel, full)
        val session = ServerRepository.session(c.id) ?: return XmltvGuide.programmes(channel)
        return when (c.providerId) {
            "xtream" -> {
                val x = session.xtream()
                val js = if (full) {
                    IptvHttp.getJson(x.api("get_simple_data_table", mapOf("stream_id" to channel.ref)))
                } else {
                    x.shortEpg(channel.ref, limit = 4)
                }
                ((js as? JsonObject)?.get("epg_listings")).objects().mapNotNull(::xtreamProgramme).sortedBy { it.startSec }
            }
            "stalker" -> {
                val all = stalkerAll.get(c.id) {
                    StalkerClients.forSession(session).epg(hours = if (full) 24 else 12)
                        .mapValues { (_, list) -> list.mapNotNull(::stalkerProgramme).sortedBy { it.startSec } }
                }
                all[channel.id.substringAfter('|')].orEmpty()
            }
            else -> return borrowed(channel, full)
        }.ifEmpty { XmltvGuide.programmes(channel) }
    }

    /** Addon and M3U channels have no guide of their own: a guide link's, or that of the same channel in your accounts. */
    private suspend fun borrowed(channel: LiveChannel, full: Boolean): List<LiveProgramme> =
        XmltvGuide.programmes(channel).ifEmpty { LiveTvRepository.guideTwin(channel)?.let { load(it, full) }.orEmpty() }

    private fun decode(text: String?): String? = text?.let {
        runCatching {
            Base64.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(it.trim()).decodeToString()
        }.getOrNull() ?: it
    }?.takeIf { it.isNotBlank() }

    private fun xtreamProgramme(o: JsonObject): LiveProgramme? {
        val start = o["start_timestamp"].long() ?: return null
        val end = o["stop_timestamp"].long() ?: o["end_timestamp"].long() ?: return null
        return LiveProgramme(
            title = decode(o["title"].str()) ?: "Programme",
            startSec = start, endSec = end,
            description = decode(o["description"].str()),
            startRaw = o["start"].str(),
            hasArchive = o["has_archive"].int() == 1,
        )
    }

    private fun stalkerProgramme(o: JsonObject): LiveProgramme? {
        val start = o["start_timestamp"].long() ?: return null
        val end = o["stop_timestamp"].long() ?: (start + (o["duration"].long() ?: 0L))
        return LiveProgramme(
            title = o["name"].str() ?: "Programme",
            startSec = start, endSec = end,
            description = o["descr"].str()?.takeIf { it.isNotBlank() },
        )
    }

    /** "2026-12-22 20:00:00" → "2026-12-22:20-00", the form Xtream timeshift links use. */
    internal fun xtreamTimeshiftStart(raw: String): String? {
        val m = Regex("""(\d{4}-\d{2}-\d{2})[ T](\d{2}):(\d{2})""").find(raw) ?: return null
        val (date, h, min) = m.destructured
        return "$date:$h-$min"
    }
}
