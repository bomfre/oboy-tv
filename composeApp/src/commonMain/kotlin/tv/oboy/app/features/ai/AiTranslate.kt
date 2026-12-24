package tv.oboy.app.features.ai

import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import tv.oboy.app.features.iptv.IptvHttp
import tv.oboy.app.features.iptv.iptvJson
import tv.oboy.app.features.servers.ServerStorage

/** AI services that can translate subtitles. Each uses the person's own key (or server); nothing is sent until one is set up. */
enum class AiService(val label: String, val defaultModel: String, val keyUrl: String?) {
    NONE("Off", "", null),
    GEMINI("Google Gemini", "gemini-2.5-flash", "https://aistudio.google.com/app/apikey"),
    OPENAI("OpenAI", "gpt-4o-mini", "https://platform.openai.com/api-keys"),
    CLAUDE("Anthropic Claude", "claude-opus-5-5", "https://platform.claude.com/settings/keys"),
    GROQ("Groq", "llama-3.3-70b-versatile", "https://console.groq.com/keys"),
    DEEPSEEK("DeepSeek", "deepseek-chat", "https://platform.deepseek.com/api_keys"),
    OPENROUTER("OpenRouter", "openai/gpt-4o-mini", "https://openrouter.ai/keys"),
    CUSTOM("Other (OpenAI-compatible)", "", null),
    LIBRE("LibreTranslate server", "", null),
}

@Serializable
data class AiSettings(
    val service: AiService = AiService.NONE,
    val apiKey: String = "",
    val model: String = "",
    /** LibreTranslate server, or the base address of an OpenAI-compatible service. */
    val serverUrl: String = "",
    val targetLanguage: String = "English",
) {
    val ready: Boolean
        get() = when (service) {
            AiService.NONE -> false
            AiService.LIBRE -> serverUrl.isNotBlank()
            AiService.CUSTOM -> serverUrl.isNotBlank() && model.isNotBlank()
            else -> apiKey.isNotBlank()
        }
    val modelOrDefault: String get() = model.trim().ifEmpty { service.defaultModel }
}

object AiTranslate {
    private const val PREFS = "ai.settings"

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AiSettings> = _settings.asStateFlow()

    private fun load(): AiSettings =
        ServerStorage.read(PREFS)?.let { runCatching { iptvJson.decodeFromString(AiSettings.serializer(), it) }.getOrNull() } ?: AiSettings()

    fun reload() { _settings.value = load() }

    fun save(s: AiSettings) {
        _settings.value = s
        ServerStorage.write(PREFS, iptvJson.encodeToString(AiSettings.serializer(), s))
    }

    /** Translates a short sentence, to check the setup. */
    suspend fun test(s: AiSettings = _settings.value): String =
        translateLines(listOf("Good evening, and welcome to the match."), s).first()

    /** Translates [lines] into the target language, keeping their order and count. */
    suspend fun translateLines(lines: List<String>, s: AiSettings = _settings.value, kind: String = "subtitle line"): List<String> {
        if (lines.isEmpty()) return emptyList()
        check(s.ready) { "Set up AI translation in Settings > Integrations first." }
        if (s.service == AiService.LIBRE) return lines.map { libre(it, s) }
        val input = buildJsonArray { lines.forEach { add(it) } }.toString()
        val prompt = "Translate each $kind in this JSON array into ${s.targetLanguage}. Keep line breaks (\\n), " +
            "names, numbers and tags such as <i> as they are. Answer with only a JSON array of ${lines.size} strings, " +
            "in the same order, one for each line.\n$input"
        val answer = ask(prompt, s)
        val start = answer.indexOf('[')
        val end = answer.lastIndexOf(']')
        if (start < 0 || end <= start) error("The AI service gave no list back.")
        val out = iptvJson.parseToJsonElement(answer.substring(start, end + 1)).jsonArray.map { it.jsonPrimitive.contentOrNull.orEmpty() }
        if (out.size != lines.size) error("The translation came back with ${out.size} lines instead of ${lines.size}.")
        return out
    }

