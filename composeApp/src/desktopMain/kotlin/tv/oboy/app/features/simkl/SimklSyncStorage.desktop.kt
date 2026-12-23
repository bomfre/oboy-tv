package tv.oboy.app.features.simkl

import tv.oboy.app.desktop.Context
import tv.oboy.app.desktop.SharedPreferences
import tv.oboy.app.core.storage.ProfileScopedKey

internal actual object SimklSyncStorage {
    private const val PREFERENCES_NAME = "oboy_simkl_sync"
    private const val PAYLOAD_KEY = "simkl_sync_snapshot"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }

    actual fun loadPayload(): String? =
        preferences?.getString(ProfileScopedKey.of(PAYLOAD_KEY), null)

    actual fun savePayload(payload: String) {
        preferences?.edit()?.putString(ProfileScopedKey.of(PAYLOAD_KEY), payload)?.apply()
    }

    actual fun removeProfile(profileId: Int) {
        preferences?.edit()
            ?.remove(ProfileScopedKey.of(PAYLOAD_KEY, profileId))
            ?.apply()
    }
}
