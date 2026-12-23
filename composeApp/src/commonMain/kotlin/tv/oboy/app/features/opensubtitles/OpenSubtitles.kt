package tv.oboy.app.features.opensubtitles

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import tv.oboy.app.core.platform.OboyFiles
import tv.oboy.app.features.iptv.IptvHttp
import tv.oboy.app.features.iptv.get
import tv.oboy.app.features.iptv.iptvJson
import tv.oboy.app.features.iptv.objects
import tv.oboy.app.features.iptv.str
import tv.oboy.app.features.servers.ServerStorage

/** The person's own OpenSubtitles.com details. The app ships with no key of its own. */
@Serializable
data class OpenSubtitlesSettings(
    val apiKey: String = "",
    val username: String = "",
    val password: String = "",
    /** ISO 639-1 codes, most wanted first. */
    val languages: List<String> = listOf("en"),
)

data class SubtitleResult(
    val id: String,
    val name: String,
    val language: String,
    val downloads: Int,
    val hearingImpaired: Boolean,
    /** opensubtitles.com file id; null for keyless results. */
    val fileId: Long? = null,
    /** Keyless results link straight to a gzip'd file. */
    val directLink: String? = null,
    val format: String = "srt",
)

/**
 * OpenSubtitles search and download. With an API key it uses opensubtitles.com (and signs in when
 * a user name and password are given, for a bigger daily limit); without one it falls back to the
 * older keyless opensubtitles.org search that players such as VLC have used.
 */
object OpenSubtitles {
    private const val PREFS = "opensubtitles.settings"
    private const val USER_AGENT = "OboyTV v1.0"
    private const val DEFAULT_BASE = "https://api.opensubtitles.com/api/v1"

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<OpenSubtitlesSettings> = _settings.asStateFlow()

    private var token: String? = null
    private var base = DEFAULT_BASE

    private fun load(): OpenSubtitlesSettings =
        ServerStorage.read(PREFS)?.let { runCatching { iptvJson.decodeFromString(OpenSubtitlesSettings.serializer(), it) }.getOrNull() }
            ?: OpenSubtitlesSettings()

    fun reload() { _settings.value = load(); token = null; base = DEFAULT_BASE }

    fun save(settings: OpenSubtitlesSettings) {
        _settings.value = settings.copy(apiKey = settings.apiKey.trim(), username = settings.username.trim())
        ServerStorage.write(PREFS, iptvJson.encodeToString(OpenSubtitlesSettings.serializer(), _settings.value))
        token = null
        base = DEFAULT_BASE
    }

    val hasKey: Boolean get() = _settings.value.apiKey.isNotBlank()

    private fun io.ktor.client.request.HttpRequestBuilder.comHeaders() {
        header("Api-Key", _settings.value.apiKey)
        header("User-Agent", USER_AGENT)
        header("Accept", "application/json")
        token?.let { header("Authorization", "Bearer $it") }
    }

    /** Signs in when a user name and password are saved. Returns the account's level text, if any. */
    private suspend fun login(): String? {
        val s = _settings.value
        if (token != null || s.username.isBlank() || s.password.isBlank()) return null
        val r = IptvHttp.client.post("$DEFAULT_BASE/login") {
            comHeaders()
            contentType(ContentType.Application.Json)
            setBody(iptvJson.encodeToString(JsonObject.serializer(), buildJsonObject {
                put("username", s.username); put("password", s.password)
            }))
        }
        val body = r.bodyAsText()
        when (r.status.value) {
            200 -> Unit
            401 -> error("OpenSubtitles didn't accept the user name or password.")
            403 -> error("OpenSubtitles didn't accept the API key.")
            else -> error("OpenSubtitles sign-in failed (HTTP ${r.status.value}).")
        }
        val j = iptvJson.parseToJsonElement(body)
        token = j["token"].str()
        j["base_url"].str()?.takeIf { it.isNotBlank() }?.let { base = "https://$it/api/v1" }
        return j["user"]["level"].str()
    }

    /** Checks the saved key (and sign-in) and says what works. */
    suspend fun test(): Result<String> = runCatching {
        if (!hasKey) {
            val found = searchKeyless("inception", null, null, listOf("en"))
            return@runCatching "OpenSubtitles works without a key (${found.size} results for a test film)." +
                if (_settings.value.username.isNotBlank()) " Your account is sent with each search and download." else ""
        }
        token = null
        val level = login()
        val r = IptvHttp.client.get("$base/infos/user") { comHeaders() }
        if (r.status.value == 401 || r.status.value == 403) {
            if (token == null) {
                // Without a sign-in the user endpoint is closed; a search proves the key instead.
                search("big buck bunny", null, null)
                return@runCatching "API key works. Sign in for a bigger daily download limit."
            }
            error("OpenSubtitles didn't accept the API key.")
        }
        val j = iptvJson.parseToJsonElement(r.bodyAsText())["data"]
        val left = j["remaining_downloads"].str()
        val allowed = j["allowed_downloads"].str()
        buildString {
            append("Signed in")
            (level ?: j["level"].str())?.let { append(" ($it)") }
            if (left != null) append(". Downloads left today: $left")
            if (allowed != null) append(" of $allowed")
            append(".")
        }
    }

