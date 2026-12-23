package tv.oboy.app

private object DesktopPlatform : Platform {
    override val name: String = "Desktop " + System.getProperty("os.name").orEmpty()
}

actual fun getPlatform(): Platform = DesktopPlatform

internal actual val isIos: Boolean = false

internal actual val supportsPosterNavigationMotion: Boolean = true

internal val isMacOs: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
internal val isWindows: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")
