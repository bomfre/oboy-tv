package tv.oboy.app.features.music

import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal val musicJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

internal fun JsonObject.text(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
    (this[key] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
}

internal fun JsonObject.number(key: String): Double? = text(key)?.toDoubleOrNull()

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.list(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

/** The words of a list such as `resources`, whether they are plain or `{ "name": … }` objects. */
internal fun JsonElement?.names(): List<String> = (this as? JsonArray).orEmpty().mapNotNull { entry ->
    when (entry) {
        is JsonPrimitive -> entry.content
        is JsonObject -> entry.text("name")
        else -> null
    }
}

/** `1`, `true`, `"yes"`: addons write their switches in different ways. */
internal fun JsonObject.flag(key: String): Boolean = text(key)?.lowercase() in setOf("1", "true", "yes", "on")

/** [base] with [segments] added to its path, keeping any query it already has. */
internal fun musicUrl(base: String, segments: List<String>, params: Map<String, String> = emptyMap()): String {
    val path = base.substringBefore('?').trimEnd('/')
    val ownQuery = base.substringAfter('?', "")
    val query = buildList {
        if (ownQuery.isNotEmpty()) add(ownQuery)
        params.forEach { (key, value) -> add("${key.encodeURLParameter()}=${value.encodeURLParameter()}") }
    }.joinToString("&")
    val full = segments.fold(path) { url, segment -> "$url/${segment.encodeURLPathPart()}" }
    return if (query.isEmpty()) full else "$full?$query"
}
