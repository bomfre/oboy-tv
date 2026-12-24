package tv.oboy.app.features.profiles

import platform.Foundation.NSUserDefaults
import tv.oboy.app.core.platform.withCurrentAppFolder

actual object ProfileStorage {
    private const val payloadKey = "profile_payload"

    actual fun loadPayload(): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(payloadKey)?.withCurrentAppFolder()

    actual fun savePayload(payload: String) {
        NSUserDefaults.standardUserDefaults.setObject(payload, forKey = payloadKey)
    }
}