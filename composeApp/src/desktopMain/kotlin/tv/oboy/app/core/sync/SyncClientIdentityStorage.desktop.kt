package tv.oboy.app.core.sync

import tv.oboy.app.desktop.Context
import tv.oboy.app.desktop.SharedPreferences

actual object SyncClientIdentityStorage {
    private const val preferencesName = "oboy_sync_client_identity"
    private const val clientIdKey = "client_instance_id"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual fun loadClientId(): String? =
        preferences?.getString(clientIdKey, null)

    actual fun saveClientId(clientId: String) {
        preferences
            ?.edit()
            ?.putString(clientIdKey, clientId)
            ?.apply()
    }
}