    private suspend fun post(url: String, headers: Map<String, String>, body: JsonObject): JsonElement {
        val r = IptvHttp.client.post(url) {
            headers.forEach { (k, v) -> header(k, v) }
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val text = r.bodyAsText()
        if (r.status.value >= 400) {
            val msg = runCatching {
                val j = iptvJson.parseToJsonElement(text)
                val e = (j as? JsonObject)?.get("error")
                ((e as? JsonObject)?.get("message") ?: e)?.let { (it as? JsonPrimitive)?.contentOrNull ?: it.toString() }
            }.getOrNull() ?: text.take(200)
            error("${r.status.value}: $msg")
        }
        return iptvJson.parseToJsonElement(text)
    }

    private suspend fun ask(prompt: String, s: AiSettings): String = when (s.service) {
        AiService.GEMINI -> {
            val r = post(
                "https://generativelanguage.googleapis.com/v1beta/models/${s.modelOrDefault}:generateContent",
                mapOf("x-goog-api-key" to s.apiKey.trim()),
                buildJsonObject {
                    putJsonArray("contents") { addJsonObject { putJsonArray("parts") { addJsonObject { put("text", prompt) } } } }
                    putJsonObject("generationConfig") { put("responseMimeType", "application/json") }
                },
            )
            r.jsonObject["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }.orEmpty()
        }
        AiService.CLAUDE -> {
            val r = post(
                "https://api.anthropic.com/v1/messages",
                mapOf(
                    "x-api-key" to s.apiKey.trim(),
                    "anthropic-version" to "2026-10-21",
                    "anthropic-beta" to "server-side-fallback-2026-07-01",
                ),
                buildJsonObject {
                    put("model", s.modelOrDefault)
                    put("max_tokens", 16000)
                    putJsonObject("output_config") { put("effort", "low") }
                    put("fallbacks", "default")
                    putJsonArray("messages") { addJsonObject { put("role", "user"); put("content", prompt) } }
                },
            ).jsonObject
            if (r["stop_reason"]?.jsonPrimitive?.contentOrNull == "refusal") error("Claude declined this translation.")
            (r["content"] as? JsonArray).orEmpty()
                .filter { it.jsonObject["type"]?.jsonPrimitive?.contentOrNull == "text" }
                .joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
        }
        AiService.NONE, AiService.LIBRE -> error("Set up AI translation in Settings > Integrations first.")
        else -> {
            val base = when (s.service) {
                AiService.OPENAI -> "https://api.openai.com/v1"
                AiService.GROQ -> "https://api.groq.com/openai/v1"
                AiService.DEEPSEEK -> "https://api.deepseek.com/v1"
                AiService.OPENROUTER -> "https://openrouter.ai/api/v1"
                else -> s.serverUrl.trim().trimEnd('/')
            }
            val headers = if (s.apiKey.isNotBlank()) mapOf("Authorization" to "Bearer ${s.apiKey.trim()}") else emptyMap()
            val r = post("$base/chat/completions", headers, buildJsonObject {
                put("model", s.modelOrDefault)
                putJsonArray("messages") { addJsonObject { put("role", "user"); put("content", prompt) } }
            })
            r.jsonObject["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")
                ?.jsonPrimitive?.contentOrNull.orEmpty()
        }
    }

    private suspend fun libre(text: String, s: AiSettings): String {
        val r = post("${s.serverUrl.trim().trimEnd('/')}/translate", emptyMap(), buildJsonObject {
            put("q", text)
            put("source", "auto")
            put("target", isoFor(s.targetLanguage))
            put("format", "text")
            if (s.apiKey.isNotBlank()) put("api_key", s.apiKey.trim())
        })
        return r.jsonObject["translatedText"]?.jsonPrimitive?.contentOrNull ?: text
    }

    private fun isoFor(language: String): String {
        val l = language.trim().lowercase()
        if (l.length in 2..3 && l.all { it.isLetter() }) return l
        return mapOf(
            "english" to "en", "amharic" to "am", "arabic" to "ar", "french" to "fr", "spanish" to "es", "german" to "de",
            "italian" to "it", "portuguese" to "pt", "russian" to "ru", "turkish" to "tr", "chinese" to "zh", "japanese" to "ja",
            "korean" to "ko", "hindi" to "hi", "dutch" to "nl", "swahili" to "sw", "somali" to "so", "tigrinya" to "ti",
            "oromo" to "om", "persian" to "fa", "urdu" to "ur", "greek" to "el", "polish" to "pl", "swedish" to "sv",
        )[l] ?: "en"
    }

    // ------------------------------------------------------------ subtitles

    private val timing = Regex("""^\s*\d{1,2}:\d{2}(:\d{2})?[.,]\d{1,3}\s*-->""")

    /**
     * Translates an SRT or WebVTT file's text, keeping every number and timing line. Works in batches so
     * long films fit; [onProgress] gets the share done, 0 to 1.
     */
    suspend fun translateSubtitle(text: String, onProgress: (Float) -> Unit = {}): String {
        val lines = text.replace("\r\n", "\n").split('\n')
        // Group each cue's text lines into one entry so the AI sees whole sentences.
        val blocks = mutableListOf<IntRange>()
        var i = 0
        while (i < lines.size) {
            if (timing.containsMatchIn(lines[i])) {
                val start = i + 1
                var end = start
                while (end < lines.size && lines[end].isNotBlank()) end++
                if (end > start) blocks += start until end
                i = end
            } else {
                i++
            }
        }
        if (blocks.isEmpty()) error("This subtitle file has no timed lines to translate.")
        val texts = blocks.map { r -> r.joinToString("\n") { lines[it] } }
        val out = arrayOfNulls<String>(texts.size)
        val batch = if (_settings.value.service == AiService.LIBRE) 1 else 60
        var done = 0
        for (chunk in texts.indices.chunked(batch)) {
            val translated = runCatching { translateLines(chunk.map { texts[it] }) }
                .recoverCatching { if (chunk.size > 1) chunk.chunked(15).flatMap { c -> translateLines(c.map { texts[it] }) } else throw it }
                .getOrThrow()
            chunk.forEachIndexed { k, idx -> out[idx] = translated[k] }
            done += chunk.size
            onProgress(done.toFloat() / texts.size)
        }
        // Rebuild the file with the translated text in place of the original lines.
        val result = StringBuilder()
        var b = 0
        i = 0
        while (i < lines.size) {
            val block = blocks.getOrNull(b)
            if (block != null && i == block.first) {
                result.append(out[b] ?: texts[b]).append('\n')
                i = block.last + 1
                b++
            } else {
                result.append(lines[i]).append('\n')
                i++
            }
        }
        return result.toString()
    }
}
