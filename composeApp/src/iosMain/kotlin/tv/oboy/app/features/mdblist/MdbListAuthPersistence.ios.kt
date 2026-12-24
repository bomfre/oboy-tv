package tv.oboy.app.features.mdblist

import tv.oboy.app.core.storage.KeychainStore

internal actual object PlatformMdbListAuthPersistence : MdbListAuthPersistence {
    private val store = KeychainStore("tv.oboy.media.mdblist")

    actual override fun read(profileId: Int): String? = store.read(key(profileId))
    actual override fun write(profileId: Int, value: String?) = store.write(key(profileId), value)
    actual override fun clear() = store.clear()

    private fun key(profileId: Int) = "profile.$profileId"
}
