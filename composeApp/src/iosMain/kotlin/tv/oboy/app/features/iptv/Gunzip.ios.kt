package tv.oboy.app.features.iptv

/** Plain (not .gz) XMLTV links work on iPhone; .gz needs a decompressor that isn't wired up yet. */
internal actual fun gunzipOrNull(bytes: ByteArray): ByteArray? = null
