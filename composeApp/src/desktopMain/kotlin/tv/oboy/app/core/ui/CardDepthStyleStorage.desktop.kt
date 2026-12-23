package tv.oboy.app.core.ui

import tv.oboy.app.desktop.Context
import tv.oboy.app.desktop.SharedPreferences
import tv.oboy.app.core.storage.ProfileScopedKey

internal actual object CardDepthStyleStorage {
    private const val preferencesName = "oboy_card_depth_style"
    private const val payloadKey = "card_depth_style_payload"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual fun loadPayload(): String? =
        preferences?.getString(ProfileScopedKey.of(payloadKey), null)

    actual fun savePayload(payload: String) {
        preferences
            ?.edit()
            ?.putString(ProfileScopedKey.of(payloadKey), payload)
            ?.apply()
    }
}
