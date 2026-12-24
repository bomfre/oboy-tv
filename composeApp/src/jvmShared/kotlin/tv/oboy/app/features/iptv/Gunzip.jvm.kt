package tv.oboy.app.features.iptv

internal actual fun gunzipOrNull(bytes: ByteArray): ByteArray? = runCatching {
    java.util.zip.GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
}.getOrNull()
