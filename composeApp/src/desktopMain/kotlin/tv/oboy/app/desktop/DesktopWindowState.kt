package tv.oboy.app.desktop

import kotlinx.coroutines.flow.MutableStateFlow

/** Window state the shared screens ask for: the player wants the window full screen. */
object DesktopWindowState {
    val playerOpen = MutableStateFlow(false)
    val fullscreen = MutableStateFlow(false)
}
