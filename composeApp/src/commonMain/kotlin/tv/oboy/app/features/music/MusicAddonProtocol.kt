package tv.oboy.app.features.music

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import tv.oboy.app.features.addons.httpRequestRaw

/**
 * The open music addon protocol used by Eclipse Music and BitChord. An addon is a web server that
 * answers `/manifest.json`, `/search?q=` and `/stream/{id}` with JSON, and optionally `/album`,
 * `/artist`, `/playlist`, `/catalog` and `/resolve`. No code from the addon runs in the app.
 */
internal object MusicAddonProtocol {
    private const val MAX_BODY = 4 * 1024 * 1024

    /** Like [getJson], but asks again when the addon is busy, still preparing the song or stumbling. */
    suspend fun getJsonPatiently(url: String): JsonObject? {
        var attempt = 1
        while (true) {
            try {
                return getJson(url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val wait = retryDelayMs((e as? MusicAddonException)?.status, (e as? MusicAddonException)?.retryAfterSec, attempt) ?: throw e
                delay(wait)
                attempt++
            }
        }
    }

    /** How long to wait before asking again; null when asking again won't help. A null [status] is a lost connection. */
    internal fun retryDelayMs(status: Int?, retryAfterSec: Int?, attempt: Int): Long? {
        val tries = when (status) {
            null, 429, 500, 502, 503, 504 -> 3
            // Some addons also answer 401 when their own source is briefly busy.
            401 -> 2
            else -> 1
        }
        if (attempt >= tries) return null
        return retryAfterSec?.let { it.coerceIn(1, 15) * 1000L } ?: (attempt * 2000L)
    }

    /** Fetches JSON; null means the addon doesn't hold what was asked for. */
    suspend fun getJson(url: String): JsonObject? {
        val response = httpRequestRaw(
            method = "GET", url = url, headers = mapOf("Accept" to "application/json"), body = "",
            maxResponseBodyBytes = MAX_BODY,
        )
        if (response.status == 404) return null
        val status = response.status
        val retryAfter = response.headers.entries.firstOrNull { it.key.equals("Retry-After", true) }?.value?.trim()?.toIntOrNull()
        if (response.status == 401 || response.status == 403) {
            val challenge = response.headers.entries.firstOrNull { it.key.equals("WWW-Authenticate", true) }?.value.orEmpty()
            throw MusicAddonException(
                if (challenge.contains("BitChord", ignoreCase = true)) ONLY_BITCHORD
                else "This addon refused the request. It may need its own sign-in or only work in another app.",
                status,
            )
        }
        if (response.status == 429) throw MusicAddonException("This addon is getting too many requests. Try again in a minute.", status, retryAfter)
        if (response.status !in 200..299) throw MusicAddonException("The addon answered with an error ($status).", status, retryAfter)
        return runCatching { musicJson.parseToJsonElement(response.body) }.getOrNull() as? JsonObject
    }

    /** The addon's base address from whatever was pasted: its page address or its manifest link. */
    fun normalizeBase(raw: String): String {
        var url = raw.trim()
        if (!url.contains("://")) url = "https://$url"
        val query = url.substringAfter('?', "")
        var path = url.substringBefore('?').substringBefore('#').trimEnd('/')
        if (path.substringAfterLast('/').endsWith(".json", ignoreCase = true)) path = path.substringBeforeLast('/')
        path = path.trimEnd('/')
        return if (query.isEmpty()) path else "$path?$query"
    }

    fun manifestUrl(base: String): String = musicUrl(base, listOf("manifest.json"))

    /** Film addons never declare `search`, and music addons name songs or albums as their types. */
    fun isMusicManifest(manifest: JsonObject): Boolean {
        val resources = manifest["resources"].names().map(String::lowercase)
        val types = manifest["types"].names().map(String::lowercase)
        return "search" in resources || ("stream" in resources && types.any { it in setOf("track", "album", "artist") })
    }

    fun parseManifest(base: String, manifest: JsonObject, previous: MusicAddon? = null): MusicAddon {
        if (manifest.flag("bitchordAuth")) throw MusicAddonException(ONLY_BITCHORD)
        val id = manifest.text("id") ?: throw MusicAddonException("That link answered, but not with an addon.")
        val settings = manifest.list("settings")
        val options = settings.firstOrNull { it.text("key") == "quality" }?.list("options").orEmpty()
            .mapNotNull { option -> option.text("value")?.let { MusicQualityOption(it, option.text("label") ?: it) } }
            .distinctBy { it.value }
        return MusicAddon(
            url = base,
            id = id,
            name = manifest.text("name") ?: id,
            version = manifest.text("version").orEmpty(),
            description = manifest.text("description").orEmpty(),
            icon = manifest.text("icon", "logo"),
            enabled = previous?.enabled ?: true,
            resources = manifest["resources"].names(),
            catalogs = manifest.list("catalogs").mapNotNull { c ->
                val catalogId = c.text("id") ?: return@mapNotNull null
                MusicAddonCatalog(catalogId, c.text("type") ?: "track", c.text("name", "title") ?: catalogId)
            },
            defaults = settings.mapNotNull { s ->
                val key = s.text("key") ?: return@mapNotNull null
                s.text("default")?.let { key to it }
            }.toMap(),
            qualityOptions = options.takeIf { it.size > 1 }.orEmpty(),
            pickedQuality = previous?.pickedQuality?.takeIf { picked -> options.any { it.value == picked } },
            allowsDownloads = manifest.text("allowDownloads")?.lowercase() !in setOf("0", "false"),
        )
    }

    /** What goes with every request: the addon's defaults, with the quality the person wants. */
    fun params(addon: MusicAddon, quality: MusicQuality): Map<String, String> {
        return addon.defaults + ("quality" to qualities(addon, quality).first())
    }

    /** The qualities to try for a song, the wanted one first: many songs don't exist in lossless. */
    fun qualities(addon: MusicAddon, quality: MusicQuality): List<String> {
        val options = addon.qualityOptions.map { it.value }
        val wanted = addon.pickedQuality ?: qualityValue(options, quality)
        if (addon.pickedQuality == null && quality == MusicQuality.LOSSLESS_ONLY) return listOf(wanted)
        val others = if (options.isEmpty()) listOf(if (quality == MusicQuality.HIGH) "LOW" else "HIGH") else {
            // Lower qualities before higher ones; addons list the best first or last, so both sides are tried.
            val at = options.indexOf(wanted)
            options.drop(at + 1) + options.take(at.coerceAtLeast(0)).reversed()
        }
        return (listOf(wanted) + others).distinct().take(3)
    }

    internal fun qualityValue(options: List<String>, quality: MusicQuality): String {
        if (options.isEmpty()) return when (quality) {
            MusicQuality.BEST, MusicQuality.LOSSLESS_ONLY -> "LOSSLESS"
            MusicQuality.HIGH -> "HIGH"
            MusicQuality.DATA_SAVER -> "LOW"
        }
        val words = when (quality) {
            MusicQuality.BEST, MusicQuality.LOSSLESS_ONLY ->
                return options.firstOrNull { isLossless(it) == true } ?: options.first()
            MusicQuality.HIGH -> listOf("high", "320", "normal", "standard")
            MusicQuality.DATA_SAVER -> listOf("low", "96", "128", "min")
        }
        return options.firstOrNull { o -> words.any { o.lowercase() == it } }
            ?: options.firstOrNull { o -> words.any { it in o.lowercase() } }
            ?: if (quality == MusicQuality.DATA_SAVER) options.last() else options.first()
    }

    fun track(source: String, o: JsonObject, album: MusicItem? = null): MusicTrack? {
        val id = o.text("id") ?: return null
        val title = o.text("title", "name") ?: return null
        val seconds = o.number("duration") ?: o.number("durationMs")?.div(1000)
        return MusicTrack(
            source = source,
            id = id,
            title = title,
            artist = o.text("artist") ?: album?.subtitle.orEmpty(),
            album = o.text("album") ?: album?.takeIf { it.kind == MusicItemKind.ALBUM }?.title.orEmpty(),
            durationSec = seconds?.toInt()?.coerceAtLeast(0) ?: 0,
            artwork = o.text("artworkURL", "albumArtworkURL") ?: album?.artwork,
            isrc = o.text("isrc"),
            streamUrl = o.text("streamURL"),
        )
    }

    fun item(source: String, kind: MusicItemKind, o: JsonObject): MusicItem? {
        val id = o.text("id") ?: return null
        val title = o.text("title", "name") ?: return null
        return MusicItem(
            kind = kind, source = source, id = id, title = title,
            subtitle = o.text("artist", "creator") ?: o.text("year").orEmpty(),
            artwork = o.text("artworkURL"),
        )
    }

    fun kindOf(type: String?): MusicItemKind? = when (type?.lowercase()) {
        "album" -> MusicItemKind.ALBUM
        "artist" -> MusicItemKind.ARTIST
        "playlist" -> MusicItemKind.PLAYLIST
        else -> null
    }

    fun stream(addon: MusicAddon, o: JsonObject): MusicStream? {
        val url = o.text("url", "streamURL") ?: return null
        if (isEncrypted(o)) return null
        val transport = (o.text("manifest") ?: o.text("mediaType") ?: o.text("format")).orEmpty().lowercase()
        val mime = when {
            transport in setOf("hls", "m3u8", "application/x-mpegurl", "application/vnd.apple.mpegurl") -> "application/x-mpegURL"
            transport in setOf("dash", "mpd", "application/dash+xml") -> "application/dash+xml"
            else -> null
        }
        val headers = o.obj("headers")?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.let { k to it.content } }?.toMap().orEmpty()
        return MusicStream(
            url = url, mimeType = mime, headers = headers, sourceName = addon.name,
            quality = describeQuality(o), addonId = addon.source,
            lossless = isLossless(listOfNotNull(o.text("codec"), o.text("format"), describeQuality(o)).joinToString(" ")),
        )
    }

