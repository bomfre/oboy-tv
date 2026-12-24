package tv.oboy.app.features.iptv

import tv.oboy.app.core.platform.OboyFiles

internal actual fun gunzipOrNull(bytes: ByteArray): ByteArray? = runCatching { OboyFiles.gunzip(bytes) }.getOrNull()
