package tv.oboy.app.core.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** The window's focus, reported by the desktop entry point. */
internal actual object AppForegroundMonitor {
    val visibility = MutableStateFlow(AppVisibility.Foreground)
    actual fun events(): Flow<AppVisibility> = visibility
}
