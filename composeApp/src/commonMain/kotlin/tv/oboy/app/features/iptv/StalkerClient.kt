package tv.oboy.app.features.iptv

import tv.oboy.app.features.profiles.ProfilePinCrypto
import tv.oboy.app.features.servers.ServerException
import tv.oboy.app.features.servers.ServerFailure
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

internal const val MAG_USER_AGENT =
    "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3"

/** "00 1a 79 ab cd ef", "00-1A-79-AB-CD-EF" or "001A79ABCDEF" → "00:1A:79:AB:CD:EF"; null if not a MAC address. */
internal fun normalizeMac(input: String): String? {
    val hex = input.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }
    if (hex.length != 12) return null
    return hex.chunked(2).joinToString(":")
}

/**
 * Stalker / Ministra portal ("MAC portal") client.
 *
 * Portals allow one session per MAC address: every handshake cancels the token before it. So this client signs in
 * once and every request waits for that one sign-in ([loginMutex]); a request that fails because its token expired
 * signs in again only if nobody else has already done so. At most [PARALLEL] requests run at once, and failed
 * requests are retried with back-off instead of being silently skipped.
 */
internal class StalkerClient(portal: String, mac: String, userAgent: String? = null) {
    val portal: String = normalizeBaseUrl(portal) ?: portal
    val mac: String = normalizeMac(mac) ?: mac.trim().uppercase()
    private val userAgent = userAgent?.takeIf { it.isNotBlank() } ?: MAG_USER_AGENT

    private val loginMutex = Mutex()
    private val permits = Semaphore(PARALLEL)
    private var endpoint: String? = null
    private var token: String? = null
    private var tokenEpoch = 0

    private val deviceId by lazy { ProfilePinCrypto.sha256Hex(this.mac).uppercase() }
    private val serial by lazy { deviceId.take(13) }

    private fun headers(tok: String?): Map<String, String> = buildMap {
        put("User-Agent", userAgent)
        put("X-User-Agent", "Model: MAG250; Link: WiFi")
        put("Accept", "*/*")
        put("Referer", if (portal.endsWith("/")) portal else "$portal/")
        put("Cookie", "mac=${mac.encodeURLParameter()}; stb_lang=en; timezone=${"Europe/London".encodeURLParameter()}")
        if (tok != null) put("Authorization", "Bearer $tok")
    }

    private suspend fun call(ep: String, tok: String?, params: Map<String, String>): JsonElement {
        val url = buildString {
            append(ep).append(if ('?' in ep) '&' else '?')
            (params + ("JsHttpRequest" to "1-xml")).entries.joinTo(this, "&") { (k, v) -> "$k=${v.encodeURLParameter()}" }
        }
        val root = IptvHttp.getJson(url, headers(tok), attempts = 2)
        return root["js"] ?: JsonNull
    }

