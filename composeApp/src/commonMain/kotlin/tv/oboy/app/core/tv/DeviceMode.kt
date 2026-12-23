package tv.oboy.app.core.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.features.servers.ServerStorage

/** What kind of screen the app runs on. Android sets [isTv] at start-up on TVs and TV boxes. */
object DeviceMode {
    var isTv: Boolean by mutableStateOf(false)
}

/** Main navigation layout on wide screens: the floating top bar (default) or a side menu. */
object NavLayoutSettings {
    private const val KEY = "ui.nav.layout"
    private val _sideMenu = MutableStateFlow(false)
    val sideMenu: StateFlow<Boolean> = _sideMenu.asStateFlow()
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _sideMenu.value = runCatching { ServerStorage.read(KEY) }.getOrNull() == "side"
    }

    fun setSideMenu(enabled: Boolean) {
        ensureLoaded()
        _sideMenu.value = enabled
        ServerStorage.write(KEY, if (enabled) "side" else "top")
    }
}
