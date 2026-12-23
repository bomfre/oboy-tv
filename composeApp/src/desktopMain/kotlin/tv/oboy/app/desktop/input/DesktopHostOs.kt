package tv.oboy.app.desktop.input

import java.util.Locale

internal enum class DesktopHostOs {
    MACOS,
    WINDOWS,
    LINUX,
    UNKNOWN;

    companion object {
        val current: DesktopHostOs by lazy {
            val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
            when {
                osName.contains("mac") -> MACOS
                osName.contains("win") -> WINDOWS
                osName.contains("linux") -> LINUX
                else -> UNKNOWN
            }
        }
    }
}

// AWT exposes one primary mouse sequence. Retain ownership if a Compose root
// disappears during a touch drag, so its remaining events cannot become a tap
// in the newly exposed root. Only the Windows input bridge sets this flag.
internal object PlatformTouchScrollState {
    var isDragging: Boolean = false
}