    /** Finds the portal's API, gets a token and registers the device. Only ever runs one at a time. */
    private suspend fun login(seenEpoch: Int) = loginMutex.withLock {
        if (tokenEpoch != seenEpoch && token != null) return@withLock // someone else already signed in again
        var lastError: Exception? = null
        for (ep in endpoint?.let(::listOf) ?: endpointCandidates(portal)) {
            try {
                val hs = call(ep, null, mapOf("type" to "stb", "action" to "handshake", "token" to "", "prehash" to "0"))
                val tok = hs["token"].str() ?: continue
                val profile = call(
                    ep, tok,
                    mapOf(
                        "type" to "stb", "action" to "get_profile", "hd" to "1",
                        "ver" to "ImageDescription: 0.2.18-r23-250; ImageDate: Thu Sep 13 11:31:16 EEST 2018; PORTAL version: 5.6.2; API Version: JS API version: 343; STB API version: 146; Player Engine version: 0x58c",
                        "num_banks" to "2", "sn" to serial, "stb_type" to "MAG250", "client_type" to "STB",
                        "image_version" to "218", "video_out" to "hdmi", "device_id" to deviceId, "device_id2" to deviceId,
                        "signature" to "", "auth_second_step" to "1", "hw_version" to "1.7-BD-00",
                        "not_valid_token" to "0", "api_signature" to "262",
                    ),
                )
                profile["block_msg"].str()?.let { throw ServerException(ServerFailure.FORBIDDEN, it) }
                if (profile["status"].int() == 2) throw ServerException(ServerFailure.AUTH_REQUIRED, "The portal doesn't accept this MAC address.")
                endpoint = ep
                token = tok
                tokenEpoch++
                return@withLock
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerException) {
                if (e.failure == ServerFailure.FORBIDDEN || e.failure == ServerFailure.AUTH_REQUIRED) throw e
                lastError = e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw ServerException(
            if (lastError == null) ServerFailure.NOT_FOUND else ServerFailure.UNREACHABLE,
            lastError?.message ?: "This doesn't look like a Stalker portal. Check the portal address.",
        )
    }

    suspend fun signIn() = login(-1)

    /** Calls the API, signing in first if needed and again once if the session has expired, retrying failures. */
    suspend fun get(params: Map<String, String>): JsonElement = permits.withPermit {
        var attempt = 0
        while (true) {
            val epoch = tokenEpoch
            if (token == null) login(epoch)
            try {
                val js = call(endpoint!!, token, params)
                // An expired token comes back as an empty answer or a JSON "false"/"Authorization failed".
                if (js !is JsonNull && js.str() != "false") return@withPermit js
                if (attempt >= 1) return@withPermit js
                login(epoch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerException) {
                if (e.failure == ServerFailure.FORBIDDEN && attempt >= 1) throw e
                if (attempt >= 2) throw e
                if (e.failure == ServerFailure.AUTH_REQUIRED || e.failure == ServerFailure.FORBIDDEN) login(epoch)
                else delay(800L * (attempt + 1))
            }
            attempt++
        }
        @Suppress("UNREACHABLE_CODE") JsonNull
    }

    suspend fun categories(type: String): List<JsonObject> {
        val js = get(mapOf("type" to type, "action" to if (type == "itv") "get_genres" else "get_categories"))
        return js.objects().filter { it["id"].str() != "*" }
    }

    suspend fun allChannels(): List<JsonObject> {
        val js = get(mapOf("type" to "itv", "action" to "get_all_channels"))
        return (js["data"] ?: js).objects()
    }

    /** One page of a film or series category; portals page these 10 to 20 at a time. */
    suspend fun page(type: String, category: String, page: Int, search: String? = null, movieId: String? = null): PortalPage {
        val js = get(
            buildMap {
                put("type", type); put("action", "get_ordered_list"); put("p", "$page"); put("sortby", "added")
                if (movieId != null) {
                    put("movie_id", movieId); put("season_id", "0"); put("episode_id", "0")
                } else {
                    put("category", category); put("genre", category)
                }
                if (search != null) put("search", search)
            },
        )
        val data = js["data"].objects()
        return PortalPage(
            items = data,
            total = js["total_items"].int() ?: data.size,
            perPage = js["max_page_items"].int()?.takeIf { it > 0 } ?: data.size.coerceAtLeast(1),
        )
    }

    suspend fun seasonEpisodes(type: String, movieId: String, seasonId: String): List<JsonObject> {
        val js = get(
            mapOf(
                "type" to type, "action" to "get_ordered_list", "movie_id" to movieId,
                "season_id" to seasonId, "episode_id" to "0", "p" to "1",
            ),
        )
        return js["data"].objects()
    }

    suspend fun epg(hours: Int = 24): Map<String, List<JsonObject>> {
        val js = get(mapOf("type" to "itv", "action" to "get_epg_info", "period" to "$hours"))
        val data = js["data"] as? JsonObject ?: return emptyMap()
        return data.mapValues { (_, v) -> v.objects() }
    }

    /** Exchanges a portal "cmd" for a link that plays now (portal links expire). */
    suspend fun createLink(type: String, cmd: String, series: Int? = null): String {
        val js = get(
            buildMap {
                put("type", if (type == "itv") "itv" else "vod"); put("action", "create_link"); put("cmd", cmd)
                if (series != null) put("series", "$series")
                put("forced_storage", "undefined"); put("disable_ad", "0"); put("download", "0")
            },
        )
        return cleanCmd(js["cmd"].str() ?: cmd)
    }

    fun playbackHeaders(): Map<String, String> = mapOf("User-Agent" to userAgent)

    companion object {
        const val PARALLEL = 3

        fun cleanCmd(cmd: String): String {
            val parts = cmd.trim().split(Regex("\\s+"))
            return parts.lastOrNull { "://" in it } ?: parts.last()
        }

        fun endpointCandidates(portal: String): List<String> {
            val p = normalizeBaseUrl(portal) ?: return emptyList()
            val scheme = p.substringBefore("://")
            val rest = p.substringAfter("://")
            val origin = "$scheme://${rest.substringBefore('/')}"
            var path = rest.substringAfter('/', "").substringBefore('?').let { if (it.isEmpty()) "" else "/$it" }
            if (path.endsWith(".php")) return listOf(p)
            path = path.replace(Regex("/c(/.*)?$"), "").trimEnd('/')
            val out = LinkedHashSet<String>()
            if ("stalker_portal" in path) {
                out += "$origin$path/server/load.php"
            } else {
                if (path.isNotEmpty()) {
                    out += "$origin$path/server/load.php"; out += "$origin$path/portal.php"
                }
                out += "$origin/portal.php"; out += "$origin/server/load.php"; out += "$origin/stalker_portal/server/load.php"
            }
            return out.toList()
        }
    }
}

internal data class PortalPage(val items: List<JsonObject>, val total: Int, val perPage: Int) {
    val pages: Int get() = if (perPage <= 0) 1 else (total + perPage - 1) / perPage
}
