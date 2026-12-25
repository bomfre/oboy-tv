package tv.oboy.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

/**
 * Desktop "back": Escape, Backspace (outside text fields) and the mouse's back button go to the
 * most recently registered back handler that is enabled, like Android's back button.
 */
object DesktopBackDispatcher {
    internal class Entry(var enabled: Boolean, var onBack: () -> Unit)

    private val entries = mutableListOf<Entry>()

    internal fun add(entry: Entry) = synchronized(entries) { entries.add(entry) }
    internal fun remove(entry: Entry) = synchronized(entries) { entries.remove(entry) }

    /** Runs the newest enabled handler. Returns false when nothing wanted the back press. */
    fun back(): Boolean {
        val target = synchronized(entries) { entries.lastOrNull { it.enabled } } ?: return false
        target.onBack()
        return true
    }
}

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    val entry = remember { DesktopBackDispatcher.Entry(enabled, onBack) }
    // Set every time, not kept in a state: two references to the same local function count as equal there,
    // even when they hold different values, and then Back would go on using the oldest one.
    SideEffect {
        entry.enabled = enabled
        entry.onBack = onBack
    }
    DisposableEffect(entry) {
        DesktopBackDispatcher.add(entry)
        onDispose { DesktopBackDispatcher.remove(entry) }
    }
}
