package tv.oboy.app.features.profiles

import tv.oboy.app.desktop.Context
import tv.oboy.app.desktop.SharedPreferences

actual object ProfileStorage {
    private const val preferencesName = "oboy_profile_cache"
    private const val payloadKey = "profile_payload"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual fun loadPayload(): String? =
        preferences?.getString(payloadKey, null)

    actual fun savePayload(payload: String) {
        preferences
            ?.edit()
            ?.putString(payloadKey, payload)
            ?.apply()
    }
}