    /**
     * Subtitles for [title] (a film, or a show with [season] and [episode]) in the saved languages,
     * most downloaded first. [imdbId] narrows the search when known.
     */
    suspend fun search(
        title: String,
        season: Int?,
        episode: Int?,
        imdbId: String? = null,
        languages: List<String> = _settings.value.languages,
    ): List<SubtitleResult> {
        val (query, s, e) = splitEpisode(title, season, episode)
        if (!hasKey) return searchKeyless(query, s, e, languages, imdbId)
        return runCatching { searchCom(query, s, e, imdbId, languages) }
            .recoverCatching { first ->
                runCatching { searchKeyless(query, s, e, languages, imdbId) }.getOrElse { throw first }
            }.getOrThrow()
    }

    private fun splitEpisode(title: String, season: Int?, episode: Int?): Triple<String, Int?, Int?> {
        val m = Regex("""^(.*?)\s*S(\d{1,2})\s*E(\d{1,3})""", RegexOption.IGNORE_CASE).find(title)
        if (m != null && season == null) return Triple(m.groupValues[1].trim(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        return Triple(title.trim(), season, episode)
    }

    private suspend fun searchCom(query: String, season: Int?, episode: Int?, imdbId: String?, languages: List<String>): List<SubtitleResult> {
        login()
        val params = buildList {
            val imdb = imdbId?.removePrefix("tt")?.trimStart('0')?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            if (episode != null) add("episode_number" to "$episode")
            if (imdb != null) add((if (season != null) "parent_imdb_id" else "imdb_id") to imdb)
            if (languages.isNotEmpty()) add("languages" to languages.map { it.lowercase() }.distinct().sorted().joinToString(","))
            if (imdb == null) add("query" to query.lowercase())
            if (season != null) add("season_number" to "$season")
        }.sortedBy { it.first }
        val url = "$base/subtitles?" + params.joinToString("&") { (k, v) -> "$k=${v.encodeURLParameter()}" }
        val r = IptvHttp.client.get(url) { comHeaders() }
        if (r.status.value == 401 || r.status.value == 403) error("OpenSubtitles didn't accept the API key.")
        if (r.status.value != 200) error("OpenSubtitles search failed (HTTP ${r.status.value}).")
        val out = mutableListOf<SubtitleResult>()
        for (d in iptvJson.parseToJsonElement(r.bodyAsText())["data"].objects()) {
            val a = d["attributes"]
            val f = a["files"].objects().firstOrNull() ?: continue
            val fileId = f["file_id"].str()?.toLongOrNull() ?: continue
            out += SubtitleResult(
                id = "com:$fileId",
                name = a["release"].str() ?: f["file_name"].str() ?: "Subtitle",
                language = a["language"].str() ?: "",
                downloads = a["download_count"].str()?.toIntOrNull() ?: 0,
                hearingImpaired = a["hearing_impaired"].str() == "true",
                fileId = fileId,
                format = a["format"].str() ?: "srt",
            )
        }
        return out.sortedByDescending { it.downloads }
    }

    private val iso3 = mapOf(
        "en" to "eng", "ar" to "ara", "am" to "amh", "fr" to "fre", "de" to "ger", "es" to "spa", "it" to "ita",
        "pt" to "por", "nl" to "dut", "tr" to "tur", "ru" to "rus", "pl" to "pol", "sv" to "swe", "el" to "ell",
        "he" to "heb", "hi" to "hin", "zh" to "chi", "ja" to "jpn", "ko" to "kor", "fa" to "per", "ro" to "rum",
        "hu" to "hun", "cs" to "cze", "da" to "dan", "fi" to "fin", "no" to "nor", "uk" to "ukr", "vi" to "vie",
        "th" to "tha", "id" to "ind", "ms" to "may", "hr" to "hrv", "sr" to "scc", "bn" to "ben", "ur" to "urd",
        "so" to "som", "sw" to "swa", "ti" to "tir", "om" to "orm",
    )

    private suspend fun searchKeyless(
        query: String,
        season: Int?,
        episode: Int?,
        languages: List<String>,
        imdbId: String? = null,
    ): List<SubtitleResult> {
        val langs = languages.mapNotNull { iso3[it.lowercase()] }.distinct().joinToString(",")
        val imdb = imdbId?.removePrefix("tt")?.trimStart('0')?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        var path = if (imdb != null && season != null && episode != null) {
            "episode-$episode/imdbid-$imdb/season-$season"
        } else if (imdb != null) {
            "imdbid-$imdb"
        } else if (season != null && episode != null) {
            "episode-$episode/query-${query.lowercase().encodeURLPathPart()}/season-$season"
        } else {
            "query-${query.lowercase().encodeURLPathPart()}"
        }
        if (langs.isNotEmpty()) path += "/sublanguageid-$langs"
        val r = IptvHttp.client.get("https://rest.opensubtitles.org/search/$path") {
            header("X-User-Agent", "TemporaryUserAgent")
            header("User-Agent", "TemporaryUserAgent")
            header("Accept", "application/json")
            basicAuth()?.let { header("Authorization", it) }
        }
        if (r.status.value == 200 && imdb != null && r.bodyAsText().trim() == "[]" && query.isNotBlank()) {
            // Some IPTV titles carry the wrong id; the name finds them instead.
            return searchKeyless(query, season, episode, languages, null)
        }
        if (r.status.value != 200) error("Online subtitle search failed (HTTP ${r.status.value}).")
        val data = iptvJson.parseToJsonElement(r.bodyAsText()) as? JsonArray ?: return emptyList()
        return data.objects().mapNotNull { d ->
            val link = d["SubDownloadLink"].str() ?: return@mapNotNull null
            SubtitleResult(
                id = "org:${d["IDSubtitleFile"].str() ?: link}",
                name = d["MovieReleaseName"].str() ?: d["SubFileName"].str() ?: "Subtitle",
                language = d["ISO639"].str() ?: d["SubLanguageID"].str() ?: "",
                downloads = d["SubDownloadsCnt"].str()?.toIntOrNull() ?: 0,
                hearingImpaired = d["SubHearingImpaired"].str() == "1",
                directLink = link,
                format = d["SubFormat"].str() ?: "srt",
            )
        }.sortedByDescending { it.downloads }
    }

    /** The account, sent with keyless requests so downloads count against it. */
    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    private fun basicAuth(): String? {
        val s = _settings.value
        if (s.username.isBlank() || s.password.isBlank()) return null
        return "Basic " + kotlin.io.encoding.Base64.encode("${s.username}:${s.password}".encodeToByteArray())
    }

    /** A link or file the player can load for [result]. */
    suspend fun fetch(result: SubtitleResult): String {
        val bytes = download(result)
        return OboyFiles.writeCacheFile("sub_${result.id.substringAfter(':')}.${result.format}", bytes)
    }

    /** Downloads the subtitle, translates it with the AI service set up in Integrations, and saves it. */
    suspend fun fetchTranslated(result: SubtitleResult, onProgress: (Float) -> Unit = {}): String {
        val bytes = download(result)
        val text = bytes.decodeToString()
        val translated = tv.oboy.app.features.ai.AiTranslate.translateSubtitle(text, onProgress)
        val lang = tv.oboy.app.features.ai.AiTranslate.settings.value.targetLanguage.filter { it.isLetter() }.take(12)
        return OboyFiles.writeCacheFile("sub_${result.id.substringAfter(':')}_ai_$lang.${result.format}", translated.encodeToByteArray())
    }

    private suspend fun download(result: SubtitleResult): ByteArray {
        val direct = result.directLink
        if (direct != null) {
            val r = IptvHttp.client.get(direct) {
                header("User-Agent", "TemporaryUserAgent")
                basicAuth()?.let { header("Authorization", it) }
            }
            if (r.status.value != 200) error("Subtitle download failed (HTTP ${r.status.value}).")
            return OboyFiles.gunzip(r.readRawBytes())
        }
        val fileId = result.fileId ?: error("This subtitle has no file.")
        login()
        val r = IptvHttp.client.post("$base/download") {
            comHeaders()
            contentType(ContentType.Application.Json)
            setBody("""{"file_id":$fileId}""")
        }
        when (r.status.value) {
            200 -> Unit
            401, 403 -> error("OpenSubtitles didn't accept the API key.")
            406, 429 -> error("Today's OpenSubtitles download limit is used up. Sign in for more.")
            else -> error("OpenSubtitles download failed (HTTP ${r.status.value}).")
        }
        val link = iptvJson.parseToJsonElement(r.bodyAsText())["link"].str() ?: error("OpenSubtitles gave no link.")
        // Saved locally so the player doesn't depend on a link that expires.
        val file = IptvHttp.client.get(link)
        if (file.status.value != 200) error("OpenSubtitles download failed (HTTP ${file.status.value}).")
        return OboyFiles.gunzip(file.readRawBytes())
    }
}
