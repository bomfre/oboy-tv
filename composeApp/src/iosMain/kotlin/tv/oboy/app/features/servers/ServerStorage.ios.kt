package tv.oboy.app.features.servers

import tv.oboy.app.core.storage.KeychainStore

internal actual object ServerStorage {
    private val store = KeychainStore("tv.oboy.media.servers")

    actual fun read(key: String): String? = store.read(key)
    actual fun write(key: String, value: String?) = store.write(key, value)
    actual fun clear() = store.clear()
}
