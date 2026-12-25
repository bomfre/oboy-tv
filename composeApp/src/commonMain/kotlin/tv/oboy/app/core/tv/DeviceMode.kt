package tv.oboy.app.core.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.features.player.PlayerKeyBridge
import tv.oboy.app.features.servers.ServerStorage

/** What kind of screen the app runs on. Android sets [isTv] at start-up on TVs and TV boxes. */
object DeviceMode {
    var isTv: Boolean by mutableStateOf(false)

    /** The Windows and Mac app while it shows the TV interface: arrow keys or a game controller move a highlight. */
    var remoteOnDesktop: Boolean by mutableStateOf(false)
        internal set

    /** Whether a highlight is moved with arrows, OK and Back: always on a TV, by choice on a computer. */
    val usesRemote: Boolean get() = isTv || remoteOnDesktop
}

/** Layout of the app on wide screens and computers. */
enum class AppLayout {
    /** Modern (as in Oboy TV 1.0.0): the floating bar at the top. */
    MODERN,
    /** Classic: a fixed icon rail on the left (labelled tabs at the bottom on phones), a clock and a Live now row on Home. */
    CLASSIC,
    /** Modern with a side menu that opens when you point at it. */
    SIDE_MENU,
    /** Made for a remote or a game controller: Home, Live TV, Sports and Music each get a big-screen page. */
    TV,
}

/** Main navigation layout on wide screens: the floating top bar (default), Freboy TV's rail or a side menu. */
object NavLayoutSettings {
    private const val KEY = "ui.nav.layout"
    private val _layout = MutableStateFlow(AppLayout.MODERN)
    val layout: StateFlow<AppLayout> = _layout.asStateFlow()
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _layout.value = when (runCatching { ServerStorage.read(KEY) }.getOrNull()) {
            "side" -> AppLayout.SIDE_MENU
            "freboy" -> AppLayout.CLASSIC
            "tv" -> AppLayout.TV
            else -> AppLayout.MODERN
        }
        updateRemote()
    }

    private fun updateRemote() {
        DeviceMode.remoteOnDesktop = PlayerKeyBridge.desktop && _layout.value == AppLayout.TV
    }

    fun set(layout: AppLayout) {
        ensureLoaded()
        _layout.value = layout
        updateRemote()
        ServerStorage.write(
            KEY,
            when (layout) {
                AppLayout.MODERN -> "top"
                AppLayout.CLASSIC -> "freboy"
                AppLayout.SIDE_MENU -> "side"
                AppLayout.TV -> "tv"
            },
        )
    }
}
