package tv.oboy.app.features.iptv

import tv.oboy.app.core.network.createApiHttpClient
import tv.oboy.app.core.network.readBoundedResponseBody
import tv.oboy.app.features.servers.ServerException
import tv.oboy.app.features.servers.ServerFailure
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** IPTV playlists can be large: a whole live list in one answer. */
internal const val IPTV_RESPONSE_MAX_BYTES = 96 * 1024 * 1024

internal val iptvJson = Json { ignoreUnknownKeys = true; isLenient = true }

internal object IptvHttp {
    val client: HttpClient by lazy { createApiHttpClient() }

    /** GETs [url] as text, retrying network failures and server overload a few times with back-off. */
    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        attempts: Int = 3,
    ): String {
        var last: Exception? = null
        repeat(attempts) { attempt ->
            try {
                return client.prepareGet(url) {
                    headers.forEach { (k, v) -> header(k, v) }
                }.execute { response ->
                    val status = response.status.value
                    when {
                        status == 401 -> throw ServerException(ServerFailure.AUTH_REQUIRED)
                        status == 403 -> throw ServerException(ServerFailure.FORBIDDEN)
                        status == 404 -> throw ServerException(ServerFailure.NOT_FOUND)
                        status == 429 || status >= 500 -> throw RetryableHttp(status)
                        status !in 200..299 -> throw ServerException(ServerFailure.FAILED, "HTTP $status")
                    }
                    readBoundedResponseBody(response.bodyAsChannel(), response.contentLength(), IPTV_RESPONSE_MAX_BYTES)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerException) {
                throw e
            } catch (e: Exception) {
                last = e
                if (attempt < attempts - 1) delay(600L * (attempt + 1) * (attempt + 1))
            }
        }
        throw ServerException(ServerFailure.UNREACHABLE, last?.message)
    }

    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap(), attempts: Int = 3): JsonElement {
        val text = getText(url, headers, attempts).trim()
        if (text.isEmpty()) return JsonNull
        return runCatching { iptvJson.parseToJsonElement(text) }.getOrElse { JsonNull }
    }
}

private class RetryableHttp(status: Int) : Exception("HTTP $status")

// Lenient readers: IPTV servers send numbers as strings and strings as numbers.
internal fun JsonElement?.str(): String? = when (this) {
    is JsonPrimitive -> contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    else -> null
}

internal fun JsonElement?.int(): Int? = str()?.toDoubleOrNull()?.toInt()
internal fun JsonElement?.long(): Long? = str()?.toDoubleOrNull()?.toLong()
internal fun JsonElement?.double(): Double? = str()?.toDoubleOrNull()
internal fun JsonElement?.objects(): List<JsonObject> = when (this) {
    is JsonArray -> filterIsInstance<JsonObject>()
    is JsonObject -> values.filterIsInstance<JsonObject>()
    else -> emptyList()
}

internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

internal fun yearOf(text: String?): Int? =
    text?.let { Regex("(19|20)\\d{2}").find(it)?.value?.toIntOrNull() }