    private fun isEncrypted(o: JsonObject): Boolean {
        val value = o["encrypted"] as? JsonPrimitive ?: return false
        value.booleanOrNull?.let { return it }
        return value.content.lowercase() !in setOf("", "false", "none", "null", "0")
    }

    private val losslessWords = Regex("""\b(flac|alac|wav|aiff?|lossless|hi[- ]?res|master|dsd)\b""")
    private val lossyWords = Regex("""\b(mp3|aac|m4a|ogg|vorbis|opus|lossy|high|low|normal|standard|(32|48|64|96|128|160|192|256|320)\s*k?(bps)?)\b""")

    internal fun isLossless(description: String): Boolean? {
        val text = description.lowercase().replace('_', ' ')
        return if (losslessWords.containsMatchIn(text)) true else if (lossyWords.containsMatchIn(text)) false else null
    }

    internal fun describeQuality(o: JsonObject): String {
        o.text("quality", "streamQuality", "audioQuality")?.let { return it }
        val rate = o.number("sampleRate")?.let { if (it < 1000) it else it / 1000 }
        val bitrate = o.number("bitrate")?.let { if (it > 3000) it / 1000 else it }
        return listOfNotNull(
            o.text("codec", "format")?.uppercase(),
            o.number("bitDepth")?.let { "${it.toInt()}-bit" },
            rate?.let { "${if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()} kHz" },
            bitrate?.let { "${it.toInt()} kbps" },
        ).joinToString(" · ")
    }

    const val ONLY_BITCHORD = "This addon only works inside the BitChord app, so Oboy TV can't use it."
}

internal class MusicAddonException(message: String, val status: Int? = 0, val retryAfterSec: Int? = null) : Exception(message)
