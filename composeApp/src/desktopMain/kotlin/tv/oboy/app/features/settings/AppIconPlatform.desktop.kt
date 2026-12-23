package tv.oboy.app.features.settings

import tv.oboy.app.desktop.DesktopContext

internal actual object AppIconPlatform {
    actual val requiresCloseConfirmation: Boolean = false
    private val prefs get() = DesktopContext.getSharedPreferences("oboy_app_icon")
    actual fun loadSelectedIconKey(): String? = prefs.getString("selected_app_icon", null)
    actual fun saveSelectedIconKey(key: String) { prefs.edit().putString("selected_app_icon", key).apply() }
    actual fun currentIconName(): String? = null
    actual suspend fun activateIcon(name: String?): Boolean = false
}
